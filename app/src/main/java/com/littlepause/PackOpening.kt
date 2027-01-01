package com.littlepause

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * a abertura do pacotinho, igual ao álbum de figurinhas do vídeo:
 * céu azul com bokeh e sparkles, pacotinho dourado inclinado, as
 * cartas de verso rosa saindo de trás dele, flip pra revelar a foto
 * e a carta voando pra fora até acabar. rara pra cima ganha clarão,
 * raios girando e faixinha de raridade.
 *
 * o sorteio já entrou na coleção antes daqui (ver GoalsScreen):
 * fechar o app no meio da animação não perde card nenhum.
 */

/** a foto de verdade do card, dos assets; se faltar, null e cai no desenho. */
@Composable
internal fun rememberPhotocardPhoto(entry: PhotocardCatalogEntry): ImageBitmap? {
    val context = LocalContext.current
    return remember(entry.id) {
        runCatching {
            val bytes = runCatching {
                context.assets.open(entry.imageAsset).use { it.readBytes() }
            }.getOrElse {
                // o gêmeo em texto, pra quando só o .b64 subiu pro repositório
                val text = context.assets.open(entry.imageAsset + ".b64")
                    .use { it.readBytes().decodeToString() }
                Base64.decode(text, Base64.DEFAULT)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}

private val SkyTop = Color(0xFF7EC8F7)
private val SkyBottom = Color(0xFFD8F2FF)
private val Gold = Color(0xFFF2C14E)
private val GoldDeep = Color(0xFFD99A26)
private val CardPink = Color(0xFFF7A8C4)
private val CardPinkDeep = Color(0xFFE56FA0)

@Composable
private fun SkyBackground(rareGlow: Boolean) {
    val transition = rememberInfiniteTransition(label = "céu")
    val pulse by transition.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "sparkles"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "raios"
    )
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(SkyTop, SkyBottom)))
        // bokeh: bolinhas de luz espalhadas
        val bokeh = listOf(
            0.12f to 0.10f, 0.85f to 0.08f, 0.65f to 0.18f, 0.25f to 0.30f,
            0.92f to 0.38f, 0.08f to 0.55f, 0.78f to 0.62f, 0.18f to 0.82f,
            0.88f to 0.88f, 0.45f to 0.92f, 0.55f to 0.06f, 0.35f to 0.68f
        )
        bokeh.forEachIndexed { i, (fx, fy) ->
            drawCircle(
                Color.White.copy(alpha = 0.16f + 0.10f * pulse),
                radius = (14 + (i % 4) * 10).dp.toPx(),
                center = Offset(size.width * fx, size.height * fy)
            )
        }
        // raios de luz do topo
        for (i in -2..2) {
            val path = Path().apply {
                moveTo(size.width / 2, -40f)
                lineTo(size.width / 2 + i * size.width * 0.34f, size.height * 0.75f)
                lineTo(size.width / 2 + i * size.width * 0.34f + size.width * 0.13f, size.height * 0.75f)
                close()
            }
            drawPath(path, Color.White.copy(alpha = 0.10f))
        }
        // sunburst girando atrás da carta rara
        if (rareGlow) {
            val center = Offset(size.width / 2, size.height * 0.46f)
            val radius = size.maxDimension * 0.75f
            for (i in 0 until 24) {
                val a1 = (spin + i * 15f) * PI / 180f
                val a2 = (spin + i * 15f + 7.5f) * PI / 180f
                val path = Path().apply {
                    moveTo(center.x, center.y)
                    lineTo(center.x + radius * cos(a1).toFloat(), center.y + radius * sin(a1).toFloat())
                    lineTo(center.x + radius * cos(a2).toFloat(), center.y + radius * sin(a2).toFloat())
                    close()
                }
                drawPath(path, Color(0xFFFFE9A8).copy(alpha = 0.35f))
            }
            drawCircle(Color(0xFFFFF3C4).copy(alpha = 0.55f), radius = size.width * 0.42f, center = center)
        }
        // sparkles de 4 pontas piscando
        val sparks = listOf(
            0.16f to 0.16f, 0.82f to 0.22f, 0.30f to 0.44f, 0.72f to 0.50f,
            0.12f to 0.70f, 0.88f to 0.76f, 0.50f to 0.12f, 0.62f to 0.84f
        )
        sparks.forEachIndexed { i, (fx, fy) ->
            val r = (7 + (i % 3) * 4).dp.toPx() * (0.7f + 0.5f * pulse)
            val cx = size.width * fx
            val cy = size.height * fy
            val path = Path().apply {
                moveTo(cx, cy - r)
                quadraticBezierTo(cx, cy, cx + r, cy)
                quadraticBezierTo(cx, cy, cx, cy + r)
                quadraticBezierTo(cx, cy, cx - r, cy)
                quadraticBezierTo(cx, cy, cx, cy - r)
                close()
            }
            drawPath(path, Color.White.copy(alpha = 0.55f + 0.45f * pulse))
        }
    }
}

