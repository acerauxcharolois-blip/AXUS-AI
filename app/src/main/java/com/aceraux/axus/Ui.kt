package com.aceraux.axus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlin.math.*

const val SITE = "https://aceraux.wuaze.com"
const val SERVICES = "https://aceraux.wuaze.com/service"
const val FB_PAGE = "https://www.facebook.com/profile.php?id=61582869116697"

val COL = listOf(Color(0xFFA78BFA), Color(0xFF60A5FA), Color(0xFF2DD4BF), Color(0xFFFDE68A), Color(0xFFF472B6))
val Blanc = Color.White
val Gris = Color(0x99FFFFFF)
val Trait = Color(0x2EFFFFFF)
val Verre = Color(0x14FFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        S.ensure(this)
        V.init(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFA78BFA), background = Color.Black, surface = Color.Black,
                    onBackground = Color.White, onSurface = Color.White,
                    surfaceVariant = Color(0xFF16161D), outline = Color(0x40FFFFFF)
                )
            ) { App() }
        }
    }
}

@Composable
fun temps(): Float {
    val tr = rememberInfiniteTransition(label = "t")
    val t by tr.animateFloat(0f, 100000f, infiniteRepeatable(tween(100000000, easing = LinearEasing)), label = "t")
    return t
}

@Composable
fun Bulle(taille: Dp, fade: Float = 0f, amp: Float = 0.05f) {
    val u = temps()
    Canvas(Modifier.size(taille)) {
        val n = 110
        val c = size.minDimension / 2
        val m = c * 0.86f
        val r = size.minDimension * 0.018f
        val sx = sin(u * 1.1f) + 0.6f * sin(u * 1.73f)
        val sy = cos(u * 0.83f) + 0.5f * sin(u * 2.29f)
        for (i in 0 until n) {
            if (((i * 37) % n).toFloat() / n < fade) continue
            val a0 = i * 2.39996f
            val rr = m * sqrt((i + 0.5f) / n)
            val a = a0 + 0.25f * sin(u * 0.7f + rr / 14f)
            val dx = rr * cos(a)
            val dy = rr * sin(a)
            val w = sin((dx * sx + dy * sy) * 2.6f / m - u * 3f)
            val ci = ((a0 % 6.2832f) / 6.2832f * 5).toInt().coerceIn(0, 4)
            drawCircle(COL[ci].copy(alpha = 0.65f + 0.35f * w), r, Offset(c + dx * (1 + amp * w), c + dy * (1 + amp * w)))
        }
    }
}

@Composable
fun Ico(k: String, taille: Dp = 22.dp, couleur: Color = Color.White) {
    Canvas(Modifier.size(taille)) {
        val w = size.width
        val s = w * 0.09f
        val st = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun l(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(couleur, Offset(w * x1, w * y1), Offset(w * x2, w * y2), s, StrokeCap.Round)
        when (k) {
            "mic" -> {
                drawRoundRect(couleur, Offset(w * .35f, w * .08f), Size(w * .3f, w * .5f), CornerRadius(w * .15f), style = st)
                drawArc(couleur, 0f, 180f, false, Offset(w * .2f, w * .26f), Size(w * .6f, w * .5f), style = st)
                l(.5f, .76f, .5f, .92f)
                l(.36f, .92f, .64f, .92f)
            }
            "wave" -> {
                l(.2f, .4f, .2f, .6f); l(.35f, .25f, .35f, .75f); l(.5f, .12f, .5f, .88f)
                l(.65f, .3f, .65f, .7f); l(.8f, .42f, .8f, .58f)
            }
            "x" -> { l(.25f, .25f, .75f, .75f); l(.75f, .25f, .25f, .75f) }
            "up" -> { l(.5f, .82f, .5f, .2f); l(.5f, .2f, .25f, .45f); l(.5f, .2f, .75f, .45f) }
            "stop" -> drawRoundRect(couleur, Offset(w * .26f, w * .26f), Size(w * .48f, w * .48f), CornerRadius(w * .08f))
            "menu" -> { l(.2f, .3f, .8f, .3f); l(.2f, .5f, .65f, .5f); l(.2f, .7f, .8f, .7f) }
            "reglage" -> {
                l(.15f, .35f, .85f, .35f); l(.15f, .65f, .85f, .65f)
                drawCircle(couleur, w * .1f, Offset(w * .35f, w * .35f), style = st)
                drawCircle(couleur, w * .1f, Offset(w * .65f, w * .65f), style = st)
            }
            "kbd" -> {
                drawRoundRect(couleur, Offset(w * .1f, w * .25f), Size(w * .8f, w * .5f), CornerRadius(w * .1f), style = st)
                l(.3f, .6f, .7f, .6f); l(.3f, .42f, .32f, .42f); l(.5f, .42f, .52f, .42f); l(.68f, .42f, .7f, .42f)
            }
        }
    }
}

@Composable
fun rememberMic(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) after?.invoke()
        after = null
    }
    return { f ->
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) f()
        else { after = f; l.launch(Manifest.permission.RECORD_AUDIO) }
    }
}

