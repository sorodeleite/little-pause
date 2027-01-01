package com.littlepause

import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    // token que sobe a cada link de metinha aplicado: a aba metas
    // observa e relê as metas, sem reprocessar o mesmo link
    private var goalLinkToken by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // desenha atrás das barras do sistema e deixa o Compose cuidar dos espaços
        enableEdgeToEdge()
        // link que abriu o app: só aplica na criação de verdade.
        // girar a tela recria a activity com savedInstanceState, e aí
        // o mesmo intent não pode bater a meta de novo
        if (savedInstanceState == null) handleGoalLink(intent)
        setContent {
            LittlePauseTheme {
                LittlePauseApp(goalLinkToken = goalLinkToken)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGoalLink(intent)
    }

    /**
     * littlepause://meta?acao=adicionar&titulo=... cria a metinha,
     * acao=bater marca como batida (e rende o pacotinho, pela mesma
     * regra do botão) e acao=abrir só mostra a aba metas.
     * &dificuldade=facil|media|dificil define o nível da metinha e,
     * com ele, a qualidade do pacotinho que ela rende.
     * o título vem url-encoded; getQueryParameter já decodifica
     * acentos e espaços.
     */
    private fun handleGoalLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "littlepause" || data.host != "meta") return
        val prefs = getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
        val title = data.getQueryParameter("titulo")?.take(120)
        val outcome = applyGoalLink(
            prefs,
            data.getQueryParameter("acao"),
            title,
            parseGoalDifficulty(data.getQueryParameter("dificuldade"))
        )
        goalLinkToken += 1
        val message = when (outcome) {
            GoalLinkOutcome.Added -> "metinha adicionada 𖹭"
            GoalLinkOutcome.AlreadyOpen -> "essa metinha já tá aqui 𖹭"
            GoalLinkOutcome.Completed -> "meta batida, pacotinho seu 𖹭"
            GoalLinkOutcome.AlreadyDone -> "essa já foi batida 𖹭 sem pacotinho repetido"
            GoalLinkOutcome.NotFound -> "não achei essa metinha por aqui 𖹭"
            GoalLinkOutcome.MissingTitle -> "o link veio sem o nome da metinha 𖹭"
            GoalLinkOutcome.Opened -> "suas metinhas 𖹭"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun LittlePauseTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Rose,
            onPrimary = Color.White,
            secondary = MintDeep,
            onSecondary = Color.White,
            background = Cream,
            onBackground = Ink,
            surface = Paper,
            onSurface = Ink,
            surfaceVariant = Sand,
            onSurfaceVariant = Muted,
            outline = Line
        ),
        typography = base.copy(
            titleLarge = base.titleLarge.copy(color = Ink, fontWeight = FontWeight.Normal),
            bodySmall = base.bodySmall.copy(color = Muted)
        ),
        content = content
    )
}

internal enum class PauseTab(val label: String, val mark: String) {
    Casinha("casinha", "𖹭"),
    Hoje("hoje", "𖹭"),
    Metas("metas", "★"),
    Pausas("pausas", "☁")
}

@Composable
private fun LittlePauseApp(goalLinkToken: Int = 0) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
    }
    var tab by remember {
        mutableStateOf(if (goalLinkToken > 0) PauseTab.Metas else PauseTab.Casinha)
    }

    // link de metinha com o app aberto: pula pra aba metas
    LaunchedEffect(goalLinkToken) {
        if (goalLinkToken > 0) tab = PauseTab.Metas
    }

    // se a pausa estava ligada e o serviço cochilou, volta a vigiar ao abrir o app
    LaunchedEffect(Unit) {
        loadPixelFont(context)
        loadAppleEmojiFont(context)
        if (KeepAlive.isBlockingEnabled(context)) KeepAlive.start(context)
    }

    Scaffold(
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = { PauseBottomBar(tab) { tab = it } }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            // a casinha fica viva atrás das outras abas, pra não recarregar
            // o site (nem perder o lugar no diário) a cada troca de aba
            CasinhaScreen(active = tab == PauseTab.Casinha)
            when (tab) {
                PauseTab.Casinha -> Unit

                PauseTab.Hoje -> HomeScreen(
                    prefs = prefs,
                    onOpenGoals = { tab = PauseTab.Metas },
                    onOpenPause = { tab = PauseTab.Pausas }
                )

                PauseTab.Metas -> GoalsScreen(prefs = prefs, refreshToken = goalLinkToken)

                PauseTab.Pausas -> PauseScreen(
                    prefs = prefs,
                    onOpenGoals = { tab = PauseTab.Metas }
                )
            }
        }
    }
}

@Composable
private fun PauseBottomBar(selected: PauseTab, onSelect: (PauseTab) -> Unit) {
    Column(Modifier.gingham(cell = 11.dp)) {
        LaceTrim()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PauseTab.entries.forEach { item ->
                val active = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (active) Rose else Color.Transparent, RoundedCornerShape(16.dp))
                        .clickable { onSelect(item) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(item.mark, color = if (active) Paper else RoseDeep, fontSize = 14.sp, fontFamily = PixelFont)
                    Text(
                        item.label,
                        color = if (active) Paper else Muted,
                        fontSize = 10.sp,
                        fontFamily = PixelFont,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
