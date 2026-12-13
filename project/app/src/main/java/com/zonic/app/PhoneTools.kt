package com.zonic.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object Safe {
    private const val ALIAS = "zonic_aes"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val have = ks.getKey(ALIAS, null)
        if (have is SecretKey) return have
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return g.generateKey()
    }

    fun enc(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(s.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    fun dec(s: String): String {
        return try {
            val p = s.split(":")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}

class PhoneCmd(
    val action: String,
    val nameRoman: String,
    val nameDeva: String,
    val number: String,
    val text: String,
    val hour: Int,
    val minute: Int,
    val seconds: Int,
    val app: String,
    val query: String
)

object PhoneActions {
    const val CAPS =
        "\n\nNayi salahiyat: tum ab phone ke kaam kar sakti ho: call ya SMS ke liye dial/message screen kholna, alarm, timer, app kholna, internet/maps/YouTube search. " +
            "Jab user aisa hukm de to system khud kar dega, tum 'nahi kar sakti' mat kaho. Call ya message bhejne ka aakhri button user khud dabata hai."

    var launcher: (() -> Unit)? = null
    private var pending: Triple<Context, PhoneCmd, (Boolean, String, String) -> Unit>? = null

    private val GATE = listOf(
        "call", "dial", "message", "msg", "sms", "whatsapp", "watsapp", "alarm", "timer", "kholo", "khol do", "open", "search", "dhundo",
        "youtube", "raasta", "navigate", "maps", "कॉल", "फोन", "मैसेज", "संदेश", "अलार्म", "टाइमर", "खोलो", "खोल दो", "सर्च", "ढूंढ",
        "मैप", "यूट्यूब", "रास्ता", "व्हाट्सएप", "वॉट्सऐप", "वाट्सएप", "व्हाट्सऐप"
    )

    fun onContacts(ok: Boolean) {
        val p = pending ?: return
        pending = null
        if (ok) execute(p.first, p.second, p.third)
        else p.third(true, "Contacts ki ijazat nahi mili, isliye main naam se number nahi dhoondh sakti. Aap number bol kar bhi bata sakte hain.", "")
    }

    fun run(ctx: Context, key: String, text: String, cb: (Boolean, String, String) -> Unit) {
        val t = text.lowercase()
        if (GATE.none { t.contains(it) }) {
            cb(false, "", "")
            return
        }
        val main = Handler(Looper.getMainLooper())
        Thread {
            val cmd = try {
                parse(key, text)
            } catch (e: Exception) {
                null
            }
            main.post {
                if (cmd == null || cmd.action == "none") cb(false, "", "") else execute(ctx, cmd, cb)
            }
        }.start()
    }

    private fun parse(key: String, text: String): PhoneCmd? {
        val now = Calendar.getInstance()
        val sys = "Tum ek parser ho. User ka hukm padho aur sirf ek JSON object do: " +
            "{\"action\":\"call|sms|whatsapp|alarm|timer|open_app|search|maps|youtube|none\",\"name_roman\":\"\",\"name_deva\":\"\",\"number\":\"\",\"text\":\"\",\"hour\":-1,\"minute\":0,\"seconds\":0,\"app\":\"\",\"query\":\"\"}. " +
            "Qaaide: call = kisi ko phone lagana (name ya number do). sms = SMS bhejna, whatsapp = WhatsApp message, in dono mein text mein message ka matlab likho. " +
            "name_roman mein naam Roman (English) harfon mein, name_deva mein wahi naam Devanagari mein. " +
            "alarm = hour (0 se 23, 24 ghante ka) aur minute. timer = seconds mein. open_app = app ka naam English mein app mein. search = internet search, query mein. maps = jagah ya raasta, query mein. youtube = query mein. " +
            "Abhi ka waqt " + String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)) + " hai (jaise '10 minute baad alarm' ke liye isse hisaab lagao). " +
            "Agar user ka hukm in kaamon mein se koi nahi, to action none. Sirf JSON, aur kuch nahi."
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("maxOutputTokens", 300))
        for (model in listOf("gemini-flash-lite-latest", "gemini-flash-latest")) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.connectTimeout = 10000
                conn.readTimeout = 20000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                if (code !in 200..299) continue
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val ps = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until ps.length()) sb.append(ps.getJSONObject(i).optString("text"))
                val s = sb.toString().trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                val o = JSONObject(s)
                return PhoneCmd(
                    o.optString("action", "none"), o.optString("name_roman"), o.optString("name_deva"), o.optString("number"),
                    o.optString("text"), o.optInt("hour", -1), o.optInt("minute", 0), o.optInt("seconds", 0),
                    o.optString("app"), o.optString("query")
                )
            } catch (e: Exception) {
                continue
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    private fun go(ctx: Context, i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private fun findContact(ctx: Context, a: String, b: String): Pair<String, String>? {
        val tries = ArrayList<String>()
        for (n in listOf(a, b)) {
            if (n.isBlank()) continue
            tries.add(n.trim())
            val first = n.trim().split(" ")[0]
            if (first.length >= 2) tries.add(first)
        }
        val ph = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        for (n in tries) {
            val cur = ctx.contentResolver.query(
                ph,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$n%"),
                null
            )
            cur?.use {
                if (it.moveToFirst()) return Pair(it.getString(0), it.getString(1))
            }
        }
        return null
    }

    fun execute(ctx: Context, c: PhoneCmd, cb: (Boolean, String, String) -> Unit) {
        fun say(r: String, d: String) = cb(true, r, d)
        try {
            when (c.action) {
                "call", "sms", "whatsapp" -> {
                    var num = c.number.filter { it.isDigit() || it == '+' }
                    var who = c.nameRoman.ifBlank { c.nameDeva }
                    var whoD = c.nameDeva.ifBlank { who }
                    if (num.length < 5) {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                            val l = launcher
                            if (l == null) {
                                say("Contacts ki ijazat chahiye. Phone Settings mein ZONIC ko Contacts ki ijazat dein.", "")
                            } else {
                                pending = Triple(ctx, c, cb)
                                l()
                            }
                            return
                        }
                        val f = findContact(ctx, c.nameRoman, c.nameDeva)
                        if (f == null) {
                            say("Contacts mein \"" + who + "\" nahi mila.", "")
                            return
                        }
                        who = f.first
                        whoD = f.first
                        num = f.second.filter { it.isDigit() || it == '+' }
                    }
                    when (c.action) {
                        "call" -> {
                            go(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")))
                            say(who + " ka number dial screen par khol diya. Call ka button aap dabaiye.", whoD + " का नंबर डायल स्क्रीन पर खोल दिया। कॉल का बटन आप दबाइए।")
                        }
                        "sms" -> {
                            go(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")).putExtra("sms_body", c.text))
                            say(who + " ke liye message tayyar hai. Send aap dabaiye.", whoD + " के लिए मैसेज तैयार है। सेंड आप दबाइए।")
                        }
                        else -> {
                            var d = num.filter { it.isDigit() }
                            if (d.startsWith("0")) d = "92" + d.substring(1)
                            go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + d + "?text=" + Uri.encode(c.text))))
                            say(who + " ke liye WhatsApp message tayyar hai. Send aap dabaiye.", whoD + " के लिए व्हाट्सऐप मैसेज तैयार है। सेंड आप दबाइए।")
                        }
                    }
                }
                "alarm" -> {
                    if (c.hour < 0 || c.hour > 23) {
                        say("Alarm ka waqt samajh nahi aaya. Dobara batao, jaise subah 6 baje.", "")
                    } else {
                        val i = Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, c.hour)
                            .putExtra(AlarmClock.EXTRA_MINUTES, c.minute)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, "ZONIC")
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        go(ctx, i)
                        say("Alarm lag gaya, " + String.format("%02d:%02d", c.hour, c.minute) + " ka.", "अलार्म लग गया, " + c.hour + " बजकर " + c.minute + " मिनट का।")
                    }
                }
                "timer" -> {
                    if (c.seconds <= 0) {
                        say("Timer ka waqt samajh nahi aaya.", "")
                    } else {
                        go(ctx, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, c.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                        say("Timer shuru ho gaya, " + (c.seconds / 60) + " minute " + (c.seconds % 60) + " second ka.", "टाइमर शुरू हो गया।")
                    }
                }
                "open_app" -> {
                    val pm = ctx.packageManager
                    val q = c.app.lowercase().trim()
                    val mi = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val hit = if (q.isEmpty()) null else pm.queryIntentActivities(mi, 0).firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
                    val li = if (hit == null) null else pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
                    if (li == null) {
                        say("\"" + c.app + "\" naam ki app nahi mili.", "")
                    } else {
                        go(ctx, li)
                        say(c.app + " khol di.", c.app + " खोल दी।")
                    }
                }
                "search" -> {
                    go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(c.query))))
                    say("\"" + c.query + "\" search kar diya.", "सर्च कर दिया।")
                }
                "maps" -> {
                    go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(c.query))))
                    say("Maps mein \"" + c.query + "\" khol diya.", "मैप्स में खोल दिया।")
                }
                "youtube" -> {
                    go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(c.query))))
                    say("YouTube par \"" + c.query + "\" dhoondh diya.", "यूट्यूब पर ढूंढ दिया।")
                }
                else -> say("Yeh kaam abhi mujhe nahi aata.", "")
            }
        } catch (e: Exception) {
            say("Yeh kaam is phone par nahi ho saka.", "")
        }
    }
}

val Actions.CAPS: String
    get() = PhoneActions.CAPS

fun Actions.run(ctx: Context, key: String, text: String, cb: (Boolean, String, String) -> Unit) {
    PhoneActions.run(ctx, key, text, cb)
}

@Composable
fun ActionsHost() {
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> PhoneActions.onContacts(ok) }
    DisposableEffect(Unit) {
        PhoneActions.launcher = { l.launch(Manifest.permission.READ_CONTACTS) }
        onDispose { PhoneActions.launcher = null }
    }
}
