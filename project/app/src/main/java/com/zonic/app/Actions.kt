package com.zonic.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

object Actions {
    fun needsContacts(a: String): Boolean = a.startsWith("call|") || a.startsWith("sms|")

    fun hasContacts(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun go(c: Context, i: Intent): Boolean {
        return try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun findNumber(c: Context, name: String): String? {
        val cur = c.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + name + "%"),
            null
        ) ?: return null
        cur.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun one(c: Context, a: String): String {
        val p = a.split("|").map { it.trim() }
        val arg = p.getOrElse(1) { "" }
        return when (p[0].lowercase()) {
            "call" -> {
                val n = findNumber(c, arg)
                if (n == null) "'" + arg + "' naam ka contact nahi mila"
                else if (go(c, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))) arg + " ka number dial screen par hai, call dabao"
                else "Dialer nahi khula"
            }
            "sms" -> {
                val n = findNumber(c, arg)
                if (n == null) "'" + arg + "' naam ka contact nahi mila"
                else {
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n)))
                    i.putExtra("sms_body", p.getOrElse(2) { "" })
                    if (go(c, i)) arg + " ko message taiyar hai, Send dabao" else "Messages app nahi khuli"
                }
            }
            "alarm" -> {
                val t = arg.split(":")
                val h = t[0].trim().toIntOrNull()
                val m = t.getOrElse(1) { "0" }.trim().toIntOrNull()
                if (h == null || m == null || h !in 0..23 || m !in 0..59) "Alarm ka waqt samajh nahi aaya"
                else {
                    val i = Intent(AlarmClock.ACTION_SET_ALARM)
                    i.putExtra(AlarmClock.EXTRA_HOUR, h)
                    i.putExtra(AlarmClock.EXTRA_MINUTES, m)
                    i.putExtra(AlarmClock.EXTRA_MESSAGE, p.getOrElse(2) { "ZONIC" })
                    i.putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    if (go(c, i)) "Alarm " + h + ":" + (if (m < 10) "0" else "") + m + " ka laga diya" else "Alarm nahi laga"
                }
            }
            "timer" -> {
                val m = arg.toIntOrNull()
                if (m == null || m <= 0) "Timer ka waqt samajh nahi aaya"
                else {
                    val i = Intent(AlarmClock.ACTION_SET_TIMER)
                    i.putExtra(AlarmClock.EXTRA_LENGTH, m * 60)
                    i.putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    if (go(c, i)) "$m minute ka timer chalu" else "Timer nahi laga"
                }
            }
            "open" -> {
                val pm = c.packageManager
                val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val hit = pm.queryIntentActivities(q, 0).firstOrNull {
                    it.loadLabel(pm).toString().lowercase().contains(arg.lowercase())
                }
                val li = hit?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
                if (li != null && go(c, li)) arg + " khol rahi hoon" else "'" + arg + "' app nahi mili"
            }
            "maps" -> if (go(c, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(arg))))) "Maps mein " + arg else "Maps nahi khuli"
            "route" -> if (go(c, Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(arg))))) arg + " ka raasta" else "Maps nahi khuli"
            "youtube" -> if (go(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(arg))))) "YouTube par " + arg else "YouTube nahi khuli"
            "web" -> if (go(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(arg))))) "Google par " + arg else "Browser nahi khula"
            else -> ""
        }
    }

    fun run(c: Context, acts: List<String>): String =
        acts.map { one(c, it) }.filter { it.isNotBlank() }.joinToString("\n")
}

@Composable
fun rememberActionRunner(): (List<String>) -> Unit {
    val ctx = LocalContext.current
    val hold = remember { arrayOf<List<String>>(emptyList()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val l = hold[0]
        hold[0] = emptyList()
        if (l.isNotEmpty()) {
            val msg = if (ok) Actions.run(ctx, l) else "Contacts ki ijazat nahi mili"
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }
    return remember<(List<String>) -> Unit> {
        { acts ->
            if (acts.any { Actions.needsContacts(it) } && !Actions.hasContacts(ctx)) {
                hold[0] = acts
                launcher.launch(Manifest.permission.READ_CONTACTS)
            } else {
                val msg = Actions.run(ctx, acts)
                if (msg.isNotBlank()) Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}
