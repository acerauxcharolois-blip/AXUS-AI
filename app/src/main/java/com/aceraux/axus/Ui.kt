package com.aceraux.axus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import kotlin.math.*
import kotlinx.coroutines.launch

const val SITE = "https://aceraux.wuaze.com"
const val SERVICES = "https://aceraux.wuaze.com/service"
const val FB_PAGE = "https://www.facebook.com/profile.php?id=61582869116697"
const val FB_PERSO = "https://www.facebook.com/Aceraux"

val COL = listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF14B8A6), Color(0xFFF5BE0B), Color(0xFFEC4899))

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        S.init(this)
        V.init(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) { App() }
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
fun Rond(t: String, alpha: Float = 1f, click: () -> Unit) {
    Box(
        Modifier.size(40.dp).alpha(alpha).clip(CircleShape).background(Color.Black)
            .border(1.dp, Color(0xFF555555), CircleShape).clickable(onClick = click),
        contentAlignment = Alignment.Center
    ) { Text(t, color = Color.White, fontSize = 18.sp) }
}

@Composable
fun Barre(texte: String, onTexte: (String) -> Unit, micAlpha: Float, onDicter: () -> Unit, droite: String, onDroite: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(10.dp)
            .border(1.dp, cs.outline, RoundedCornerShape(26.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 24.dp)) {
            if (texte.isEmpty()) Text("Écris à AXUS", color = cs.onSurfaceVariant, fontSize = 15.sp)
            BasicTextField(
                texte, onTexte, Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = cs.onBackground, fontSize = 15.sp),
                cursorBrush = SolidColor(cs.onBackground), maxLines = 5
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            Rond("🎤", micAlpha, onDicter)
            Spacer(Modifier.width(8.dp))
            Rond(droite, 1f, onDroite)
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
fun App() {
    val cs = MaterialTheme.colorScheme
    var ecran by remember { mutableStateOf("chat") }
    BackHandler(ecran != "chat") { ecran = "chat" }
    Surface(Modifier.fillMaxSize(), color = cs.background) {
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
        Text("Bienvenue sur AXUS", fontSize = 24.sp, fontWeight = FontWeight.Medium)
        Text("Assistant créé par AcerAI. Open source et gratuit.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(p, { p = it }, label = { Text("Prénom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(n, { n = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Button({ if (p.isNotBlank()) { S.prenom = p.trim(); S.nom = n.trim(); S.save() } }, Modifier.fillMaxWidth()) { Text("Commencer") }
    }
}

@Composable
fun Accueil(reglages: () -> Unit, vocal: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val sc = rememberCoroutineScope()
    var texte by remember { mutableStateOf("") }
    val mic = rememberMic()
    LaunchedEffect(S.salut) { if (S.salut == null) S.salut = Ai.accueil() }
    val ms = S.cur?.msgs
    val vide = ms == null || ms.isEmpty()

    fun envoyer() {
        val t = texte.trim()
        if (t.isNotEmpty()) { texte = ""; Ctrl.envoyer(ctx, t) }
    }

    ModalNavigationDrawer(drawerState = drawer, drawerContent = { Historique { sc.launch { drawer.close() } } }) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ sc.launch { drawer.open() } }) { Text("☰", fontSize = 22.sp) }
                Spacer(Modifier.weight(1f))
                Text("AXUS", fontWeight = FontWeight.Medium, fontSize = 18.sp)
                Spacer(Modifier.weight(1f))
                TextButton(reglages) { Text("⚙", fontSize = 22.sp) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (vide) {
                    val s = S.salut ?: Ai.base()
                    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Text(s.first, fontSize = 30.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, lineHeight = 36.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(s.second, fontSize = 14.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                } else Messages(ms!!)
            }
            Barre(
                texte, { texte = it }, 1f,
                { mic { V.listen(ctx, { texte = it }, { texte = it }, {}) } },
                if (Ctrl.charge) "■" else if (texte.isNotBlank()) "↑" else "≋",
                { if (Ctrl.charge) Ctrl.stop() else if (texte.isNotBlank()) envoyer() else vocal() }
            )
        }
    }
}

@Composable
fun Messages(ms: List<Msg>) {
    val cs = MaterialTheme.colorScheme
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
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), state = ls, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(ms.size) { i ->
            val m = ms[i]
            Row(Modifier.fillMaxWidth(), if (m.user) Arrangement.End else Arrangement.Start) {
                if (m.user) Text(m.text, Modifier.widthIn(max = 290.dp).background(cs.surfaceVariant, RoundedCornerShape(14.dp)).padding(10.dp, 8.dp), fontSize = 15.sp)
                else Text(m.text, Modifier.widthIn(max = 330.dp), fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        if (show) item { Bulle(80.dp, fade.value) }
    }
}

@Composable
fun Historique(close: () -> Unit) {
    ModalDrawerSheet {
        Text("Discussions", Modifier.padding(16.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
        TextButton({ S.cur = null; S.salut = null; close() }, Modifier.padding(horizontal = 8.dp)) { Text("+ Nouvelle discussion") }
        LazyColumn {
            items(S.chats.toList()) { c ->
                Row(Modifier.fillMaxWidth().clickable { S.cur = c; close() }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("✕", Modifier.clickable { if (S.cur === c) S.cur = null; S.chats.remove(c); S.save() }.padding(8.dp))
                }
            }
        }
    }
}
