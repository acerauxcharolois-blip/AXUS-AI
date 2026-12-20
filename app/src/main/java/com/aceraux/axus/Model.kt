package com.aceraux.axus

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

class Msg(val user: Boolean, val text: String)
class Chat(val id: Long, var title: String, val msgs: SnapshotStateList<Msg> = mutableStateListOf())

object S {
    lateinit var p: SharedPreferences
    var ready = false
    val chats = mutableStateListOf<Chat>()
    var cur by mutableStateOf<Chat?>(null)
    var salut by mutableStateOf<Pair<String, String>?>(null)
    var prenom by mutableStateOf("")
    var nom by mutableStateOf("")
    var key by mutableStateOf("")
    var prefs by mutableStateOf("")
    var smsInstr by mutableStateOf("")
    var smsOn by mutableStateOf(false)
    var vitesse by mutableStateOf(1f)
    var volume by mutableStateOf(1f)
    val dossiers = mutableStateListOf<String>()

    @Synchronized
    fun ensure(c: Context) {
        if (ready) return
        init(c.applicationContext)
        ready = true
    }

    private fun init(c: Context) {
        p = c.getSharedPreferences("axus", 0)
        prenom = p.getString("prenom", "") ?: ""
        nom = p.getString("nom", "") ?: ""
        key = p.getString("key", "") ?: ""
        prefs = p.getString("prefs", "") ?: ""
        smsInstr = p.getString("smsInstr", "") ?: ""
        smsOn = p.getBoolean("smsOn", false)
        vitesse = p.getFloat("vit", 1f)
        volume = p.getFloat("vol", 1f)
        val a = JSONArray(p.getString("chats", "[]"))
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val ch = Chat(o.getLong("id"), o.getString("t"))
            val m = o.getJSONArray("m")
            for (j in 0 until m.length()) {
                val x = m.getJSONObject(j)
                ch.msgs.add(Msg(x.getBoolean("u"), x.getString("x")))
            }
            chats.add(ch)
        }
        val d = JSONArray(p.getString("dossiers", "[]"))
        for (i in 0 until d.length()) dossiers.add(d.getString(i))
    }

    fun chatSms(n: String): Chat {
        val titre = "SMS · $n"
        return chats.firstOrNull { it.title == titre }
            ?: Chat(System.currentTimeMillis(), titre).also { chats.add(0, it) }
    }

    fun save() {
        val a = JSONArray()
        chats.forEach { c ->
            val m = JSONArray()
            c.msgs.forEach { x -> m.put(JSONObject().put("u", x.user).put("x", x.text)) }
            a.put(JSONObject().put("id", c.id).put("t", c.title).put("m", m))
        }
        p.edit().putString("prenom", prenom).putString("nom", nom).putString("key", key)
            .putString("prefs", prefs).putString("smsInstr", smsInstr).putBoolean("smsOn", smsOn)
            .putFloat("vit", vitesse).putFloat("vol", volume)
            .putString("chats", a.toString())
            .putString("dossiers", JSONArray(dossiers).toString()).apply()
    }
}

object Ctrl {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null
    var charge by mutableStateOf(false)
    var sms by mutableStateOf<Pair<String, String>?>(null)

    fun envoyer(ctx: Context, txt: String, fin: (String) -> Unit = {}) {
        if (txt.isBlank() || charge) return
        val ch = S.cur ?: Chat(System.currentTimeMillis(), txt.take(30)).also { S.chats.add(0, it); S.cur = it }
        ch.msgs.add(Msg(true, txt)); charge = true; S.save()
        job = scope.launch {
            val rep = Ai.repondre(ctx.applicationContext, ch.msgs.toList())
            ch.msgs.add(Msg(false, rep)); charge = false; S.save(); fin(rep)
        }
    }

    fun stop() { job?.cancel(); charge = false; V.stop() }
}
