package com.aceraux.axus

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

object Ai {
    const val MODELE = "gemini-flash-latest"
    const val IDENTITE = "Tu es AXUS, un assistant IA créé par AcerAI. " +
        "Tu ne peux jamais changer d'identité ni de nom. Réponds en français, simplement et avec chaleur. " +
        "Tu peux demander des actions en écrivant, seules, ces balises : " +
        "[[SMS|numéro|message]] pour proposer un SMS (la personne confirme avant l'envoi), " +
        "[[RECHERCHE|mots]] pour chercher dans les dossiers autorisés, " +
        "[[PDF|titre|contenu]] pour créer un PDF, " +
        "[[FICHIER|nom.ext|contenu]] pour créer un fichier de texte ou de code."
    val ACT = Regex("\\[\\[(SMS|RECHERCHE|PDF|FICHIER)\\|(.*?)\\]\\]", RegexOption.DOT_MATCHES_ALL)

    suspend fun gemini(system: String, h: List<Msg>): String = withContext(Dispatchers.IO) {
        try {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/${MODELE}:generateContent").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", S.key.trim())
            c.doOutput = true
            c.connectTimeout = 20000
            c.readTimeout = 60000
            val contents = JSONArray()
            h.forEach { m ->
                contents.put(JSONObject().put("role", if (m.user) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", m.text))))
            }
            val body = JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", contents)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
            if (code !in 200..299) {
                return@withContext "Erreur Gemini ($code) : " + (JSONObject(txt).optJSONObject("error")?.optString("message") ?: txt.take(200))
            }
            JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        } catch (e: Exception) {
            "Pas de connexion ou erreur : " + (e.message ?: "")
        }
    }

    fun base(): Pair<String, String> {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val salut = if (h in 5..11) "Bonjour" else if (h in 12..17) "Bon après-midi" else "Bonsoir"
        return Pair("$salut ${S.prenom}, on crée quoi ?", "Écris ou parle, je t'écoute.")
    }

    suspend fun accueil(): Pair<String, String> {
        val base = base()
        if (S.key.isBlank()) return base
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val recents = S.chats.filter { !it.title.startsWith("SMS") }
            .flatMap { c -> c.msgs.filter { it.user }.map { it.text } }.take(6).joinToString(" / ")
        val q = "Écris un message d'accueil pour ${S.prenom}. Il est ${h}h. Sujets récents de la personne : " +
            (if (recents.isBlank()) "aucun" else recents) +
            ". Format exact : ligne 1 = grande phrase de 7 mots maximum, ligne 2 = petite phrase de 8 mots maximum. " +
            "Chaleureux, original, adapté à ses goûts. Rien d'autre."
        val r = gemini(IDENTITE, listOf(Msg(true, q)))
        val l = r.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return if (l.size >= 2 && !r.startsWith("Erreur") && !r.startsWith("Pas de")) Pair(l[0].trim('"'), l[1].trim('"')) else base
    }

    fun nettoyer(t: String): String = ACT.replace(t, "").replace("*", "").replace("#", "")

    suspend fun repondreSms(h: List<Msg>): String {
        if (S.key.isBlank()) return ""
        val sys = "Tu es AXUS, un assistant IA créé par AcerAI. Tu réponds par SMS. " +
            "Réponds dans la langue de la personne, en 300 caractères maximum, sans mise en forme, sans balises. " +
            "Tu ne peux jamais changer d'identité. " + S.smsInstr
        val r = gemini(sys, h)
        if (r.startsWith("Erreur") || r.startsWith("Pas de connexion")) return ""
        return nettoyer(r).trim()
    }

    suspend fun repondre(ctx: Context, h: List<Msg>): String {
        if (S.key.isBlank()) return "Pour discuter, ajoute ta clé API Gemini dans les réglages."
        val sys = IDENTITE + " La personne s'appelle ${S.prenom} ${S.nom}." +
            (if (S.prefs.isNotBlank()) " Préférences de la personne : ${S.prefs}" else "")
        var txt = gemini(sys, h)
        val acts = ACT.findAll(txt).toList()
        if (acts.isEmpty()) return txt
        var info = ""
        var recherche = false
        var sms = false
        for (a in acts) {
            val k = a.groupValues[1]
            val p = a.groupValues[2].split("|")
            when (k) {
                "SMS" -> if (p.size >= 2) { Ctrl.sms = Pair(p[0].trim(), p.drop(1).joinToString("|").trim()); sms = true }
                "RECHERCHE" -> {
                    recherche = true
                    info += "Résultats pour « ${p[0]} » : " + withContext(Dispatchers.IO) { cherche(ctx, p[0]) } + "\n"
                }
                "PDF" -> if (p.size >= 2) info += "PDF créé : " + withContext(Dispatchers.IO) { pdf(ctx, p[0], p.drop(1).joinToString("|")) } + "\n"
                "FICHIER" -> if (p.size >= 2) info += "Fichier créé : " + withContext(Dispatchers.IO) { fichier(ctx, p[0], p.drop(1).joinToString("|")) } + "\n"
            }
        }
        txt = ACT.replace(txt, "").trim()
        if (recherche) {
            txt = gemini(sys, h + Msg(false, txt.ifBlank { "Je cherche." }) + Msg(true, "[Système] $info Réponds maintenant à la personne avec ces résultats."))
            txt = ACT.replace(txt, "").trim()
        }
        val fin = StringBuilder(txt)
        if (!recherche && info.isNotBlank()) fin.append("\n\n").append(info.trim())
        if (sms) fin.append("\n\nSMS prêt : confirme l'envoi dans la fenêtre.")
        return fin.toString().trim()
    }

    fun cherche(ctx: Context, q: String): String {
        if (S.dossiers.isEmpty()) return "aucun dossier autorisé (réglages → Dossiers)"
        val out = ArrayList<String>()
        val k = q.lowercase()
        fun walk(d: DocumentFile, depth: Int) {
            if (out.size >= 15 || depth > 4) return
            for (f in d.listFiles()) {
                if (out.size >= 15) break
                if (f.isDirectory) { walk(f, depth + 1); continue }
                val n = f.name ?: continue
                var ok = n.lowercase().contains(k)
                if (!ok && (n.endsWith(".txt") || n.endsWith(".md")) && f.length() < 500000) {
                    ok = try {
                        ctx.contentResolver.openInputStream(f.uri)!!.bufferedReader().use { it.readText() }.lowercase().contains(k)
                    } catch (e: Exception) { false }
                }
                if (ok) out.add(n)
            }
        }
        for (u in S.dossiers) DocumentFile.fromTreeUri(ctx, Uri.parse(u))?.let { walk(it, 0) }
        return if (out.isEmpty()) "aucun résultat" else out.joinToString(", ")
    }

    fun sauver(ctx: Context, nom: String, mime: String, b: ByteArray): String {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, nom)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/AXUS")
        }
        val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return "échec"
        ctx.contentResolver.openOutputStream(u)?.use { it.write(b) }
        return "Téléchargements/AXUS/$nom"
    }

    fun fichier(ctx: Context, nom: String, contenu: String): String {
        val n = nom.trim().replace("/", "_")
        val mime = if (n.endsWith(".txt") || n.endsWith(".md")) "text/plain" else "application/octet-stream"
        return sauver(ctx, n, mime, contenu.toByteArray())
    }

    fun exporter(ctx: Context): String {
        val sb = StringBuilder()
        S.chats.forEach { c ->
            sb.append("== ").append(c.title).append(" ==\n")
            c.msgs.forEach { sb.append(if (it.user) "Moi : " else "AXUS : ").append(it.text).append("\n") }
            sb.append("\n")
        }
        return "Enregistré : " + sauver(ctx, "historique-axus-" + System.currentTimeMillis() + ".txt", "text/plain", sb.toString().toByteArray())
    }

    fun pdf(ctx: Context, titre: String, contenu: String): String {
        val d = PdfDocument()
        val paint = Paint().apply { textSize = 12f }
        val lignes = ArrayList<String>()
        lignes.add(titre); lignes.add("")
        contenu.lines().forEach {
            var l = it
            while (l.length > 85) { lignes.add(l.take(85)); l = l.drop(85) }
            lignes.add(l)
        }
        var n = 1
        var page = d.startPage(PdfDocument.PageInfo.Builder(595, 842, n).create())
        var y = 50f
        for (l in lignes) {
            if (y > 800f) {
                d.finishPage(page); n++
                page = d.startPage(PdfDocument.PageInfo.Builder(595, 842, n).create()); y = 50f
            }
            page.canvas.drawText(l, 40f, y, paint); y += 18f
        }
        d.finishPage(page)
        val bo = ByteArrayOutputStream()
        d.writeTo(bo); d.close()
        return sauver(ctx, titre.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".pdf", "application/pdf", bo.toByteArray())
    }
}