@Composable
fun Barre(texte: String, onTexte: (String) -> Unit, hint: String, onDicter: () -> Unit, droite: String, onDroite: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Verre)
                .border(1.dp, Trait, RoundedCornerShape(30.dp))
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (texte.isEmpty()) Text(hint, color = Gris, fontSize = 15.sp)
                BasicTextField(
                    texte, onTexte, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Blanc, fontSize = 15.sp),
                    cursorBrush = SolidColor(Blanc), maxLines = 5
                )
            }
            Box(Modifier.size(40.dp).clickable(onClick = onDicter), contentAlignment = Alignment.Center) { Ico("mic", 22.dp) }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(Blanc).clickable(onClick = onDroite), contentAlignment = Alignment.Center) {
                Ico(droite, 22.dp, Color.Black)
            }
        }
        Text(
            "Tes données restent sur ton téléphone", color = Color(0x66FFFFFF), fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center
        )
    }
}

@Composable
fun App() {
    var ecran by remember { mutableStateOf("chat") }
    BackHandler(ecran != "chat") { ecran = "chat" }
    Box(
        Modifier.fillMaxSize().background(Color.Black).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x3D6366F1), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.36f), radius = size.width * 0.9f
                )
            )
        }
    ) {
        when {
            S.prenom.isBlank() -> Onboarding()
            ecran == "reglages" -> Reglages { ecran = "chat" }
            ecran == "vocal" -> Vocal { ecran = "chat" }
            else -> Accueil({ ecran = "reglages" }, { ecran = "vocal" })
        }
        Ctrl.sms?.let { SmsDialog(it.first, it.second) }
    }
}