/** borda branca ondulada de figurinha, desenhada atrás da foto. */
@Composable
private fun WavyFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.aspectRatio(0.72f)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 7.dp.toPx()
            val step = r * 1.55f
            var x = r
            while (x < size.width) {
                drawCircle(Color.White, r, Offset(x, r))
                drawCircle(Color.White, r, Offset(x, size.height - r))
                x += step
            }
            var y = r
            while (y < size.height) {
                drawCircle(Color.White, r, Offset(r, y))
                drawCircle(Color.White, r, Offset(size.width - r, y))
                y += step
            }
            drawRect(Color.White, Offset(r, r), androidx.compose.ui.geometry.Size(size.width - 2 * r, size.height - 2 * r))
        }
        Box(Modifier.fillMaxSize().padding(11.dp)) { content() }
    }
}

@Composable
private fun CardBackFace(modifier: Modifier = Modifier) {
    WavyFrame(modifier.shadow(10.dp, RoundedCornerShape(14.dp))) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(CardPink, CardPinkDeep))),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("♡", color = Color.White, fontSize = 44.sp)
                Text("little pause", color = Color.White, fontSize = 13.sp, fontFamily = PixelFont)
                Text("illit ✧", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CardFrontFace(card: Photocard, number: Int, modifier: Modifier = Modifier) {
    val photo = rememberPhotocardPhoto(card.entry)
    WavyFrame(modifier.shadow(12.dp, RoundedCornerShape(14.dp))) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Paper)) {
            if (photo != null) {
                Image(
                    bitmap = photo,
                    contentDescription = card.entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PhotocardFace(entry = card.entry)
            }
            // selinho com o número da carta no pacotinho
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp)
                    .background(RoseDeep, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Ink.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    "${card.entry.title} · ${card.entry.origin.label}",
                    color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** o pacotinho dourado inclinado, com serrilha e faixa rosa "5×". */
@Composable
private fun GoldenPack(modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(0.72f).rotate(-12f).shadow(14.dp, RoundedCornerShape(10.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            // corpo dourado com brilho diagonal
            drawRect(Brush.linearGradient(listOf(Gold, Color(0xFFFFE29A), GoldDeep, Gold)))
            // serrilha das bordas de cima e de baixo
            val tooth = 9.dp.toPx()
            var x = 0f
            while (x < size.width) {
                val top = Path().apply {
                    moveTo(x, 0f); lineTo(x + tooth / 2, tooth); lineTo(x + tooth, 0f); close()
                }
                val bottom = Path().apply {
                    moveTo(x, size.height); lineTo(x + tooth / 2, size.height - tooth)
                    lineTo(x + tooth, size.height); close()
                }
                drawPath(top, GoldDeep.copy(alpha = 0.55f))
                drawPath(bottom, GoldDeep.copy(alpha = 0.55f))
                x += tooth
            }
        }
        Column(
            Modifier.fillMaxSize().padding(vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text("illit", color = Color(0xFF8A5A00), fontSize = 15.sp, fontFamily = PixelFont)
            Box(
                Modifier.fillMaxWidth().background(RoseDeep).padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("5× photocards", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Text("♡ little pause ♡", color = Color(0xFF8A5A00), fontSize = 11.sp)
        }
    }
}

@Composable
internal fun PackOpening(cards: List<Photocard>, onClose: () -> Unit) {
    // 0 pacotinho fechado · 1 cartas saindo · 2 pilha virando · 3 acabou
    var phase by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var flying by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }

    val current = cards.getOrNull(index)
    val isRare = current != null && current.rarity.ordinal >= PhotocardRarity.Raro.ordinal

    val emerge by animateFloatAsState(
        targetValue = if (phase >= 1) 1f else 0f,
        animationSpec = tween(550), label = "cartas saindo"
    )
    val flip by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = tween(420), label = "flip"
    )
    val fly by animateFloatAsState(
        targetValue = if (flying) 1f else 0f,
        animationSpec = tween(450), label = "voando"
    )
    val flashAlpha = remember { Animatable(0f) }

    LaunchedEffect(phase) {
        if (phase == 1) {
            delay(650)
            phase = 2
        }
    }
    LaunchedEffect(revealed, index) {
        if (revealed && isRare) {
            flash = true
            flashAlpha.snapTo(0.9f)
            flashAlpha.animateTo(0f, tween(650))
            flash = false
        }
    }
    LaunchedEffect(flying) {
        if (flying) {
            delay(470)
            index += 1
            revealed = false
            flying = false
            if (index >= cards.size) phase = 3
        }
    }

    Box(
        Modifier.fillMaxSize().clickable {
            when {
                phase == 0 -> phase = 1
                phase == 2 && !flying && !revealed -> revealed = true
                phase == 2 && !flying && revealed -> flying = true
            }
        }
    ) {
        SkyBackground(rareGlow = revealed && isRare && phase == 2)

        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("seu pacotinho ♡", color = Ink, fontSize = 26.sp, fontFamily = PixelFont)
            Text(
                when (phase) {
                    0 -> "toca no pacotinho pra abrir"
                    1 -> "olha elas saindo..."
                    2 -> if (!revealed) "toca na carta pra virar (${index + 1} de ${cards.size})"
                    else "toca de novo pra próxima"
                    else -> "prontinho! já estão guardados no seu binder"
                },
                color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center
            )

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (phase) {
                    0, 1 -> {
                        // as cartas de verso rosa espiando atrás do pacote
                        if (phase == 1) {
                            repeat(3) { i ->
                                CardBackFace(
                                    Modifier.width(190.dp)
                                        .offset {
                                            IntOffset(
                                                ((i - 1) * 26).dp.roundToPx(),
                                                (-emerge * (120 + i * 26)).dp.roundToPx()
                                            )
                                        }
                                        .rotate((i - 1) * 7f)
                                )
                            }
                        }
                        GoldenPack(
                            Modifier.width(215.dp)
                                .offset { IntOffset(0, (emerge * 460).dp.roundToPx()) }
                                .graphicsLayer { alpha = 1f - emerge * 0.4f }
                        )
                    }

                    2 -> {
                        if (current != null) {
                            // próximas cartas espiando atrás da pilha
                            for (behind in 2 downTo 1) {
                                if (index + behind < cards.size) {
                                    CardBackFace(
                                        Modifier.width(225.dp)
                                            .offset { IntOffset((behind * 14).dp.roundToPx(), (behind * 10).dp.roundToPx()) }
                                            .rotate(behind * 4f)
                                            .graphicsLayer { alpha = 0.9f }
                                    )
                                }
                            }
                            Box(
                                Modifier.width(235.dp)
                                    .offset {
                                        IntOffset(
                                            (fly * 340).dp.roundToPx(),
                                            (-fly * 190).dp.roundToPx()
                                        )
                                    }
                                    .graphicsLayer {
                                        rotationY = flip
                                        rotationZ = -4f + fly * 38f
                                        val scale = (0.92f + 0.08f * emerge) * (1f - fly * 0.6f)
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = 1f - fly * 0.85f
                                        cameraDistance = 14f * density
                                    }
                            ) {
                                if (flip < 90f) {
                                    CardBackFace(Modifier.fillMaxWidth())
                                } else {
                                    Box(Modifier.graphicsLayer { rotationY = 180f }) {
                                        CardFrontFace(current, number = index + 1, modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                            // faixinha de raridade com pop
                            if (revealed && isRare) {
                                val pop by animateFloatAsState(
                                    targetValue = 1f, animationSpec = tween(320), label = "faixinha"
                                )
                                Box(
                                    Modifier.align(Alignment.TopCenter)
                                        .graphicsLayer {
                                            scaleX = 0.6f + 0.4f * pop
                                            scaleY = 0.6f + 0.4f * pop
                                        }
                                        .background(
                                            Brush.horizontalGradient(listOf(GoldDeep, Gold, GoldDeep)),
                                            RoundedCornerShape(50)
                                        )
                                        .padding(horizontal = 20.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        "✧ ${current.rarity.label} ✧",
                                        color = Color.White, fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold, fontFamily = PixelFont
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val best = cards.maxByOrNull { it.rarity.ordinal }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("୨୧", color = RoseDeep, fontSize = 44.sp)
                            if (best != null) {
                                Text(
                                    "o mais raro do pacotinho:\n${best.entry.title} · ${best.rarity.label} ♡",
                                    color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center
                                )
                            }
                            CushionButton(text = "guardar no binder ♡", onClick = onClose)
                        }
                    }
                }
            }
        }

        if (flash || flashAlpha.value > 0f) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color(0xFFFFF6D8).copy(alpha = flashAlpha.value))
            )
        }
    }
}
