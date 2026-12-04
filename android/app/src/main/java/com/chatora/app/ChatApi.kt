package com.chatora.app

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val BASE = "https://chatora-api.hazhanhasani4268.workers.dev"
private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

internal data class ChatLine(val text: String, val mine: Boolean)

internal class ChatApi(context: android.content.Context) {
    private val store = GuestSession(context.applicationContext)
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private var token: String? = store.read()
    private var registration: Call? = null
    private var socket: WebSocket? = null
    private var generation = 0
    private var actionId = 0
    private var closed = false
    var signedIn by mutableStateOf(token != null); private set
    var verified by mutableStateOf(false); private set
    var userProfile by mutableStateOf<JSONObject?>(null); private set
    private var profileCall: Call? = null
    var registering by mutableStateOf(false); private set
    var recoveryCode by mutableStateOf<String?>(null); private set
    private var recoveryCall: Call? = null
    var recovering by mutableStateOf(false); private set
    var state by mutableStateOf("idle"); private set
    var error by mutableStateOf(""); private set
    var peerAlias by mutableStateOf(""); private set
    var revealPending by mutableStateOf(false); private set
    var actionPending by mutableStateOf(false); private set
    var sentCount by mutableStateOf(0); private set
    val messages = mutableStateListOf<ChatLine>()

    private fun explain(code: String): String = when(code) {
        "unauthorized" -> "نشست معتبر نیست."
        "invalid_recovery_code" -> "کد بازیابی معتبر نیست."
        "invalid_profile" -> "اطلاعات پروفایل را بررسی کنید."
        "age_verification_required" -> "برای شروع چت، ابتدا باید سن شما تأیید شود."
        "upgrade_required" -> "برای ادامه، چتورا را به‌روزرسانی کنید."
        "rate_limited" -> "کمی آهسته‌تر پیام بفرستید."
        "ghost_mode" -> "در حالت روح، نمایش نام مستعار غیرفعال است."
        "reason_required" -> "دلیل گزارش را وارد کنید."
        "not_matched" -> "مخاطب دیگری متصل نیست."
        "invalid_filters" -> "فیلترهای جست‌وجو نامعتبر هستند."
        else -> "ارتباط با سرور برقرار نشد؛ دوباره امتحان کنید."
    }

    private fun requestError(response: Response): String {
        val code = runCatching { JSONObject(response.body?.string().orEmpty()).optString("error") }.getOrDefault("")
        return explain(code.ifBlank { if (response.code == 401) "unauthorized" else "" })
    }

