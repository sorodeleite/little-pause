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
    // widget tocado: aba pedida + token pra abrir a dietinha
    private var widgetTab by mutableStateOf<String?>(null)
    private var openDietToken by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // desenha atrás das barras do sistema e deixa o Compose cuidar dos espaços
        enableEdgeToEdge()
        // link que abriu o app: só aplica na criação de verdade.
        // girar a tela recria a activity com savedInstanceState, e aí
        // o mesmo intent não pode bater a meta de novo
        if (savedInstanceState == null) {
            handleGoalLink(intent)
            handleWidgetIntent(intent)
        }
        setContent {
            LittlePauseTheme {
                LittlePauseApp(
                    goalLinkToken = goalLinkToken,
                    widgetTab = widgetTab,
                    openDietToken = openDietToken
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGoalLink(intent)
        handleWidgetIntent(intent)
    }

    /** toque num widget da tela inicial: abre na aba certa. */
    private fun handleWidgetIntent(intent: Intent?) {
        val tab = intent?.getStringExtra(EXTRA_OPEN_TAB) ?: return
        widgetTab = tab
        if (intent.getBooleanExtra(EXTRA_OPEN_DIET, false)) openDietToken += 1
        updateLittleWidgets(this)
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
            primary = RoseDeep,
            onPrimary = Color.White,
            secondary = MintDeep,
            onSecondary = Color.White,
            background = Paper,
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
    Metas("metas", "★"),
    Binder("binder", "✿"),
    Pausas("pausas", "☁")
}

@Composable
private fun LittlePauseApp(
    goalLinkToken: Int = 0,
    widgetTab: String? = null,
    openDietToken: Int = 0
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
    }
    var tab by remember {
        mutableStateOf(
            if (goalLinkToken > 0 || widgetTab == "metas") PauseTab.Metas
            else PauseTab.Casinha
        )
    }
    var settingsOpen by remember { mutableStateOf(false) }

    // link de metinha com o app aberto: pula pra aba metas
    LaunchedEffect(goalLinkToken) {
        if (goalLinkToken > 0) tab = PauseTab.Metas
    }

    // widget tocado: pula pra aba que ele pediu
    LaunchedEffect(widgetTab, openDietToken) {
        when (widgetTab) {
            "metas" -> tab = PauseTab.Metas
            "binder" -> tab = PauseTab.Binder
            "pausas" -> tab = PauseTab.Pausas
            "casinha" -> tab = PauseTab.Casinha
        }
        if (widgetTab != null) settingsOpen = false
    }

    // se a pausa estava ligada e o serviço cochilou, volta a vigiar ao abrir o app
    LaunchedEffect(Unit) {
        // metinha automática da pausa: período encerrado sem furar
        // bate a meta e rende pacotinho, mesmo com o celular tendo
        // ficado desligado na hora do fim (PauseGoal.kt)
        runCatching { checkPauseGoals(prefs) }
        loadPixelFont(context)
        loadAppleEmojiFont(context)
        if (KeepAlive.isBlockingEnabled(context)) KeepAlive.start(context)
    }

    Scaffold(
        containerColor = Paper,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            // a engrenagem das configurações, sempre no topo
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "little pause", color = Ink, fontSize = 13.sp,
                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                )
                Text(
                    "⚙",
                    color = if (settingsOpen) RoseDeep else Ink,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .background(
                            if (settingsOpen) Blush else Sand,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { settingsOpen = !settingsOpen }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        },
        bottomBar = {
            PauseBottomBar(tab) {
                tab = it
                settingsOpen = false
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            // a casinha fica viva atrás das outras abas, pra não recarregar
            // o site (nem perder o lugar no diário) a cada troca de aba
            CasinhaScreen(active = tab == PauseTab.Casinha && !settingsOpen)
            if (settingsOpen) {
                SettingsScreen(prefs = prefs, onBack = { settingsOpen = false })
            } else when (tab) {
                PauseTab.Casinha -> Unit

                PauseTab.Metas -> GoalsScreen(
                    prefs = prefs,
                    refreshToken = goalLinkToken,
                    openDietToken = openDietToken
                )

                PauseTab.Binder -> BinderScreen(prefs = prefs)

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
    val folderColors = listOf(Blush, Color(0xFFF6EEDD), Color(0xFFE8EFF5), Color(0xFFEAF2EC))
    Column(Modifier.background(Color.White)) {
        LaceTrim()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PauseTab.entries.forEachIndexed { index, item ->
                val active = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(item) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PastelFolderIcon(
                        mark = item.mark,
                        container = if (active) folderColors[index] else Sand,
                        active = active
                    )
                    Text(
                        item.label,
                        color = if (active) Ink else Muted,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
