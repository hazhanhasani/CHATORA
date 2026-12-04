import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';
import { strict as assert } from 'node:assert';
const root = new URL('../', import.meta.url);
const code = readFileSync(new URL('src/index.js', root), 'utf8');
const {default: worker} = await import('data:text/javascript;base64,' + Buffer.from(code).toString('base64'));
const db = new DatabaseSync(':memory:');
for (const name of ['0001_initial', '0002_guest_accounts', '0003_account_recovery']) {
  db.exec(readFileSync(new URL('migrations/' + name + '.sql', root), 'utf8'));
}
const prepared = sql => {
  const make = (...params) => ({
    first: async () => db.prepare(sql).get(...params) ?? null,
    run: async () => ({meta:{changes:Number(db.prepare(sql).run(...params).changes)}})
  });
  return { ...make(), bind: make };
};
const env = {
  DB: { prepare: prepared, batch: async q => {
    db.exec('BEGIN'); try { const r = await Promise.all(q.map(x => x.run())); db.exec('COMMIT'); return r; }
    catch (e) { db.exec('ROLLBACK'); throw e; }
  } },
  ENROLL_LIMIT: {limit: async () => ({success:true})},
  CHAT: {idFromName: x => x, get: () => ({fetch: async () => new Response('ok')})}
};
async function call(path, {data, bearer, method=data?'POST':'GET'}={}) {
  const headers={'CF-Connecting-IP':'192.0.2.1', 'Content-Type':'application/json'};
  if (bearer) headers.Authorization = 'Bearer ' + bearer;
  const response = await worker.fetch(new Request('https://chatora.invalid' + path,
    {method, headers, body:data ? JSON.stringify(data) : undefined}), env);
  return [response.status, await response.json()];
}
assert.equal((await call('/health'))[1].accountRecovery,'ready');
const [registered, first] = await call('/v1/guest/register',{data:{alias:'Integration test',age:26,gender:'other',adultConfirmed:true,rulesAccepted:true}});
assert.equal(registered,201);
assert.match(first.recoveryCode,/^[a-f0-9]{48}$/);
assert.notEqual(db.prepare('SELECT code_hash FROM account_recovery').get().code_hash, first.recoveryCode);
assert.equal((await call('/v1/account/recovery-code',{data:{}}))[0],401);
assert.equal((await call('/v1/account/restore',{data:{code:'0'.repeat(48)}}))[0],401);
// Treat the restoring client as a fresh installation with no session.
const [restored, next] = await call('/v1/account/restore',{data:{code:first.recoveryCode.match(/.{8}/g).join('-').toUpperCase()}});
assert.equal(restored,200);
assert.notEqual(next.token,first.token);
const [profileStatus, me] = await call('/v1/me',{bearer:next.token});
assert.equal(profileStatus,200);
assert.equal(me.profile.id,first.userId);
assert.equal(me.profile.age_verified,0);
assert.equal((await call('/v1/chat',{bearer:next.token}))[0],403);
db.prepare('UPDATE users SET age_verified=1 WHERE id=?').run(first.userId);
const [rotateStatus, updated] = await call('/v1/account/recovery-code',{bearer:next.token,data:{}});
assert.equal(rotateStatus,200);
assert.equal((await call('/v1/account/restore',{data:{code:first.recoveryCode}}))[0],401);
const [restoredNew, newSession] = await call('/v1/account/restore',{data:{code:updated.recoveryCode}});
assert.equal(restoredNew,200);
assert.equal((await call('/v1/me',{bearer:newSession.token}))[1].profile.age_verified,1);
db.prepare('UPDATE users SET banned=1 WHERE id=?').run(first.userId);
assert.equal((await call('/v1/account/restore',{data:{code:updated.recoveryCode}}))[0],401);
env.ENROLL_LIMIT.limit=async()=>({success:false});
assert.equal((await call('/v1/account/restore',{data:{code:updated.recoveryCode}}))[0],429);
console.log('PASS: signup, same-account restoration, code rotation, age gate, bans and rate limiting');