    fun refreshProfile() {
        val bearer = token ?: return
        profileCall?.cancel()
        val req = Request.Builder().url("$BASE/v1/me").header("Authorization","Bearer $bearer").build()
        val request = http.newCall(req)
        profileCall = request
        request.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                main.post { if (!closed && profileCall === call) { profileCall=null; error=explain("") } }
            }
            override fun onResponse(call: Call, response: Response) {
                val status = response.code
                val profile = response.use { r ->
                    if (r.isSuccessful) runCatching { JSONObject(r.body?.string().orEmpty()).getJSONObject("profile") }.getOrNull() else null
                }
                main.post {
                    if (!closed && profileCall === call && token == bearer) {
                        profileCall=null
                        if (status == 401) {
                            store.clear(); stop(); messages.clear(); token=null
                            signedIn=false; verified=false; userProfile=null; error=explain("unauthorized")
                        } else if (profile != null) {
                            userProfile=profile; verified=profile.optInt("age_verified")==1; error=""
                        } else error=explain("")
                    }
                }
            }
        })
    }

    fun register(alias: String, age: Int, gender: String, city: String, interests: String, adult: Boolean, rules: Boolean, success: () -> Unit) {
        if (closed || registering || signedIn || !adult || !rules) return
        val data = JSONObject().put("alias",alias).put("age",age).put("gender",gender)
            .put("city",city).put("interests",interests.replace('،', ',')).put("adultConfirmed",adult).put("rulesAccepted",rules)
        val req = Request.Builder().url("$BASE/v1/guest/register")
            .post(data.toString().toRequestBody(JSON_TYPE)).build()
        openSession(req, success)
    }

    fun restore(code: String, success: () -> Unit) {
        if (closed || registering || signedIn) return
        val normalized = code.filterNot { it == ' ' || it == '-' }.lowercase(java.util.Locale.ROOT)
        if (!normalized.matches(Regex("[a-f0-9]{48}"))) { error=explain("invalid_recovery_code"); return }
        val payload = JSONObject().put("code", normalized)
        val req = Request.Builder().url("$BASE/v1/account/restore")
            .post(payload.toString().toRequestBody(JSON_TYPE)).build()
        openSession(req, success)
    }

    private fun openSession(req: Request, success: () -> Unit) {
        error=""; registering=true
        val call = http.newCall(req)
        registration = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                main.post { if (!closed && registration === call) { registration=null; registering=false; error=explain("") } }
            }
            override fun onResponse(call: Call, response: Response) {
                val result = response.use {
                    if (!it.isSuccessful) Triple(null, null, requestError(it)) else {
                        val payload = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                        val t = payload?.optString("token")?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
                        val code = payload?.optString("recoveryCode")?.takeIf { it.matches(Regex("[a-f0-9]{48}")) }
                        Triple(t, code, if (t == null) explain("") else "")
                    }
                }
                main.post {
                    if (!closed && registration === call) {
                        registration=null; registering=false
                        token=result.first; error=result.third
                        signedIn=token!=null
                        if (signedIn) {
                            token?.let { if (!store.write(it)) error="ذخیرهٔ امن نشست روی این گوشی ممکن نشد." }
                            recoveryCode=result.second
                            success(); refreshProfile()
                        }
                    }
                }
            }
        })
    }

    fun clearRecoveryCode() { recoveryCode=null }

    fun createRecoveryCode() {
        val bearer = token ?: return
        if (closed || recovering) return
        recovering=true; error=""
        val req=Request.Builder().url("$BASE/v1/account/recovery-code")
            .header("Authorization","Bearer $bearer").post("{}".toRequestBody(JSON_TYPE)).build()
        val call=http.newCall(req)
        recoveryCall=call
        call.enqueue(object : Callback {
            private fun complete(code: String?, failure: String) {
                main.post {
                    if (!closed && recoveryCall === call && token == bearer) {
                        recoveryCall=null; recovering=false; recoveryCode=code; error=failure
                    }
                }
            }
            override fun onFailure(call: Call, e: IOException) = complete(null, explain(""))
            override fun onResponse(call: Call, response: Response) {
                val result=response.use {
                    if (!it.isSuccessful) null to requestError(it) else {
                        val code=runCatching { JSONObject(it.body?.string().orEmpty()).getString("recoveryCode") }
                            .getOrNull()?.takeIf { it.matches(Regex("[a-f0-9]{48}")) }
                        code to if(code==null) explain("") else ""
                    }
                }
                complete(result.first,result.second)
            }
        })
    }

    fun start(gender: String, minAge: Int, maxAge: Int, city: String, interest: String, ghost: Boolean) {
        val bearer = token ?: return
        if (!verified) { error=explain("age_verification_required"); return }
        stop()
        messages.clear(); peerAlias=""; revealPending=false; actionPending=false
        state="connecting"; error=""
        val gen = generation
        val queue = JSONObject().put("type","queue").put("gender",gender).put("minAge",minAge)
            .put("maxAge",maxAge).put("city",city).put("interest",interest).put("ghost",ghost)
        val req = Request.Builder().url(BASE.replace("https://","wss://")+"/v1/chat")
            .header("Authorization","Bearer $bearer").build()
        socket=http.newWebSocket(req,object:WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val data=runCatching { JSONObject(text) }.getOrNull() ?: return
                main.post {
                    if (closed || gen!=generation) return@post
                    when(data.optString("type")) {
                        "ready" -> if (!webSocket.send(queue.toString())) { state="disconnected"; error=explain("") }
                        "waiting" -> state="waiting"
                        "matched" -> { state="matched"; error=""; messages.clear(); peerAlias=""; revealPending=false }
                        "message" -> append(data.optString("text"),false)
                        "sent" -> { append(data.optString("text"),true); sentCount++; actionPending=false }
                        "identity_revealed" -> { peerAlias=data.optString("alias"); revealPending=false; actionPending=false }
                        "reveal_pending" -> { revealPending=data.optBoolean("consent"); actionPending=false }
                        "reported" -> finishSocket("reported")
                        "blocked" -> finishSocket("blocked")
                        "ended" -> finishSocket("ended")
                        "error" -> { error=explain(data.optString("error")); actionPending=false }
                    }
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { main.post { if (!closed && gen==generation) disconnected() } }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val reason=response?.let { it.use { r -> requestError(r) } } ?: explain("")
                main.post { if (!closed && gen==generation) { disconnected(); error=reason } }
            }
        })
    }

    private fun append(text: String, mine: Boolean) {
        if (messages.size>=200) messages.removeAt(0)
        messages.add(ChatLine(text,mine))
    }

    private fun disconnected() {
        socket=null; actionPending=false; revealPending=false
        if (state !in listOf("reported","blocked","ended","idle")) state="disconnected"
    }

    private fun finishSocket(finalState: String) {
        stop(); state=finalState
    }

    private fun send(data: JSONObject): Boolean {
        if (state!="matched" || actionPending) return false
        error=""
        if (socket?.send(data.toString())!=true) { error=explain(""); return false }
        actionPending=true
        val gen=generation
        val id=++actionId
        main.postDelayed({
            if (!closed && gen==generation && id==actionId && actionPending) {
                actionPending=false; error="پاسخ سرور دریافت نشد؛ وضعیت اتصال را بررسی کنید."
            }
        }, 12000)
        return true
    }

    fun sendText(text: String) = send(JSONObject().put("type","message").put("text",text.trim().take(500)))
    fun reveal(consent: Boolean) = send(JSONObject().put("type","reveal").put("consent",consent))
    fun block() = send(JSONObject().put("type","block"))
    fun report(reason: String) = send(JSONObject().put("type","report").put("reason",reason.trim().take(300)))

    fun stop() {
        generation++
        socket?.close(1000,"leaving")
        socket=null; state="idle"; actionPending=false; revealPending=false; peerAlias=""
    }
    fun clearError() { error="" }

    fun logout() {
        stop(); messages.clear(); error=""
        val bearer=token
        token=null; signedIn=false; verified=false; userProfile=null; store.clear()
        recoveryCall?.cancel(); recoveryCall=null; recoveryCode=null; recovering=false
        profileCall?.cancel(); profileCall=null
        if (bearer!=null) {
            val req=Request.Builder().url("$BASE/v1/logout").header("Authorization","Bearer $bearer")
                .post("{}".toRequestBody(JSON_TYPE)).build()
            http.newCall(req).enqueue(object:Callback {
                override fun onFailure(call:Call,e:IOException) {}
                override fun onResponse(call:Call,response:Response) { response.close() }
            })
        }
    }

    fun dispose() {
        closed=true; registration?.cancel(); registration=null; profileCall?.cancel(); profileCall=null; recoveryCall?.cancel(); recoveryCall=null; recoveryCode=null
        stop(); token=null; signedIn=false; messages.clear()
        main.removeCallbacksAndMessages(null)
    }
}
