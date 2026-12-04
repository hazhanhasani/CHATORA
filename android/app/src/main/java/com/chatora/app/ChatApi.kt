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

internal class ChatApi {
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private var token: String? = null
    private var registration: Call? = null
    private var socket: WebSocket? = null
    private var generation = 0
    private var actionId = 0
    private var closed = false
    var signedIn by mutableStateOf(false); private set
    var registering by mutableStateOf(false); private set
    var state by mutableStateOf("idle"); private set
    var error by mutableStateOf(""); private set
    var peerAlias by mutableStateOf(""); private set
    var revealPending by mutableStateOf(false); private set
    var actionPending by mutableStateOf(false); private set
    var sentCount by mutableStateOf(0); private set
    val messages = mutableStateListOf<ChatLine>()

    private fun explain(code: String): String = when(code) {
        "unauthorized" -> "کلید آزمایشی یا نشست معتبر نیست."
        "preview_closed" -> "دسترسی آزمایشی سرور هنوز فعال نیست."
        "invalid_test_profile" -> "اطلاعات آزمایشی را بررسی کنید."
        "rate_limited" -> "کمی آهسته‌تر پیام بفرستید."
        "ghost_mode" -> "در حالت روح، نمایش نام مستعار غیرفعال است."
        "reason_required" -> "دلیل گزارش را وارد کنید."
        "not_matched" -> "مخاطب دیگری متصل نیست."
        "preview_capacity" -> "ظرفیت آزمایشی سرور تکمیل است."
        "invalid_filters" -> "فیلترهای جست‌وجو نامعتبر هستند."
        else -> "ارتباط با سرور برقرار نشد؛ دوباره امتحان کنید."
    }

    private fun requestError(response: Response): String {
        val code = runCatching { JSONObject(response.body?.string().orEmpty()).optString("error") }.getOrDefault("")
        return explain(if (response.code == 401) "unauthorized" else code)
    }

    fun register(key: String, alias: String, age: Int, gender: String, city: String, interests: String, success: () -> Unit) {
        if (closed || registering || signedIn) return
        if (key.length !in 32..256 || key.any { it.code !in 33..126 }) {
            error = "کلید آزمایشی معتبر وارد کنید."
            return
        }
        error = ""; registering = true
        val data = JSONObject().put("alias",alias).put("age",age).put("gender",gender)
            .put("city",city).put("interests",interests.replace('،', ',')).put("adultConfirmed",true).put("testOnly",true)
        val req = Request.Builder().url("$BASE/v1/register").header("X-Beta-Key",key)
            .post(data.toString().toRequestBody(JSON_TYPE)).build()
        val call = http.newCall(req)
        registration = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                main.post { if (!closed && registration === call) { registration=null; registering=false; error=explain("") } }
            }
            override fun onResponse(call: Call, response: Response) {
                val result = response.use {
                    if (!it.isSuccessful) null to requestError(it)
                    else {
                        val t = runCatching { JSONObject(it.body?.string().orEmpty()).getString("token") }.getOrNull()
                        if (t != null && t.matches(Regex("[a-f0-9]{64}"))) t to "" else null to explain("")
                    }
                }
                main.post {
                    if (!closed && registration === call) {
                        registration=null; registering=false
                        token=result.first; error=result.second
                        signedIn=token!=null
                        if (signedIn) success()
                    }
                }
            }
        })
    }

    fun start(gender: String, minAge: Int, maxAge: Int, city: String, interest: String, ghost: Boolean) {
        val bearer = token ?: return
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
        token=null; signedIn=false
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
        closed=true; registration?.cancel(); registration=null
        stop(); token=null; signedIn=false; messages.clear()
        main.removeCallbacksAndMessages(null)
    }
}
