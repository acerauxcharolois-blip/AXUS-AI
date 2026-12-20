package com.aceraux.axus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlin.math.*

val CAPS = listOf(
    "Je vérifie les données de ton téléphone", "Je cherche sur le web", "Je prépare le PDF",
    "Je cherche dans tes notes", "J'écris le code", "Je construis le plan"
)

@Composable
fun Vocal(fin: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var etat by remember { mutableStateOf(if (Whisper.pret(ctx)) "ecoute" else "telecharge") }
    var progres by remember { mutableStateOf(0) }
    var erreur by remember { mutableStateOf("") }
    var entendu by remember { mutableStateOf("") }
    var reponse by remember { mutableStateOf("") }
    var cap by remember { mutableStateOf(CAPS[0]) }
    var muet by remember { mutableStateOf(false) }
    val vivant = remember { booleanArrayOf(true) }
    val mic = rememberMic()

    suspend fun parler(t: String): Boolean {
        val fini = CompletableDeferred<Unit>()
        V.speak(t) { fini.complete(Unit) }
        val veille = scope.async(Dispatchers.Default) { Ear.voixDetectee() }
        var coupee = false
        while (!fini.isCompleted && vivant[0]) {
            if (veille.isCompleted && veille.await()) { coupee = true; break }
            delay(60)
        }
        veille.cancelAndJoin()
        if (coupee) { V.baisser(); V.stop(); delay(200); V.restaurer() }
        return coupee
    }

    suspend fun boucle() {
        while (vivant[0]) {
            while (muet && vivant[0]) delay(200)
            etat = "ecoute"; entendu = ""
            val pcm = Ear.ecouterPhrase()
            if (!vivant[0]) return
            if (pcm == null) continue
            etat = "reflechit"; cap = CAPS[0]
            val texte = Whisper.transcrire(ctx, pcm)
            if (texte.length < 2) continue
            entendu = texte
            Ctrl.envoyer(ctx, texte)
            delay(300)
            while (Ctrl.charge && vivant[0]) delay(100)
            if (!vivant[0]) return
            val rep = S.cur?.msgs?.lastOrNull()?.takeIf { !it.user }?.text ?: ""
            if (rep.isBlank()) continue
            reponse = Ai.nettoyer(rep); etat = "parle"
            parler(reponse)
        }
    }

    fun couper() {
        if (etat == "coupe") return
        vivant[0] = false
        V.stop()
        if (Ctrl.charge) Ctrl.stop()
        etat = "coupe"
    }

    LaunchedEffect(Unit) {
        if (!Whisper.pret(ctx)) {
            val e = Whisper.telecharger(ctx) { progres = it }
            if (e != null) { erreur = e; return@LaunchedEffect }
        }
        progres = 100
        try { Whisper.prechauffer(ctx) } catch (e: Throwable) { erreur = "Whisper : " + (e.message ?: e.toString()); return@LaunchedEffect }
        etat = "ecoute"
        mic { scope.launch { boucle() } }
    }

    DisposableEffect(Unit) {
        onDispose { vivant[0] = false; V.stop(); if (Ctrl.charge) Ctrl.stop() }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (etat) {
                "telecharge" -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Je télécharge Whisper", fontSize = 19.sp, fontWeight = FontWeight.Light)
                    Text("Une seule fois, environ 100 Mo", color = Gris, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    LinearProgressIndicator(progress = { progres / 100f }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Text(if (erreur.isNotBlank()) erreur else if (progres >= 100) "Préparation…" else "$progres %", color = Gris, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                "coupe" -> Dissolve { fin() }
                "reflechit" -> Activite { cap = CAPS[it] }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Bulle(260.dp, 0f, if (etat == "parle") 0.09f else 0.05f)
                    Spacer(Modifier.height(18.dp))
                    Text(if (etat == "parle") "AXUS te répond" else "AXUS t'écoute", fontSize = 19.sp, fontWeight = FontWeight.Light, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(10.dp))
                    val sous = if (etat == "parle") reponse else if (erreur.isNotBlank()) erreur else "Parle, je réponds à voix haute"
                    Text(sous, fontSize = 14.sp, color = Gris, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (etat != "coupe") {
            Text(
                if (etat == "reflechit") cap else if (entendu.isNotBlank()) "« $entendu »" else "",
                Modifier.fillMaxWidth().padding(horizontal = 24.dp), color = Gris, fontSize = 13.sp,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center) {
                Box(
                    Modifier.size(54.dp).alpha(if (muet || etat == "parle") 0.35f else 1f).clip(CircleShape).background(Verre)
                        .border(1.dp, Trait, CircleShape).clickable { muet = !muet },
                    contentAlignment = Alignment.Center
                ) { Ico("mic", 24.dp) }
                Spacer(Modifier.width(18.dp))
                Box(
                    Modifier.size(54.dp).clip(CircleShape).background(Verre).border(1.dp, Trait, CircleShape).clickable { vivant[0] = false; V.stop(); fin() },
                    contentAlignment = Alignment.Center
                ) { Ico("kbd", 24.dp) }
                Spacer(Modifier.width(18.dp))
                Box(
                    Modifier.size(54.dp).clip(CircleShape).background(Color(0xFFEF4444)).clickable { couper() },
                    contentAlignment = Alignment.Center
                ) { Ico("x", 24.dp) }
            }
        }
    }
}

@Composable
fun Dissolve(onDone: () -> Unit) {
    val prog = remember { Animatable(0f) }
    LaunchedEffect(Unit) { prog.animateTo(1f, tween(2300, easing = LinearEasing)); onDone() }
    val u = temps()
    Canvas(Modifier.fillMaxSize()) {
        val n = 110
        val cx = size.width / 2
        val cy = size.height / 2
        val m = size.width * 0.3f
        val rd = m * 0.042f
        val t = prog.value * 2.3f
        val sx = sin(u * 1.1f) + 0.6f * sin(u * 1.73f)
        val sy = cos(u * 0.83f) + 0.5f * sin(u * 2.29f)
        for (i in 0 until n) {
            val a0 = i * 2.39996f
            val rr = m * sqrt((i + 0.5f) / n)
            val a = a0 + 0.25f * sin(u * 0.7f + rr / 14f)
            val dx = rr * cos(a)
            val dy = rr * sin(a)
            val w = sin((dx * sx + dy * sy) * 2.6f / m - u * 3f)
            val x0 = cx + dx * (1 + 0.05f * w)
            val y0 = cy + dy * (1 + 0.05f * w)
            val edge = min(1f, abs(dx) / m)
            val left = if (edge < 0.06f) i % 2 == 0 else dx < 0
            val r = abs(sin(i * 12.9898f) * 43758.547f) % 1f
            val dl = (1 - edge) * 0.5f + r * 0.15f
            val p = ((t - dl) / 1.3f).coerceIn(0f, 1f)
            val e = p.pow(2.2f)
            val xt = if (left) -40f else size.width + 40f
            val x = x0 + (xt - x0) * e
            val y = y0 + (r - 0.5f) * size.height * 0.5f * e
            val ci = ((a0 % 6.2832f) / 6.2832f * 5).toInt().coerceIn(0, 4)
            drawCircle(COL[ci].copy(alpha = (0.65f + 0.35f * w) * (1 - p.pow(4f))), rd, Offset(x, y))
        }
    }
}

@Composable
fun Activite(onEtape: (Int) -> Unit) {
    val u = temps()
    val noms = listOf("Données", "Web", "PDF", "Notes", "Code", "Plan")
    val pos = listOf(0.03f to 0.02f, 0.57f to 0.02f, 0.01f to 0.42f, 0.61f to 0.42f, 0.03f to 0.82f, 0.57f to 0.82f)
    val ordre = listOf(0, 3, 2, 4, 5, 1)
    val etape = (u / 2.5f).toInt() % 6
    val courant = ordre[etape]
    LaunchedEffect(courant) { onEtape(courant) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
        val bw = maxWidth
        val bh = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            for (i in 0 until 6) {
                val f = Offset(pos[i].first * size.width + 55.dp.toPx(), pos[i].second * size.height + 28.dp.toPx())
                val on = i == courant
                val dx = f.x - c.x
                val dy = f.y - c.y
                val len = hypot(dx, dy)
                val px = -dy / len
                val py = dx / len
                val mid = Offset((c.x + f.x) / 2, (c.y + f.y) / 2)
                for (j in 0..2) {
                    val o = sin(u * 1.3f + j * 2f + i) * 22f + (j - 1) * 20f
                    val qx = mid.x + px * o
                    val qy = mid.y + py * o
                    val p = Path().apply {
                        moveTo(c.x, c.y)
                        quadraticBezierTo(qx, qy, f.x, f.y)
                    }
                    drawPath(p, COL[(i + j) % 5].copy(alpha = if (on) 0.9f else 0.25f), style = Stroke(width = 1.5f))
                    if (on && j == 1) {
                        val tt = (u * 0.55f) % 1f
                        val a = 1 - tt
                        drawCircle(Color.White, 3.5f, Offset(a * a * c.x + 2 * a * tt * qx + tt * tt * f.x, a * a * c.y + 2 * a * tt * qy + tt * tt * f.y))
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.Center)) { Bulle(120.dp) }
        for (i in 0 until 6) {
            val on = i == courant
            val fait = ordre.indexOf(i) < etape
            Box(
                Modifier.offset(x = bw * pos[i].first, y = bh * pos[i].second).size(110.dp, 56.dp)
                    .background(Color(0xFF0B0B12), RoundedCornerShape(14.dp))
                    .border(1.dp, if (on) COL[0] else Trait, RoundedCornerShape(14.dp))
                    .padding(10.dp)
            ) {
                Column {
                    Text(noms[i], fontSize = 14.sp, fontWeight = FontWeight.Light)
                    if (fait) Text("✓ vérifié", fontSize = 11.sp, color = Color(0xFF2DD4BF))
                }
                if (on) Box(Modifier.align(Alignment.BottomEnd)) { Bulle(26.dp) }
            }
        }
    }
}

@Composable
fun Titre(t: String) {
    Spacer(Modifier.height(22.dp))
    Text(t, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(8.dp))
}

@Composable
fun Bouton(t: String, plein: Boolean = false, onClick: () -> Unit) {
    if (plein) Button(onClick, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) { Text(t) }
    else OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text(t) }
}

@Composable
fun Reglages(fin: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun ouvrir(u: String) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) {} }
    var cle by remember { mutableStateOf(S.key) }
    var instr by remember { mutableStateOf(S.smsInstr) }
    var info by remember { mutableStateOf("") }
    var pretW by remember { mutableStateOf(Whisper.pret(ctx)) }
    var progres by remember { mutableStateOf(-1) }
    val permSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) { S.smsOn = true; S.save() } else info = "Permissions SMS refusées"
    }
    val picDossier = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            S.dossiers.add(u.toString()); S.save()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable(onClick = fin), contentAlignment = Alignment.CenterStart) { Text("←", fontSize = 22.sp) }
            Spacer(Modifier.weight(1f))
            Text("Réglages", fontSize = 16.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }
        Spacer(Modifier.height(8.dp))
        Bouton("Mes services", true) { ouvrir(SERVICES) }

        Titre("Mon nom")
        OutlinedTextField(S.prenom, { S.prenom = it; S.save() }, label = { Text("Prénom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(S.nom, { S.nom = it; S.save() }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Titre("Préférences de l'IA")
        OutlinedTextField(S.prefs, { S.prefs = it; S.save() }, minLines = 3, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Ex : réponds court, tutoie-moi…") })

        Titre("Clé API Gemini")
        OutlinedTextField(cle, { cle = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(8.dp))
        Bouton("Enregistrer la clé") { S.key = cle.trim(); S.save(); info = "Clé enregistrée ✓" }
        if (info.isNotBlank()) Text(info, color = Gris, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

        Titre("Assistant SMS")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Répondre automatiquement aux SMS", Modifier.weight(1f), fontSize = 14.sp)
            Switch(S.smsOn, { on ->
                if (on) permSms.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS))
                else { S.smsOn = false; S.save() }
            })
        }
        OutlinedTextField(instr, { instr = it }, minLines = 3, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Instruction pour les réponses SMS") })
        Spacer(Modifier.height(8.dp))
        Bouton("Enregistrer l'instruction") { S.smsInstr = instr; S.save(); info = "Instruction enregistrée ✓" }
        Spacer(Modifier.height(8.dp))
        Bouton("Désactiver l'économie de batterie") {
            try { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e: Exception) {}
        }

        Titre("Voix")
        Bouton(if (pretW) "Whisper installé ✓" else "Télécharger Whisper (environ 100 Mo)") {
            if (!pretW && progres < 0) scope.launch {
                progres = 0
                val e = Whisper.telecharger(ctx) { progres = it }
                progres = -1
                if (e == null) pretW = true else info = e
            }
        }
        if (progres >= 0) LinearProgressIndicator(progress = { progres / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Text("Vitesse", fontSize = 13.sp, color = Gris, modifier = Modifier.padding(top = 10.dp))
        Slider(S.vitesse, { S.vitesse = it }, valueRange = 0.5f..2f, onValueChangeFinished = { S.save() })
        Text("Volume", fontSize = 13.sp, color = Gris)
        Slider(S.volume, { S.volume = it }, valueRange = 0f..1f, onValueChangeFinished = { S.save() })
        Bouton("Télécharger d'autres voix") { try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (e: Exception) {} }

        Titre("Dossiers autorisés pour l'IA")
        S.dossiers.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("• " + (Uri.parse(d).lastPathSegment ?: d), Modifier.weight(1f), fontSize = 13.sp)
                Box(Modifier.size(32.dp).clickable { S.dossiers.remove(d); S.save() }, contentAlignment = Alignment.Center) { Ico("x", 16.dp, Gris) }
            }
        }
        Bouton("Autoriser un dossier") { picDossier.launch(null) }

        Spacer(Modifier.height(28.dp))
        HorizontalDivider(color = Trait)
        Titre("À propos")
        Text("AXUS, créé par AcerAI.", fontSize = 13.sp, color = Gris)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), "Site", Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable { ouvrir(SITE) })
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF1877F2)).clickable { ouvrir(FB_PAGE) }, contentAlignment = Alignment.Center) {
                Text("f", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
fun SmsDialog(num: String, msg: String) {
    val ctx = LocalContext.current
    @Suppress("DEPRECATION")
    fun envoyer() {
        try {
            val sm = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            sm.sendMultipartTextMessage(num, null, sm.divideMessage(msg), null, null)
            Toast.makeText(ctx, "SMS envoyé", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Échec : " + (e.message ?: ""), Toast.LENGTH_LONG).show()
        }
        Ctrl.sms = null
    }
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) envoyer() else Ctrl.sms = null
    }
    AlertDialog(
        onDismissRequest = { Ctrl.sms = null },
        title = { Text("Envoyer ce SMS ?") },
        text = { Text("À : $num\n\n$msg") },
        confirmButton = {
            TextButton({
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) envoyer()
                else l.launch(Manifest.permission.SEND_SMS)
            }) { Text("Envoyer") }
        },
        dismissButton = { TextButton({ Ctrl.sms = null }) { Text("Annuler") } }
    )
}
