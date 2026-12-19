package com.aceraux.axus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.SpeechRecognizer
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.*

@Composable
fun Vocal(fin: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var etat by remember { mutableStateOf("ecoute") }
    var info by remember { mutableStateOf("") }
    var reponse by remember { mutableStateOf("") }
    val vivant = remember { booleanArrayOf(true) }
    val mic = rememberMic()

    fun ecouter() {
        if (!vivant[0]) return
        etat = "ecoute"; info = ""
        V.listen(ctx, { info = it }, { t ->
            etat = "reflechit"
            Ctrl.envoyer(ctx, t) { rep ->
                if (vivant[0]) {
                    reponse = Ai.nettoyer(rep); etat = "parle"
                    V.speak(reponse) { ecouter() }
                }
            }
        }, { e ->
            if (vivant[0]) {
                if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) V.delayed(400) { ecouter() }
                else info = "Reconnaissance vocale indisponible ($e)"
            }
        })
    }

    DisposableEffect(Unit) {
        mic { ecouter() }
        onDispose { vivant[0] = false; if (Ctrl.charge) Ctrl.stop() else V.stop() }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (etat == "reflechit") Activite()
            else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Bulle(260.dp, 0f, if (etat == "parle") 0.09f else 0.05f)
                Spacer(Modifier.height(16.dp))
                Text(if (etat == "parle") "AXUS te répond" else "AXUS t'écoute", fontSize = 20.sp, fontWeight = FontWeight.Medium)
                val sous = if (etat == "parle") reponse else if (info.isNotBlank()) info else "Parle, je réponds à voix haute"
                Text(sous, fontSize = 14.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        Barre("", {}, if (etat == "parle") 0.35f else 1f, {}, "✕", { fin() })
    }
}

@Composable
fun Activite() {
    val cs = MaterialTheme.colorScheme
    val u = temps()
    val noms = listOf("Données", "Web", "PDF", "Notes", "Code", "Plan")
    val pos = listOf(0.03f to 0.02f, 0.57f to 0.02f, 0.01f to 0.44f, 0.61f to 0.44f, 0.03f to 0.86f, 0.57f to 0.86f)
    val ordre = listOf(0, 3, 2, 4, 5, 1)
    val etape = (u / 2.5f).toInt() % 6
    val courant = ordre[etape]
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
                    val p = Path().apply {
                        moveTo(c.x, c.y)
                        quadraticBezierTo(mid.x + px * o, mid.y + py * o, f.x, f.y)
                    }
                    drawPath(p, COL[(i + j) % 5].copy(alpha = if (on) 0.85f else 0.25f), style = Stroke(width = 1.5f))
                }
            }
        }
        Box(Modifier.align(Alignment.Center)) { Bulle(120.dp) }
        for (i in 0 until 6) {
            val on = i == courant
            val fait = ordre.indexOf(i) < etape
            Box(
                Modifier.offset(x = bw * pos[i].first, y = bh * pos[i].second).size(110.dp, 56.dp)
                    .background(cs.background, RoundedCornerShape(10.dp))
                    .border(1.dp, if (on) COL[0] else cs.outline, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Column {
                    Text(noms[i], fontSize = 14.sp)
                    if (fait) Text("✓ vérifié", fontSize = 12.sp, color = Color(0xFF16A34A))
                }
                if (on) Box(Modifier.align(Alignment.BottomEnd)) { Bulle(26.dp) }
            }
        }
    }
}

@Composable
fun Reglages(fin: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    fun ouvrir(u: String) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) {} }
    val picModele = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            S.models.add(u.toString()); S.save()
        }
    }
    val picDossier = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            S.dossiers.add(u.toString()); S.save()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(fin) { Text("← Retour") }
        Button({ ouvrir(SERVICES) }, Modifier.fillMaxWidth()) { Text("Mes services") }
        Spacer(Modifier.height(20.dp))

        Text("Mon nom", fontWeight = FontWeight.Medium)
        OutlinedTextField(S.prenom, { S.prenom = it; S.save() }, label = { Text("Prénom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(S.nom, { S.nom = it; S.save() }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))

        Text("Préférences de l'IA", fontWeight = FontWeight.Medium)
        OutlinedTextField(S.prefs, { S.prefs = it; S.save() }, minLines = 3, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ex : réponds court, tutoie-moi…") })
        Spacer(Modifier.height(20.dp))

        Text("Clé API Gemini", fontWeight = FontWeight.Medium)
        OutlinedTextField(S.key, { S.key = it; S.save() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation())
        Text("Stockée seulement sur ce téléphone.", fontSize = 12.sp, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        Text("Voix", fontWeight = FontWeight.Medium)
        Text("Vitesse", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Slider(S.vitesse, { S.vitesse = it }, valueRange = 0.5f..2f, onValueChangeFinished = { S.save() })
        Text("Volume", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Slider(S.volume, { S.volume = it }, valueRange = 0f..1f, onValueChangeFinished = { S.save() })
        OutlinedButton({ try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (e: Exception) {} }, Modifier.fillMaxWidth()) {
            Text("Télécharger d'autres voix")
        }
        Spacer(Modifier.height(20.dp))

        Text("Modèles ajoutés", fontWeight = FontWeight.Medium)
        S.models.forEach { Text("• " + (Uri.parse(it).lastPathSegment ?: it), fontSize = 13.sp) }
        OutlinedButton({ picModele.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Ajouter un modèle") }
        Text("Le moteur local sera activé dans une mise à jour.", fontSize = 12.sp, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        Text("Dossiers autorisés pour l'IA", fontWeight = FontWeight.Medium)
        S.dossiers.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("• " + (Uri.parse(d).lastPathSegment ?: d), Modifier.weight(1f), fontSize = 13.sp)
                Text("✕", Modifier.clickable { S.dossiers.remove(d); S.save() }.padding(8.dp))
            }
        }
        OutlinedButton({ picDossier.launch(null) }, Modifier.fillMaxWidth()) { Text("Autoriser un dossier") }
        Spacer(Modifier.height(28.dp))

        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("À propos", fontWeight = FontWeight.Medium)
        Text("AXUS, créé par AcerAI. Projet open source et gratuit.", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.clickable { ouvrir(SITE) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.logo), "Site AXUS", Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                Text("Site", fontSize = 12.sp)
            }
            Column(Modifier.clickable { ouvrir(FB_PAGE) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFF1877F2)), contentAlignment = Alignment.Center) {
                    Text("f", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Text("Page", fontSize = 12.sp)
            }
            Column(Modifier.clickable { ouvrir(FB_PERSO) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFF1877F2)), contentAlignment = Alignment.Center) {
                    Text("f", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Text("Compte", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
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
