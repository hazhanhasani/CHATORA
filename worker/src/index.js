// CHATORA passwordless accounts and independently age-verified chat.
const TTL = 7 * 86400;
const encoder = new TextEncoder();
const now = () => Math.floor(Date.now()/1000);
const json = (body,status=200) => Response.json(body,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
const err = (error,status=400) => json({error},status);
const clean = (x,max) => typeof x === "string" ? x.trim().slice(0,max) : "";
const hex = b => Array.from(new Uint8Array(b),v=>v.toString(16).padStart(2,"0")).join("");
const hash = async s => hex(await crypto.subtle.digest("SHA-256",encoder.encode(s)));
const token = () => hex(crypto.getRandomValues(new Uint8Array(32)));
const recoveryCode = () => hex(crypto.getRandomValues(new Uint8Array(24)));
const recoveryHash = raw => hash("chatora-account-recovery-v1:" + raw);
async function secretOK(input,secret) {
  if(typeof secret!=="string"||secret.length<32||typeof input!=="string"||input.length>256) return false;
  const a=await hash(input), b=await hash(secret); let d=0;
  for(let i=0;i<a.length;i++) d|=a.charCodeAt(i)^b.charCodeAt(i);
  return d===0;
}
async function body(req) {
  if(!req.headers.get("content-type")?.toLowerCase().startsWith("application/json")||!req.body) throw new Error("invalid_json");
  const reader=req.body.getReader(), chunks=[]; let size=0;
  while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>8192){await reader.cancel();throw new Error("body_too_large");}chunks.push(value);}
  const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.length;}
  const v=JSON.parse(new TextDecoder().decode(bytes));if(!v||typeof v!=="object"||Array.isArray(v))throw new Error("invalid_json");return v;
}
async function session(env,hashValue) {
  if(!/^[a-f0-9]{64}$/.test(hashValue||""))return null;
  return env.DB.prepare("SELECT u.id,u.alias,u.age,u.gender,u.city,u.interests,u.account_kind,u.age_verified,s.expires_at FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>? AND u.banned=0 AND u.age>=18").bind(hashValue,now()).first();
}
async function auth(req,env) {
  const match=/^Bearer ([a-f0-9]{64})$/.exec(req.headers.get("Authorization")||"");
  if(!match)return null;const h=await hash(match[1]);const user=await session(env,h);return user?{user,h}:null;
}
function hub(env,kind="guest"){return env.CHAT.get(env.CHAT.idFromName(kind==="legacy"?"closed-preview-v1":"adult-guest-v1"));}
function validGender(g){return ["female","male","other"].includes(g);}
function filters(b){
  const min=b.minAge===undefined?18:Number(b.minAge),max=b.maxAge===undefined?120:Number(b.maxAge);
  if(!Number.isInteger(min)||!Number.isInteger(max)||min<18||max>120||min>max) return null;
  const gender=b.gender||"any";if(gender!=="any"&&!validGender(gender))return null;
  return {min,max,gender,city:clean(b.city,40).toLowerCase(),interest:clean(b.interest,40).toLowerCase()};
}
function matches(f,u){return u.age>=f.min&&u.age<=f.max&&(f.gender==="any"||f.gender===u.gender)&&(!f.city||f.city===u.city.toLowerCase())&&(!f.interest||u.interests.toLowerCase().split(",").map(x=>x.trim()).includes(f.interest));}
export default {async fetch(req,env){
  const path=new URL(req.url).pathname,method=req.method;
  try {
    if((path==="/"||path==="/health")&&method==="GET"){
      const row=await env.DB.prepare("SELECT version FROM schema_versions ORDER BY version DESC LIMIT 1").first();
      const recovery=await env.DB.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='account_recovery'").first();
      const doResponse=await hub(env).fetch("https://internal/health");
      return json({service:"CHATORA",version:"0.3.0",mode:"passwordless-registration",accountRecovery:recovery?"ready":"not_ready",database:row?.version===2?"ready":"not_ready",realtime:doResponse.ok?"ready":"not_ready"},row?.version===2&&doResponse.ok?200:503);
    }
    // Guest registration is passwordless; chat requires independently verified adult status.
    if(path==="/v1/guest/register"&&method==="POST"){
      const ip=req.headers.get("CF-Connecting-IP");if(!ip||!env.ENROLL_LIMIT)return err("service_unavailable",503);
      const limit=await env.ENROLL_LIMIT.limit({key:ip});if(!limit.success)return err("rate_limited",429);
      const b=await body(req),alias=clean(b.alias,24),age=Number(b.age),gender=b.gender;
      if(b.adultConfirmed!==true||b.rulesAccepted!==true||!alias||!Number.isInteger(age)||age<18||age>120||!validGender(gender))return err("invalid_profile");
      const id=crypto.randomUUID(),raw=token(),code=recoveryCode(),h=await hash(raw),rh=await recoveryHash(code),created=now(),expires=created+90*86400;
      await env.DB.batch([
        env.DB.prepare("INSERT INTO users(id,alias,age,gender,city,interests,created_at,account_kind,age_verified) VALUES(?,?,?,?,?,?,?,'guest',0)").bind(id,alias,age,gender,clean(b.city,40),clean(b.interests,160),created),
        env.DB.prepare("INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)").bind(h,id,expires),
        env.DB.prepare("INSERT INTO account_recovery(user_id,code_hash,created_at) VALUES(?,?,?)").bind(id,rh,created)
      ]);return json({token:raw,recoveryCode:code,expiresAt:expires,userId:id,ageVerified:false},201);
    }
    if(path==="/v1/account/restore"&&method==="POST"){
      const ip=req.headers.get("CF-Connecting-IP");if(!ip||!env.ENROLL_LIMIT)return err("service_unavailable",503);
      const limit=await env.ENROLL_LIMIT.limit({key:"restore:"+ip});if(!limit.success)return err("rate_limited",429);
      const b=await body(req);
      const code=typeof b.code==="string"&&b.code.length<=96?b.code.replace(/[ -]/g,"").toLowerCase():"";
      if(!/^[a-f0-9]{48}$/.test(code))return err("invalid_recovery_code",401);
      const raw=token(),h=await hash(raw),rh=await recoveryHash(code),expires=now()+90*86400;
      const r=await env.DB.prepare("INSERT INTO sessions(token_hash,user_id,expires_at) SELECT ?,u.id,? FROM account_recovery r JOIN users u ON u.id=r.user_id WHERE r.code_hash=? AND u.account_kind='guest' AND u.banned=0 AND u.age>=18").bind(h,expires,rh).run();
      if(r.meta.changes!==1)return err("invalid_recovery_code",401);
      return json({token:raw,expiresAt:expires});
    }
    if(path==="/v1/admin/pending-adults"&&method==="GET"){
      if(!await secretOK(req.headers.get("X-Admin-Key"),env.ADMIN_ACCESS_KEY))return err("unauthorized",401);
      const r=await env.DB.prepare("SELECT id,alias,age,created_at FROM users WHERE account_kind='guest' AND age_verified=0 AND banned=0 ORDER BY created_at LIMIT 100").all();return json({users:r.results});
    }
    if(path==="/v1/admin/verify-adult"&&method==="POST"){
      if(!await secretOK(req.headers.get("X-Admin-Key"),env.ADMIN_ACCESS_KEY))return err("unauthorized",401);
      const b=await body(req),id=clean(b.userId,36);
      if(!id||b.independentAgeCheckCompleted!==true)return err("independent_age_check_required");
      const r=await env.DB.prepare("UPDATE users SET age_verified=1 WHERE id=? AND account_kind='guest' AND age>=18 AND banned=0").bind(id).run();
      return json({ok:r.meta.changes===1},r.meta.changes===1?200:404);
    }
    if(path==="/v1/admin/reports"&&method==="GET"){
      if(!await secretOK(req.headers.get("X-Admin-Key"),env.ADMIN_ACCESS_KEY))return err("unauthorized",401);
      const r=await env.DB.prepare("SELECT id,reporter_id,target_id,reason,evidence,created_at,status FROM reports WHERE status='pending' ORDER BY created_at DESC LIMIT 100").all();return json({reports:r.results});
    }
    if(path==="/v1/admin/ban"&&method==="POST"){
      if(!await secretOK(req.headers.get("X-Admin-Key"),env.ADMIN_ACCESS_KEY))return err("unauthorized",401);
      const b=await body(req),id=clean(b.userId,36);if(!id)return err("invalid_user");
      await env.DB.batch([env.DB.prepare("UPDATE users SET banned=1 WHERE id=?").bind(id),env.DB.prepare("DELETE FROM sessions WHERE user_id=?").bind(id)]);
      await Promise.all([hub(env).fetch("https://internal/revoke",{method:"POST",body:id}),hub(env,"legacy").fetch("https://internal/revoke",{method:"POST",body:id})]);return json({ok:true});
    }
    if(path==="/v1/register"&&method==="POST")return err("upgrade_required",426);
    if(!path.startsWith("/v1/"))return err("not_found",404);
    const a=await auth(req,env);if(!a)return err("unauthorized",401);
    if(path==="/v1/me"&&method==="GET")return json({profile:a.user});
    if(path==="/v1/account/recovery-code"&&method==="POST"){
      if(a.user.account_kind!=="guest")return err("upgrade_required",426);
      const ip=req.headers.get("CF-Connecting-IP");if(!ip||!env.ENROLL_LIMIT)return err("service_unavailable",503);
      const limit=await env.ENROLL_LIMIT.limit({key:"rotate:"+a.user.id});if(!limit.success)return err("rate_limited",429);
      const code=recoveryCode(),rh=await recoveryHash(code);
      await env.DB.prepare("INSERT INTO account_recovery(user_id,code_hash,created_at) VALUES(?,?,?) ON CONFLICT(user_id) DO UPDATE SET code_hash=excluded.code_hash,created_at=excluded.created_at").bind(a.user.id,rh,now()).run();
      return json({recoveryCode:code});
    }
    if(path==="/v1/logout"&&method==="POST"){
      await env.DB.prepare("DELETE FROM sessions WHERE token_hash=?").bind(a.h).run();
      await hub(env,a.user.account_kind).fetch("https://internal/revoke",{method:"POST",body:a.user.id});return json({ok:true});
    }
    if(path==="/v1/chat"&&method==="GET"){
      if(a.user.account_kind!=="guest"||a.user.age_verified!==1)return err("age_verification_required",403);
      if(req.headers.get("Upgrade")?.toLowerCase()!=="websocket")return err("websocket_required",426);
      const h=new Headers();h.set("Upgrade","websocket");h.set("X-Session-Hash",a.h);
      return hub(env,a.user.account_kind).fetch("https://internal/socket",{headers:h});
    }
    return err("not_found",404);
  }catch(e){if(e instanceof SyntaxError||["invalid_json","body_too_large"].includes(e?.message))return err("invalid_request");return err("service_unavailable",503);}
}};
export class ChatHub {
  constructor(ctx,env){this.ctx=ctx;this.env=env;this.chain=Promise.resolve();}
  // Serialize matchmaking transitions across awaits; socket attachments survive hibernation.
  serial(fn){const job=this.chain.then(fn);this.chain=job.catch(()=>{});return job;}
  read(ws){return ws.deserializeAttachment();}
  save(ws,a){ws.serializeAttachment(a);}
  send(ws,msg){try{if(ws.readyState===1)ws.send(JSON.stringify(msg));}catch{}}
  find(id){return this.ctx.getWebSockets("u:"+id).find(ws=>ws.readyState===1)||null;}
  async authorized(a){const u=a&&await session(this.env,a.h);return u?.account_kind==="guest"&&u.age_verified===1?u:null;}
  async isBlocked(a,b){return !!await this.env.DB.prepare("SELECT 1 FROM blocks WHERE (user_id=? AND blocked_id=?) OR (user_id=? AND blocked_id=?) LIMIT 1").bind(a,b,b,a).first();}
  detach(ws,a){
    if(!a)return;
    const peer=a.peer&&this.find(a.peer);
    if(peer){const p=this.read(peer);if(p&&p.peer===a.id){p.peer=null;p.waiting=false;p.reveal=false;this.save(peer,p);this.send(peer,{type:"ended"});}}
    a.peer=null;a.waiting=false;a.reveal=false;this.save(ws,a);
  }
  async fetch(req){
    const path=new URL(req.url).pathname;
    if(path==="/health")return json({ready:true});
    if(path==="/revoke"&&req.method==="POST")return this.serial(async()=>{
      const id=await req.text(),ws=this.find(id);if(ws){this.detach(ws,this.read(ws));ws.close(1008,"session_revoked");}return json({ok:true});
    });
    if(path!=="/socket"||req.headers.get("Upgrade")?.toLowerCase()!=="websocket")return err("not_found",404);
    return this.serial(async()=>{
      const h=req.headers.get("X-Session-Hash"),u=await session(this.env,h);if(!u||u.account_kind!=="guest"||u.age_verified!==1)return err("unauthorized",401);
      const existing=this.find(u.id);if(existing){this.detach(existing,this.read(existing));existing.close(1008,"replaced");}
      if(this.ctx.getWebSockets().filter(s=>s.readyState===1).length>=100)return err("preview_capacity",503);
      const pair=new WebSocketPair(),client=pair[0],server=pair[1];this.ctx.acceptWebSocket(server,["u:"+u.id]);
      this.save(server,{id:u.id,h,waiting:false,peer:null,reveal:false,last:0,ghost:false});
      this.send(server,{type:"ready",mode:"adult-guest"});
      return new Response(null,{status:101,webSocket:client});
    });
  }
  webSocketMessage(ws,raw){return this.serial(async()=>{
    const a=this.read(ws);if(!a||ws.readyState!==1)return;
    if(typeof raw!=="string"||raw.length>2048){ws.close(1009,"message_too_large");return;}
    const ts=Date.now();if(ts-a.last<500){this.send(ws,{type:"error",error:"rate_limited"});return;}a.last=ts;this.save(ws,a);
    const u=await this.authorized(a);if(!u){this.detach(ws,a);ws.close(1008,"unauthorized");return;}
    let m;try{m=JSON.parse(raw);}catch{this.send(ws,{type:"error",error:"invalid_json"});return;}
    if(!m||typeof m!=="object"||Array.isArray(m))return;
    if(m.type==="queue"){
      if(a.peer){this.send(ws,{type:"error",error:"already_matched"});return;}
      const f=filters(m);if(!f){this.send(ws,{type:"error",error:"invalid_filters"});return;}
      a.filters=f;a.waiting=true;a.ghost=m.ghost===true;a.reveal=false;this.save(ws,a);
      for(const other of this.ctx.getWebSockets()){
        if(other===ws||other.readyState!==1)continue;
        const p=this.read(other);if(!p?.waiting||p.peer||p.id===a.id)continue;
        const v=await this.authorized(p);if(!v||!matches(f,v)||!matches(p.filters,u)||await this.isBlocked(a.id,p.id))continue;
        a.waiting=false;p.waiting=false;a.peer=p.id;p.peer=a.id;a.reveal=false;p.reveal=false;this.save(ws,a);this.save(other,p);
        this.send(ws,{type:"matched",anonymous:true});this.send(other,{type:"matched",anonymous:true});return;
      }this.send(ws,{type:"waiting"});return;
    }
    if(m.type==="cancel"||m.type==="leave"){this.detach(ws,a);this.send(ws,{type:"ended"});return;}
    const other=a.peer&&this.find(a.peer),p=other&&this.read(other);
    if(!other||p?.peer!==a.id){this.detach(ws,a);this.send(ws,{type:"error",error:"not_matched"});return;}
    if(m.type==="block"||m.type==="report"){
      const reason=clean(m.reason,300);
      if(m.type==="report"&&!reason){this.send(ws,{type:"error",error:"reason_required"});return;}
      const statements=[this.env.DB.prepare("INSERT OR IGNORE INTO blocks(user_id,blocked_id,created_at) VALUES(?,?,?)").bind(a.id,p.id,now())];
      if(m.type==="report")statements.push(this.env.DB.prepare("INSERT INTO reports(id,reporter_id,target_id,reason,evidence,created_at) VALUES(?,?,?,?,?,?)").bind(crypto.randomUUID(),a.id,p.id,reason,"",now()));
      await this.env.DB.batch(statements);this.detach(ws,a);this.send(ws,{type:m.type==="report"?"reported":"blocked"});return;
    }
    const v=await this.authorized(p);if(!v||await this.isBlocked(a.id,p.id)){this.detach(ws,a);this.send(ws,{type:"ended"});return;}
    if(m.type==="message"){
      const text=clean(m.text,500);if(!text)return;
      const message={type:"message",id:crypto.randomUUID(),text,at:now()};this.send(other,message);this.send(ws,{...message,type:"sent"});return;
    }
    if(m.type==="reveal"){
      if(a.ghost||p.ghost){this.send(ws,{type:"error",error:"ghost_mode"});return;}
      a.reveal=m.consent===true;this.save(ws,a);
      if(a.reveal&&p.reveal){this.send(ws,{type:"identity_revealed",alias:v.alias});this.send(other,{type:"identity_revealed",alias:u.alias});}
      else this.send(ws,{type:"reveal_pending",consent:a.reveal});return;
    }
    this.send(ws,{type:"error",error:"unknown_event"});
  }).catch(()=>this.send(ws,{type:"error",error:"service_unavailable"}));}
  webSocketClose(ws){return this.serial(async()=>{this.detach(ws,this.read(ws));});}
  webSocketError(ws){return this.serial(async()=>{this.detach(ws,this.read(ws));try{ws.close(1011,"socket_error");}catch{}});}
}
