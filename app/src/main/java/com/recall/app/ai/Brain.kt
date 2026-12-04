package com.recall.app.ai

import android.content.Context
import com.recall.app.Prefs
import com.recall.app.data.Notif
import com.recall.app.data.RecallDb
import com.recall.app.data.Shot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

data class Turn(val fromUser: Boolean, val text: String, val shotIds: List<Long> = emptyList())
data class Reply(val text: String, val shotIds: List<Long>)

/**
 * The bit ChatGPT can't do: before asking the AI anything, we dig through the user's
 * OWN notifications and screenshot text (stored on the phone) and hand over only the
 * relevant scraps as context.
 */
class Brain(private val ctx: Context) {
    private val db = RecallDb.get(ctx)
    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()

    private val stop = setOf(
        "the", "and", "for", "what", "whats", "where", "when", "who", "how", "did", "does", "was", "were",
        "find", "show", "give", "tell", "about", "that", "this", "from", "with", "have", "has", "any",
        "my", "me", "you", "your", "are", "can", "could", "please", "pic", "photo", "screenshot",
        "screenshots", "image", "last", "some", "there", "kya", "hai", "mera", "meri", "mujhe"
    )
    private val expand = mapOf(
        "wifi" to listOf("wifi", "wi-fi", "password", "ssid"),
        "train" to listOf("pnr", "train", "coach", "berth"),
        "ticket" to listOf("pnr", "ticket", "booking", "seat"),
        "pnr" to listOf("pnr"),
        "upi" to listOf("upi", "paid", "transaction", "₹"),
        "payment" to listOf("paid", "upi", "transaction", "₹"),
        "otp" to listOf("otp", "code", "verification"),
        "address" to listOf("address", "road", "nagar", "pin"),
    )

    suspend fun ask(question: String, history: List<Turn>): Reply = withContext(Dispatchers.IO) {
        val key = Prefs.apiKey(ctx)
        if (key.isBlank()) return@withContext Reply("Add your Gemini API key in Setup first (gear icon, top right).", emptyList())

        val context = buildContext(question)
        val raw = callGemini(key, question, context, history)
        val ids = Regex("""\[S:(\d+)]""").findAll(raw).map { it.groupValues[1].toLong() }.distinct().toList()
        Reply(raw.replace(Regex("""\s*\[S:\d+]"""), "").trim(), ids)
    }

    // ---------- Finding the right scraps ----------

    private suspend fun buildContext(q: String): String {
        val ql = q.lowercase(Locale.ROOT)
        val words = ql.split(Regex("[^\\p{L}\\p{N}₹-]+"))
            .filter { it.length >= 3 && it !in stop }
            .flatMap { expand[it] ?: listOf(it) }
            .distinct()

        val sb = StringBuilder()

        // Screenshots: score by how many search words each one contains
        val shotHits = mutableMapOf<Long, Pair<Shot, Int>>()
        for (w in words) for (s in db.shots().search(w)) {
            val prev = shotHits[s.mediaId]
            shotHits[s.mediaId] = s to ((prev?.second ?: 0) + 1)
        }
        val topShots = shotHits.values.sortedWith(compareByDescending<Pair<Shot, Int>> { it.second }
            .thenByDescending { it.first.takenAt }).take(6).map { it.first }
        if (topShots.isNotEmpty()) {
            sb.append("## SCREENSHOTS (text read from images)\n")
            for (s in topShots) sb.append("[S:${s.mediaId}] ${s.name}, saved ${fmt(s.takenAt)}:\n${s.text.take(1200)}\n---\n")
        }

        // Notifications: a time window for "what did I miss", plus keyword matches
        val notifs = linkedMapOf<Long, Notif>()
        val catchUp = Regex("""miss|catch ?up|what happened|notification|waiting|reply|replied|today|since|hours?|hrs?|important|summar""").containsMatchIn(ql)
        if (catchUp) {
            val hours = Regex("""(\d+)\s*(hours?|hrs?|h\b)""").find(ql)?.groupValues?.get(1)?.toLongOrNull()
            val since = when {
                hours != null -> System.currentTimeMillis() - hours * 3_600_000
                "today" in ql -> Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                }.timeInMillis
                "waiting" in ql || "reply" in ql -> System.currentTimeMillis() - 12 * 3_600_000
                else -> System.currentTimeMillis() - 3 * 3_600_000
            }
            db.notifs().since(since, 150).forEach { notifs[it.id] = it }
        }
        for (w in words) db.notifs().search(w).take(15).forEach { notifs[it.id] = it }

        if (notifs.isNotEmpty()) {
            sb.append("## NOTIFICATIONS (newest first)\n")
            notifs.values.sortedByDescending { it.time }.take(180).forEach {
                sb.append("${fmt(it.time)} | ${it.app} | ${it.title}: ${it.text.take(300)}\n")
            }
        }
        if (sb.isEmpty()) sb.append("(Nothing on the phone matched this question.)")
        return sb.toString()
    }

    private fun fmt(t: Long) = SimpleDateFormat("EEE d MMM, h:mm a", Locale.ENGLISH).format(Date(t))

    // ---------- Talking to Gemini ----------

    private fun callGemini(key: String, question: String, context: String, history: List<Turn>): String {
        val now = SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", Locale.ENGLISH).format(Date())
        val system = """
            You are Recall, the user's personal phone memory. Right now it is $now.
            You can see text pulled from the user's own screenshots and the notifications their phone received.
            Rules:
            - Answer ONLY from the CONTEXT block. If the answer isn't there, say so plainly and suggest what to search instead. Never make stuff up.
            - When an answer comes from a screenshot, put its tag like [S:123] right after the fact so the app can show the image.
            - For "what did I miss" style questions: group into **Needs you**, **FYI**, **Ignore** (promos, spam, OTPs that are old). Keep it tight.
            - For "who's waiting on a reply": list people (not apps or groups' bots) whose messages look unanswered, newest first, with a 1-line gist each.
            - Be short, casual and friendly. Hinglish is fine if the user writes that way.
        """.trimIndent()

        val contents = JSONArray()
        history.takeLast(6).forEach { t ->
            contents.put(JSONObject().put("role", if (t.fromUser) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", t.text))))
        }
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(
            JSONObject().put("text", "CONTEXT:\n$context\n\nQUESTION: $question")
        )))

        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.3))

        val model = Prefs.model(ctx)
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            http.newCall(req).execute().use { res ->
                val txt = res.body?.string().orEmpty()
                if (!res.isSuccessful) return "Gemini said no (${res.code}). Check your API key / model name in Setup.\n\n${txt.take(300)}"
                val parts = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
            }
        } catch (e: Exception) {
            "Couldn't reach Gemini: ${e.message}. Are you online?"
        }
    }
}