@Composable
fun Onboarding() {
    var p by remember { mutableStateOf("") }
    var n by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)))
        Spacer(Modifier.height(16.dp))
        Text("Bienvenue sur AXUS", fontSize = 24.sp, fontWeight = FontWeight.Light)
        Text("Assistant créé par AcerAI.", color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(p, { p = it }, label = { Text("Prénom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(n, { n = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Button(
            { if (p.isNotBlank()) { S.prenom = p.trim(); S.nom = n.trim(); S.save() } },
            Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
        ) { Text("Commencer") }
    }
}

@Composable
fun Accueil(reglages: () -> Unit, vocal: () -> Unit) {
    val ctx = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val sc = rememberCoroutineScope()
    var texte by remember { mutableStateOf("") }
    var dicte by remember { mutableStateOf(false) }
    val mic = rememberMic()
    LaunchedEffect(S.salut) { if (S.salut == null) S.salut = Ai.accueil() }
    val ms = S.cur?.msgs
    val vide = ms == null || ms.isEmpty()

    fun envoyer() {
        val t = texte.trim()
        if (t.isNotEmpty()) { texte = ""; Ctrl.envoyer(ctx, t) }
    }

    fun dicter() {
        if (!Whisper.pret(ctx)) {
            Toast.makeText(ctx, "Ouvre d'abord le mode vocal pour télécharger Whisper", Toast.LENGTH_LONG).show()
            return
        }
        mic {
            sc.launch {
                dicte = true
                val pcm = Ear.ecouterPhrase()
                if (pcm != null) texte = Whisper.transcrire(ctx, pcm)
                dicte = false
            }
        }
    }

    ModalNavigationDrawer(drawerState = drawer, drawerContent = { Historique { sc.launch { drawer.close() } } }) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clickable { sc.launch { drawer.open() } }, contentAlignment = Alignment.CenterStart) { Ico("menu", 24.dp) }
                Spacer(Modifier.weight(1f))
                Text("AXUS", fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 4.sp)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(36.dp).clickable(onClick = reglages), contentAlignment = Alignment.CenterEnd) { Ico("reglage", 24.dp) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (vide) {
                    val s = S.salut ?: Ai.base()
                    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Bulle(170.dp)
                        Spacer(Modifier.height(22.dp))
                        Text(s.first, fontSize = 26.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, lineHeight = 32.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(s.second, fontSize = 13.sp, color = Gris, textAlign = TextAlign.Center)
                    }
                } else Messages(ms!!)
            }
            Barre(
                texte, { texte = it }, if (dicte) "Je t'écoute…" else "Demandez à AXUS",
                { dicter() },
                if (Ctrl.charge) "stop" else if (texte.isNotBlank()) "up" else "wave",
                { if (Ctrl.charge) Ctrl.stop() else if (texte.isNotBlank()) envoyer() else vocal() }
            )
        }
    }
}

@Composable
fun Messages(ms: List<Msg>) {
    val ls = rememberLazyListState()
    val fade = remember { Animatable(0f) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Ctrl.charge) {
        if (Ctrl.charge) { show = true; fade.snapTo(0f) }
        else if (show) { fade.animateTo(1f, tween(900)); show = false }
    }
    LaunchedEffect(ms.size, show) {
        val total = ms.size + (if (show) 1 else 0)
        if (total > 0) ls.animateScrollToItem(total - 1)
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = ls, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(ms.size) { i ->
            val m = ms[i]
            Row(Modifier.fillMaxWidth(), if (m.user) Arrangement.End else Arrangement.Start) {
                if (m.user) Text(
                    m.text,
                    Modifier.widthIn(max = 290.dp).background(Color(0x17FFFFFF), RoundedCornerShape(18.dp)).padding(14.dp, 9.dp),
                    fontSize = 15.sp
                ) else Text(m.text, Modifier.widthIn(max = 330.dp), fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xE6FFFFFF))
            }
        }
        if (show) item { Bulle(80.dp, fade.value) }
    }
}

@Composable
fun Historique(close: () -> Unit) {
    val ctx = LocalContext.current
    ModalDrawerSheet(drawerContainerColor = Color(0xFF0B0B12)) {
        Text("Discussions", Modifier.padding(16.dp), fontSize = 18.sp, fontWeight = FontWeight.Light)
        TextButton({ S.cur = null; S.salut = null; close() }, Modifier.padding(horizontal = 8.dp)) { Text("+ Nouvelle discussion") }
        TextButton({ Toast.makeText(ctx, Ai.exporter(ctx), Toast.LENGTH_LONG).show() }, Modifier.padding(horizontal = 8.dp)) { Text("Exporter l'historique") }
        LazyColumn {
            items(S.chats.toList()) { c ->
                Row(Modifier.fillMaxWidth().clickable { S.cur = c; close() }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.size(32.dp).clickable { if (S.cur === c) S.cur = null; S.chats.remove(c); S.save() }, contentAlignment = Alignment.Center) {
                        Ico("x", 16.dp, Gris)
                    }
                }
            }
        }
    }
}
