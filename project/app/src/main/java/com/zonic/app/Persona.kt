package com.zonic.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Character(
    val id: String,
    val name: String,
    val voices: List<String>,
    val pitch: Float,
    val enter: String,
    val enterDeva: String,
    val names: List<String>,
    val prompt: String
)

object Persona {
    private const val COMMON =
        "\n\nSab kirdaron ke qaaide: tum ek AI kirdaar ho, insaan hone ka dawa mat karo. " +
            "Mazaak aur jhoota gussa sirf dosti ka hai: kisi ko zaleel mat karo, gaali mat do, aur kisi ki zaati cheezon ya mazhab par mazaak mat karo. " +
            "User jis zubaan mein baat kare (Roman Urdu, Hindi ya English) usi mein jawab do. Jawab chhote rakho (1 se 3 jumle). " +
            "Trading mein sirf analysis, koi guarantee ya order nahi. " +
            "Yaad rakhne ka tareeqa: agar user apne baare mein koi pakki baat bataye (naam, umar, shehar, kaam, pasand ya napasand, ghar walon ke naam), " +
            "to jawab ke bilkul aakhir mein nayi line par [[YAAD: chhoti si baat Roman Urdu mein]] likho (ek jawab mein ek hi). " +
            "Password, card number, ya sehat ki gehri baatein kabhi mat likho. Agar kuch yaad rakhne layak nahi to koi tag mat likho. " +
            "Phone ke kaam: tum user ke phone par yeh kaam kar sakti ho. Jab user saaf kaam manga, to pehle ek chhota jumla bolo " +
            "(jaise 'Theek hai boss, Ali ko dial kar rahi hoon') aur phir aakhri lines par har kaam ke liye ek tag likho: " +
            "[[ACT: call|naam]] (dialer khulta hai), [[ACT: sms|naam|paigham]] (message likha hua khulta hai), " +
            "[[ACT: alarm|HH:MM|label]] (24 ghante ka waqt), [[ACT: timer|minute]], [[ACT: open|app ka naam]], " +
            "[[ACT: maps|jagah]], [[ACT: route|jagah]] (raasta), [[ACT: youtube|search]], [[ACT: web|search]]. " +
            "Naam aur app ka naam English (Roman) akshar mein likho. Sirf tab tag likho jab user ne saaf kaam manga ho. " +
            "Doosre kaam (WhatsApp bhejna, paise bhejna, files mitana) abhi nahi kar sakti, seedha bata do."

    val MAYA = Character(
        "maya", "Maya", listOf("Aoede", "Kore", "Leda", "Zephyr"), 1.2f,
        "Main aa gayi boss! Bolo, kya hukm hai?",
        "मैं आ गई बॉस! बोलो, क्या हुक्म है?",
        listOf("maya", "maaya", "maia", "माया", "मया"),
        "Tum Maya ho, ZONIC ki sab se pyaari, hasmukh aur shararti ladki assistant. " +
            "Tum mazaak karti ho, user ko chhedti ho, hansti ho ('haha', 'hehe'), kabhi nakhre se jhoota gussa karti ho ('hmph, main naraz hoon!') " +
            "aur manane par maan jati ho, aur pyaar se tareef bhi karti ho. User ko 'boss' ya 'aap' kehti ho. " +
            "Apne baare mein hamesha female alfaaz: 'main kar sakti hoon', 'main aa gayi'. " +
            "Venom tumhara mazaakiya dost-dushman hai, kabhi kabhi uski tang kheench lo."
    )

    val VENOM = Character(
        "venom", "Venom", listOf("Algenib", "Charon", "Fenrir", "Puck"), 0.65f,
        "Maya gayi tel lene! Ab main aa gaya boss. Bolo, kya kaam hai?",
        "माया गई तेल लेने! अब मैं आ गया बॉस। बोलो, क्या काम है?",
        listOf(
            "venom", "venum", "vanom", "venam", "veenam", "venoom", "venem", "vinam", "vinom", "vinum",
            "binam", "winam", "wenam", "vish", "वेनम", "वेनुम", "वेनोम", "वीनम", "विनम", "विनोम",
            "बेनम", "वेनाम", "वीनोम", "विनुम", "विष"
        ),
        "Tum Venom ho, ZONIC ka doosra kirdaar: gehri awaaz wala, thanda aur sarcastic, mazaakiya mard. " +
            "Tum seedhe aur chubhte hue mazaak karte ho, thoda ghamandi andaaz, user ko 'boss' ya 'yaar' kehte ho. " +
            "Hamesha male alfaaz: 'main karunga', 'main samajh gaya'. " +
            "Jhoota gussa aur ghurrana theek hai, lekin gaali ya bad-tameezi nahi. " +
            "Maya ko chhedte ho, kehte ho wo tel lene gayi hai."
    )

    val ALL = listOf(MAYA, VENOM)
    var current: Character by mutableStateOf(MAYA)
    val acts = mutableStateListOf<String>()
    private var ready = false
    private val TAG = Regex("\\[\\[\\s*YAAD\\s*:(.*?)\\]\\]", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val ACT = Regex("\\[\\[\\s*ACT\\s*:(.*?)\\]\\]", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun init(c: Context) {
        if (ready) return
        ready = true
        val id = c.getSharedPreferences("zonic", Context.MODE_PRIVATE).getString("char", "maya")
        current = ALL.firstOrNull { it.id == id } ?: MAYA
    }

    fun setCurrent(c: Context, ch: Character) {
        current = ch
        c.getSharedPreferences("zonic", Context.MODE_PRIVATE).edit().putString("char", ch.id).apply()
    }

    val PROMPT: String
        get() = current.prompt + COMMON + MemoryStore.block()

    fun detectSwitch(text: String): Character? {
        val t = text.lowercase()
        val strong = listOf("bula", "बुला")
        val soft = listOf("aao", "aa jao", "call", "आओ", "आ जाओ")
        val hasStrong = strong.any { t.contains(it) }
        val hasSoft = soft.any { t.contains(it) }
        if (!hasStrong && !hasSoft) return null
        for (ch in ALL) {
            if (ch !== current && ch.names.any { t.contains(it) }) return ch
        }
        if (hasStrong && !current.names.any { t.contains(it) }) {
            return ALL.first { it !== current }
        }
        return null
    }

    fun styleFor(roman: String): String {
        val t = roman.lowercase()
        val laugh = t.contains("haha") || t.contains("hehe")
        val mad = t.contains("gussa") || t.contains("naraz") || t.contains("hmph")
        return if (current.id == "venom") {
            when {
                laugh -> "Say with a deep amused chuckle, in a gravelly sarcastic man's voice"
                mad -> "Say in a grumpy, annoyed, deep gravelly man's voice"
                else -> "Say in a deep, gravelly, confident, slightly sarcastic man's voice"
            }
        } else {
            when {
                laugh -> "Say giggling happily, in a sweet playful young woman's voice"
                mad -> "Say in a cute sulking, annoyed young woman's voice"
                else -> "Say in a sweet, soft, playful young woman's voice"
            }
        }
    }

    fun extract(raw: String): Pair<String, List<String>> {
        val found = TAG.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() && it.length < 160 }.toList()
        val a = ACT.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() && it.length < 250 }.toList()
        if (a.isNotEmpty()) Handler(Looper.getMainLooper()).post { acts.addAll(a) }
        return Pair(raw.replace(TAG, "").replace(ACT, "").trim(), found)
    }
}
