package com.littlepause

import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * a abertura do pacotinho, igual ao álbum de figurinhas do vídeo:
 * céu azul com bokeh e sparkles, pacotinho dourado inclinado, as
 * cartas com o verso oficial da era saindo de trás dele, flip pra revelar a foto
 * e a carta voando pra fora até acabar. rara pra cima ganha clarão,
 * raios girando e faixinha de raridade.
 *
 * técnica do flip adaptada do Flippable (wajahatkarim3/Flippable,
 * Apache-2.0) e das partículas do Konfetti (DanielMartinus/Konfetti,
 * ISC), reescritas aqui sem dependência nova.
 *
 * o sorteio já entrou na coleção antes daqui (ver GoalsScreen):
 * fechar o app no meio da animação não perde card nenhum.
 */

/** imagem dos assets (ou do gêmeo .b64); se faltar, null e cai no desenho. */
@Composable
internal fun rememberAssetImage(asset: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(asset) {
        runCatching {
            val bytes = runCatching {
                context.assets.open(asset).use { it.readBytes() }
            }.getOrElse {
                // o gêmeo em texto, pra quando só o .b64 subiu pro repositório
                val text = context.assets.open(asset + ".b64")
                    .use { it.readBytes().decodeToString() }
                Base64.decode(text, Base64.DEFAULT)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}

/** a foto de verdade do card. */
@Composable
internal fun rememberPhotocardPhoto(entry: PhotocardCatalogEntry): ImageBitmap? =
    rememberAssetImage(entry.imageAsset)

/** o verso oficial da era do card. */
@Composable
internal fun rememberPhotocardBack(entry: PhotocardCatalogEntry): ImageBitmap? =
    rememberAssetImage(entry.backAsset)

private val SkyTop = Color(0xFFEDF5F9)
private val SkyBottom = Color(0xFFFFFFFF)
private val Gold = Color(0xFFEAD9A8)
private val GoldDeep = Color(0xFFCBB27A)
private val CardPink = Color(0xFFF3D3DE)
private val CardPinkDeep = Color(0xFFDFA9BC)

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
    Box(modifier.aspectRatio(0.69f)) {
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
private fun CardBackFace(
    entry: PhotocardCatalogEntry? = null,
    modifier: Modifier = Modifier,
    // suspense da wishlist: o verso escurece até virar a
    // carta preta tremendo, antes do BOOM revelar a frente
    darkness: Float = 0f
) {
    val back = entry?.let { rememberPhotocardBack(it) }
    Box(modifier) {
    WavyFrame(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(14.dp))) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(CardPink, CardPinkDeep))),
            contentAlignment = Alignment.Center
        ) {
            if (back != null && entry != null) {
                // o fundo oficial do photocard da era
                Image(
                    bitmap = back,
                    contentDescription = "verso do photocard ${entry.albumEra}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("𖹭", color = Color.White, fontSize = 44.sp)
                    Text("little pause", color = Color.White, fontSize = 13.sp)
                    Text("${entry?.member?.group ?: "illit"} ✧", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                }
            }
        }
    }
    if (darkness > 0.01f) {
        // a carta preta do suspense: escurece a carta inteira
        // (moldura junto) e deixa só um brilhinho no meio,
        // sem entregar quem é antes do BOOM
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0710).copy(alpha = 0.94f * darkness)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "✧",
                color = Color(0xFFFFE9A8).copy(alpha = darkness),
                fontSize = 40.sp
            )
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
            // card da wishlist que finalmente saiu: selinho no
            // cantinho da frente (só aparece depois do flip, então
            // não entrega a surpresa antes de revelar)
            if (card.inWishlist) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp)
                        .rotate(-4f)
                        .shadow(4.dp, RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(listOf(RoseDeep, CardPinkDeep)),
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "na sua wishlist! 𖹭",
                        color = Color.White, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                }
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

/**
 * arrastar gira em 3D, toque rapidinho continua sendo toque:
 * quem usa decide o que fazer com o giro e com o toque.
 */
private fun Modifier.dragToSpin3d(
    enabled: Boolean,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onTap: () -> Unit
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitPointerEventScope {
        while (true) {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            down.consume()
            var lastX = down.position.x
            var lastY = down.position.y
            var travelled = 0f
            var dragging = false
            var up = false
            while (!up) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.pressed) {
                    val dx = change.position.x - lastX
                    val dy = change.position.y - lastY
                    lastX = change.position.x
                    lastY = change.position.y
                    travelled += kotlin.math.abs(dx) + kotlin.math.abs(dy)
                    if (travelled > viewConfiguration.touchSlop) dragging = true
                    if (dragging) onDrag(dx, dy)
                    change.consume()
                } else {
                    up = true
                    change.consume()
                }
            }
            if (dragging) onDragEnd() else onTap()
        }
    }
}

/*
 * volume de verdade, no espírito da casinha: lá o quartinho é
 * WebGL2 com malha, luz e sombra, e arrastar gira a câmera em
 * volta do objeto (o diário incluso). aqui não tem motor 3d,
 * então a gente projeta as faces laterais na mão.
 *
 * o truque pra lombada ficar retinha com a capa: as faces NÃO
 * são projetadas como uma caixinha solta (isso desencontra da
 * capa, porque a capa é um graphicsLayer: plano z=0 girado e
 * deslocado na tela, com a câmera do Android). em vez disso,
 * cada cantinho da caixinha é calculado do jeitinho que o
 * graphicsLayer projeta a borda da capa/contracapa, então a
 * aresta da lombada é, ponto a ponto, a mesma linha da borda
 * da capa — sem degrau, sem fresta, em qualquer ângulo.
 *
 * a câmera: cameraDistance do graphicsLayer vai pro RenderNode
 * negado e vira posição de câmera em polegadas, que o Skia
 * multiplica por 72 (pt por polegada). ou seja, a distância da
 * câmera em pixel é cameraDistance * 72. com cameraDistance =
 * 7.5 * density, cam = 7.5 * density * 72. (antes era * 60, um
 * chute: a perspectiva do canvas ficava mais forte que a da
 * capa e a lombada descolava dela.)
 */
internal const val VolumeCameraFactor = 7.5f

/** gira um ponto do objeto: primeiro o Z do plano, depois Y, depois X. */
private fun volumeRotate(
    x: Float, y: Float, z: Float,
    spinDeg: Float, tiltDeg: Float, rotationZDeg: Float
): Triple<Float, Float, Float> {
    val a = Math.toRadians(rotationZDeg.toDouble())
    val cosA = cos(a).toFloat()
    val sinA = sin(a).toFloat()
    // rotationZ positivo é horário na tela (y pra baixo)
    val x0 = x * cosA - y * sinA
    val y0 = x * sinA + y * cosA
    val th = Math.toRadians(spinDeg.toDouble())
    val ph = Math.toRadians(tiltDeg.toDouble())
    val cosT = cos(th).toFloat()
    val sinT = sin(th).toFloat()
    val cosP = cos(ph).toFloat()
    val sinP = sin(ph).toFloat()
    val x1 = x0 * cosT + z * sinT
    val z1 = -x0 * sinT + z * cosT
    val y2 = y0 * cosP - z1 * sinP
    val z2 = y0 * sinP + z1 * cosP
    return Triple(x1, y2, z2)
}

/**
 * onde o centro da face da frente (ou da de trás) cai na tela,
 * em pixel, pra usar como translationX/Y do graphicsLayer dela.
 * é a projeção do centro da face na caixinha: sem o Y e sem a
 * escala da perspectiva, a capa flutuava uns dp pra cima da
 * lombada quando girava de ladinho.
 */
internal fun volumeFaceOffsetPx(
    spinDeg: Float,
    tiltDeg: Float,
    thicknessDp: Float,
    density: Float,
    back: Boolean,
    scale: Float = 1f
): Offset {
    val ht = thicknessDp * density * scale / 2f
    val cam = VolumeCameraFactor * density * 72f
    val (rx, ry, rz) = volumeRotate(
        0f, 0f, if (back) -ht else ht, spinDeg, tiltDeg, 0f
    )
    val s = cam / (cam - rz)
    return Offset(rx * s, ry * s)
}

@Composable
internal fun Volume3dFaces(
    spinDeg: Float,
    tiltDeg: Float,
    thicknessDp: Float,
    leftColor: Color,
    rightColor: Color,
    topColor: Color,
    bottomColor: Color,
    modifier: Modifier = Modifier,
    leftStriped: Boolean = false,
    rightStriped: Boolean = false,
    topStriped: Boolean = false,
    alpha: Float = 1f,
    overlayShading: Boolean = false,
    cornerRadiusDp: Float = 0f,
    rotationZDeg: Float = 0f,
    scale: Float = 1f
) {
    Canvas(modifier) {
        if (alpha <= 0.01f || size.width <= 0f || size.height <= 0f) return@Canvas
        val w = size.width
        val h = size.height
        val t = thicknessDp.dp.toPx() * scale
        val cam = VolumeCameraFactor * density * 72f
        val th = Math.toRadians(spinDeg.toDouble())
        val ph = Math.toRadians(tiltDeg.toDouble())
        val cosT = cos(th).toFloat()
        val sinT = sin(th).toFloat()
        val sinP = sin(ph).toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val hw = w * scale / 2f
        val hh = h * scale / 2f
        val ht = t / 2f
        val r = (cornerRadiusDp.dp.toPx() * scale)
            .coerceIn(0f, minOf(hw, hh))

        // centro da face da frente e da de trás, projetados
        fun centerOffset(back: Boolean): Offset {
            val (rx, ry, rz) = volumeRotate(
                0f, 0f, if (back) -ht else ht, spinDeg, tiltDeg, 0f
            )
            val s = cam / (cam - rz)
            return Offset(rx * s, ry * s)
        }
        val frontOff = centerOffset(false)
        val backOff = centerOffset(true)

        // um ponto do plano da capa (z=0 no layer), projetado
        // exatamente como o graphicsLayer dela projeta
        fun layerPoint(x: Float, y: Float, off: Offset): Offset {
            val (rx, ry, rz) = volumeRotate(x, y, 0f, spinDeg, tiltDeg, rotationZDeg)
            val s = cam / (cam - rz)
            return Offset(cx + off.x + rx * s, cy + off.y + ry * s)
        }
        // cantinhos da capa (frente) e da contracapa (atrás).
        // na contracapa o conteúdo vai espelhado (scaleX = -1)
        // pra não aparecer virado de costas, então a lombada,
        // que no desenho dela fica na direita, mora na borda
        // esquerda do layer: b(-hw, ...) é o lado da lombada.
        fun f(x: Float, y: Float) = layerPoint(x, y, frontOff)
        fun b(x: Float, y: Float) = layerPoint(x, y, backOff)
        val ftl = f(-hw, -hh)
        val ftr = f(hw, -hh)
        val fbr = f(hw, hh)
        val fbl = f(-hw, hh)
        val btl = b(-hw, -hh)  // atrás, lado da lombada
        val btr = b(hw, -hh)   // atrás, lado das páginas
        val bbr = b(hw, hh)
        val bbl = b(-hw, hh)

        fun quad(points: List<Offset>, color: Color) {
            val path = Path()
            path.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) path.lineTo(points[i].x, points[i].y)
            path.close()
            drawPath(path, color)
        }

        // listrinhas de borda de página: linhas entre a frente e o fundo
        fun stripes(
            frontTop: Offset, frontBottom: Offset,
            backTop: Offset, backBottom: Offset,
            color: Color
        ) {
            val lines = 9
            for (i in 1 until lines) {
                val fr = i.toFloat() / lines
                val top = Offset(
                    frontTop.x + (backTop.x - frontTop.x) * fr,
                    frontTop.y + (backTop.y - frontTop.y) * fr
                )
                val bottom = Offset(
                    frontBottom.x + (backBottom.x - frontBottom.x) * fr,
                    frontBottom.y + (backBottom.y - frontBottom.y) * fr
                )
                drawLine(color, top, bottom, strokeWidth = 1.2f)
            }
        }

        if (overlayShading) {
            // luz na face que tá pra gente, recortada nos
            // cantinhos arredondados dela pra não manchar fora
            val showingBack = cosT < 0f
            val off = if (showingBack) backOff else frontOff
            fun p(x: Float, y: Float) = layerPoint(x, y, off)
            val tl = p(-hw, -hh)
            val tr = p(hw, -hh)
            val br = p(hw, hh)
            val bl = p(-hw, hh)
            val path = Path().apply {
                val a1 = p(-hw + r, -hh)
                moveTo(a1.x, a1.y)
                val a2 = p(hw - r, -hh)
                lineTo(a2.x, a2.y)
                val a3 = p(hw, -hh + r)
                quadraticBezierTo(tr.x, tr.y, a3.x, a3.y)
                val a4 = p(hw, hh - r)
                lineTo(a4.x, a4.y)
                val a5 = p(hw - r, hh)
                quadraticBezierTo(br.x, br.y, a5.x, a5.y)
                val a6 = p(-hw + r, hh)
                lineTo(a6.x, a6.y)
                val a7 = p(-hw, hh - r)
                quadraticBezierTo(bl.x, bl.y, a7.x, a7.y)
                val a8 = p(-hw, -hh + r)
                lineTo(a8.x, a8.y)
                quadraticBezierTo(tl.x, tl.y, a1.x, a1.y)
                close()
            }
            val dark = (kotlin.math.abs(sinT) * 0.20f * alpha).coerceIn(0f, 0.20f)
            if (dark > 0.01f) drawPath(path, Color.Black.copy(alpha = dark))
            val sheen = (kotlin.math.abs(sinT) * 0.16f * alpha).coerceIn(0f, 0.16f)
            if (sheen > 0.01f) {
                val shift = sinT * w * 0.45f
                drawPath(
                    path,
                    Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = sheen),
                            Color.Transparent
                        ),
                        start = Offset(cx - w * 0.35f + shift, cy - hh),
                        end = Offset(cx + w * 0.35f + shift, cy + hh)
                    )
                )
            }
            return@Canvas
        }

        // sombra no chão, acompanhando a silhueta do giro
        val corners = listOf(ftl, ftr, fbr, fbl, btl, btr, bbr, bbl)
        val minX = corners.minOf { it.x }
        val maxX = corners.maxOf { it.x }
        val maxY = corners.maxOf { it.y }
        val shadowW = (maxX - minX) * 0.94f
        val shadowH = 26.dp.toPx()
        val shadowCx = (minX + maxX) / 2f + sinT * t * 0.2f
        val shadowCy = maxY + 13.dp.toPx()
        for (i in 3 downTo 1) {
            val grow = i * 7.dp.toPx()
            drawOval(
                color = Color(0xFF5A3068).copy(alpha = 0.055f * alpha),
                topLeft = Offset(shadowCx - shadowW / 2f - grow, shadowCy - shadowH / 2f - grow * 0.4f),
                size = androidx.compose.ui.geometry.Size(shadowW + grow * 2f, shadowH + grow * 0.8f)
            )
        }

        // as faces, com os cantinhos recuados pelo raio da capa:
        // a aresta da frente de cada face é a própria borda da
        // capa, e a de trás é a borda da contracapa
        val spineFace = listOf(
            b(-hw, -hh + r), f(-hw, -hh + r), f(-hw, hh - r), b(-hw, hh - r)
        )
        val pagesFace = listOf(
            f(hw, -hh + r), b(hw, -hh + r), b(hw, hh - r), f(hw, hh - r)
        )
        val topFace = listOf(
            b(-hw + r, -hh), b(hw - r, -hh), f(hw - r, -hh), f(-hw + r, -hh)
        )
        val bottomFace = listOf(
            f(-hw + r, hh), f(hw - r, hh), b(hw - r, hh), b(-hw + r, hh)
        )
        // remendinhos dos cantos arredondados, entre a face
        // lateral e a de cima/baixo
        val cornerTL = listOf(f(-hw, -hh + r), f(-hw + r, -hh), b(-hw + r, -hh), b(-hw, -hh + r))
        val cornerTR = listOf(f(hw - r, -hh), f(hw, -hh + r), b(hw, -hh + r), b(hw - r, -hh))
        val cornerBR = listOf(f(hw, hh - r), f(hw - r, hh), b(hw - r, hh), b(hw, hh - r))
        val cornerBL = listOf(f(-hw + r, hh), f(-hw, hh - r), b(-hw, hh - r), b(-hw + r, hh))

        // topo (visto de cima, inclinação negativa) ou baixo
        if (sinP < -0.01f) {
            quad(topFace, topColor.copy(alpha = alpha))
            quad(
                topFace,
                Color.Black.copy(alpha = (0.10f + 0.12f * sinP) * alpha)
            )
            if (topStriped) {
                stripes(topFace[3], topFace[2], topFace[0], topFace[1],
                    Color(0xFFD8BFA8).copy(alpha = 0.55f * alpha))
            }
            if (r > 0f) {
                quad(cornerTL, leftColor.copy(alpha = alpha))
                quad(cornerTR, rightColor.copy(alpha = alpha))
            }
        } else if (sinP > 0.01f) {
            quad(bottomFace, bottomColor.copy(alpha = alpha))
            quad(bottomFace, Color.Black.copy(alpha = 0.22f * alpha))
            if (r > 0f) {
                quad(cornerBL, leftColor.copy(alpha = alpha))
                quad(cornerBR, rightColor.copy(alpha = alpha))
            }
        }

        // ladinho esquerdo (a lombada, no binder): aparece quando
        // o giro traz ele pra frente
        if (sinT > 0.01f) {
            quad(spineFace, leftColor.copy(alpha = alpha))
            quad(
                spineFace,
                Color.Black.copy(alpha = (1f - sinT) * 0.28f * alpha)
            )
            // brilhinho na quina da frente, coladinho na capa
            drawLine(
                Color.White.copy(alpha = 0.45f * alpha),
                spineFace[1], spineFace[2],
                strokeWidth = 2f
            )
            if (leftStriped) {
                stripes(spineFace[1], spineFace[2], spineFace[0], spineFace[3],
                    Color(0xFFD8BFA8).copy(alpha = 0.6f * alpha))
            } else {
                // faixinhas da lombada, perto das quinas
                stripes(spineFace[1], spineFace[2], spineFace[0], spineFace[3],
                    Color.White.copy(alpha = 0.20f * alpha))
            }
            if (r > 0f) {
                quad(cornerTL, leftColor.copy(alpha = alpha))
                quad(cornerBL, leftColor.copy(alpha = alpha))
            }
        }
        // ladinho direito (a borda das páginas, no binder)
        if (sinT < -0.01f) {
            quad(pagesFace, rightColor.copy(alpha = alpha))
            quad(
                pagesFace,
                Color.Black.copy(alpha = (1f + sinT) * 0.28f * alpha)
            )
            drawLine(
                Color.White.copy(alpha = 0.45f * alpha),
                pagesFace[0], pagesFace[3],
                strokeWidth = 2f
            )
            if (rightStriped) {
                stripes(pagesFace[0], pagesFace[3], pagesFace[1], pagesFace[2],
                    Color(0xFFD8BFA8).copy(alpha = 0.6f * alpha))
            }
            if (r > 0f) {
                quad(cornerTR, rightColor.copy(alpha = alpha))
                quad(cornerBR, rightColor.copy(alpha = alpha))
            }
        }
    }
}

/**
 * o pacotinho fechado, com serrilha e faixa rosa "5×".
 *
 * a frente é a arte que ela mandou (photocards/pack-cover.jpg,
 * com gêmeo .b64): entra inteira em resolução, preenchendo o
 * pacotinho com corte (ContentScale.Crop), sem achatar nem
 * rebaixar — o que sobra nas bordas é cortado, como ela pediu.
 * a arte é clarinha, então os textinhos vão de rosa fundo com
 * halo branquinho pra continuar legíveis, e a serrilha vira
 * rosinha translúcida. o verso continua dourado.
 */
@Composable
private fun GoldenPack(modifier: Modifier = Modifier, back: Boolean = false) {
    val cover = rememberAssetImage(
        if (back) "" else "photocards/pack-cover.jpg"
    )
    val onCover = cover != null
    val labelColor = if (onCover) Color(0xFF9E5F76) else Color(0xFF8A7350)
    val labelStyle = TextStyle(
        shadow = if (onCover) {
            Shadow(
                color = Color.White.copy(alpha = 0.9f),
                offset = Offset(0f, 1f),
                blurRadius = 7f
            )
        } else {
            null
        }
    )
    Box(
        modifier.aspectRatio(0.72f)
            .shadow(14.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
    ) {
        if (cover != null) {
            Image(
                bitmap = cover,
                contentDescription = "arte do pacotinho",
                contentScale = ContentScale.Crop,
                // corte um tiquinho mais pra cima, pra guardar
                // o coração e o olhinho do topo da arte
                alignment = BiasAlignment(0f, -0.2f),
                modifier = Modifier.fillMaxSize()
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            if (!onCover) {
                // corpo dourado com brilho diagonal
                drawRect(
                    Brush.linearGradient(
                        listOf(Gold, Color(0xFFFFE29A), GoldDeep, Gold)
                    )
                )
            }
            // serrilha das bordas de cima e de baixo
            val toothColor = if (onCover) {
                RoseDeep.copy(alpha = 0.32f)
            } else {
                GoldDeep.copy(alpha = 0.55f)
            }
            val tooth = 9.dp.toPx()
            var x = 0f
            while (x < size.width) {
                val top = Path().apply {
                    moveTo(x, 0f)
                    lineTo(x + tooth / 2, tooth)
                    lineTo(x + tooth, 0f)
                    close()
                }
                val bottom = Path().apply {
                    moveTo(x, size.height)
                    lineTo(x + tooth / 2, size.height - tooth)
                    lineTo(x + tooth, size.height)
                    close()
                }
                drawPath(top, toothColor)
                drawPath(bottom, toothColor)
                x += tooth
            }
        }
        Column(
            Modifier.fillMaxSize().padding(vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                if (back) "𖹭" else "illit",
                color = labelColor,
                fontSize = if (back) 30.sp else 16.sp,
                                style = labelStyle
            )
            Box(
                Modifier.fillMaxWidth()
                    .background(RoseDeep.copy(alpha = 0.94f))
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (back) "little pause" else "5× photocards",
                    color = Color.White, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (back) "boa sorte, mestra 𖹭" else "𖹭 little pause 𖹭",
                color = labelColor, fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold, style = labelStyle
            )
        }
    }
}

/** explosãozinha de confete fofo: coração, estrela e bolinha com gravidade. */
@Composable
private fun ParticleBurst(progress: Float, rare: Boolean, modifier: Modifier = Modifier) {
    val seeds = remember(rare) {
        val rnd = Random(if (rare) 42 else 7)
        List(if (rare) 90 else 36) {
            Triple(rnd.nextFloat() * 360f, 0.35f + rnd.nextFloat() * 0.65f, rnd.nextInt(4))
        }
    }
    if (progress <= 0f || progress >= 1f) return
    val palette = listOf(CardPink, CardPinkDeep, Gold, Color.White, Color(0xFFB79CED))
    Canvas(modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height * 0.46f
        // sai rapidinho e desacelera (ease-out cúbico), a
        // gravidade puxa no fim e o brilho some suave
        val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        seeds.forEachIndexed { i, (angle, speed, kind) ->
            val rad = angle * PI / 180f
            val dist = speed * size.width * 0.55f * eased
            val x = cx + cos(rad).toFloat() * dist
            val y = cy + sin(rad).toFloat() * dist + progress * progress * size.height * 0.22f
            val alpha = ((1f - progress) * (1f - progress) * 1.6f)
                .coerceIn(0f, 1f)
            val color = palette[i % palette.size].copy(alpha = alpha)
            val r = (if (rare) 7f else 5f) + (i % 3) * 2f
            when (kind) {
                0 -> drawCircle(color, r, Offset(x, y))
                1 -> { // estrelinha de 4 pontas
                    val path = Path().apply {
                        moveTo(x, y - r * 1.6f)
                        quadraticBezierTo(x, y, x + r * 1.6f, y)
                        quadraticBezierTo(x, y, x, y + r * 1.6f)
                        quadraticBezierTo(x, y, x - r * 1.6f, y)
                        quadraticBezierTo(x, y, x, y - r * 1.6f)
                        close()
                    }
                    drawPath(path, color)
                }
                2 -> { // coraçãozinho
                    val path = Path().apply {
                        moveTo(x, y + r)
                        cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.7f, y - r * 1.5f, x, y - r * 0.5f)
                        cubicTo(x + r * 0.7f, y - r * 1.5f, x + r * 1.6f, y - r * 0.2f, x, y + r)
                        close()
                    }
                    drawPath(path, color)
                }
                else -> drawRect(color, Offset(x - r / 2, y - r / 2),
                    androidx.compose.ui.geometry.Size(r, r * 1.6f))
            }
        }
    }
}

/**
 * ease-out com passadinha do ponto (overshoot): a carta chega
 * um tiquinho além e assenta, que nem papel de verdade.
 * técnica dos princípios clássicos de animação (antecipação,
 * squash, follow-through e cascata com atraso entre irmãos —
 * Johnston & Thomas, The Illusion of Life), adaptada aqui.
 */
private fun easeOutBack(t: Float, overshoot: Float = 1.35f): Float {
    val u = t.coerceIn(0f, 1f) - 1f
    return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u
}

/**
 * os sons do suspense da wishlist, sintetizados na hora, sem
 * arquivo e sem permissão nova, igual ao timtim do chaveirinho:
 * um tambor rufando e crescendo enquanto a carta preta treme
 * (batidinhas de membrana + ruído filtrado, cada vez mais
 * juntinhas e mais fortes, parando no BOOM) e, no clarão, um
 * "paraaam!" curtinho de trompetinho (harmônicos de metal com
 * vibratozinho). volume baixinho, e cada AudioTrack se libera
 * sozinho quando acaba de tocar.
 */
private class WishSuspenseSound {
    private val tracks = mutableSetOf<AudioTrack>()
    private val drumPcm: ShortArray by lazy { synthesizeDrumroll() }
    private val fanfarePcm: ShortArray by lazy { synthesizeFanfare() }

    /** rufa durante a carta preta tremendo (~0,94s) e para no BOOM. */
    fun drumroll() = play(drumPcm, 0.5f)

    /** o "paraaam!" junto com o clarão, depois do tambor. */
    fun fanfare() = play(fanfarePcm, 0.45f)

    fun release() {
        tracks.toList().forEach { old ->
            runCatching { old.stop() }
            old.release()
        }
        tracks.clear()
    }

    private fun play(pcm: ShortArray, volume: Float) {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            tracks += track
            track.write(pcm, 0, pcm.size)
            track.setNotificationMarkerPosition(pcm.size)
            track.setPlaybackPositionUpdateListener(
                object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(finished: AudioTrack?) {
                        if (finished != null && tracks.remove(finished)) {
                            finished.release()
                        }
                    }

                    override fun onPeriodicNotification(track: AudioTrack?) = Unit
                },
                Handler(Looper.getMainLooper())
            )
            track.setVolume(volume)
            track.play()
        }
    }

    private fun synthesizeDrumroll(): ShortArray {
        // o suspense inteiro: tremidinha (~0,76s) + pausa no
        // escuro (0,18s); o rufar acaba bem no começo do flip.
        // é caixa de verdade (snare), não tambor grave: o que
        // faz o rufar de suspense é a esteira chiando — ruído
        // agudo em batidinhas densas e crescendo. a versão
        // anterior era membrana grave filtrada (170->95Hz),
        // que soava engraçada, tipo bongô/coco.
        val frames = (SAMPLE_RATE * 0.94).toInt()
        val mix = DoubleArray(frames)
        val random = Random(7)
        val noise = DoubleArray(frames) { random.nextDouble(-1.0, 1.0) }

        // rufar fechado: batidinhas a cada ~34ms apertando pra
        // ~19ms (umas 38 no total), força crescendo em curva,
        // alternando baqueta forte/fraca bem de leve
        var start = 0.0
        var hit = 0
        while (start < 0.88) {
            val progress = (start / 0.88).coerceIn(0.0, 1.0)
            val gain = (0.16 + 0.84 * progress * progress) *
                if (hit % 2 == 0) 1.0 else 0.88
            val first = (start * SAMPLE_RATE).toInt()
            val hitFrames = (SAMPLE_RATE * 0.055).toInt()
            // esteira: ruído passa-banda agudo (diferença de
            // dois passa-baixas), o chiado metálico da caixa
            var lowSlow = 0.0
            var lowFast = 0.0
            var phase = 0.0
            for (j in 0 until hitFrames) {
                val i = first + j
                if (i >= frames) break
                val local = j.toDouble() / SAMPLE_RATE
                lowFast += 0.55 * (noise[i] - lowFast)
                lowSlow += 0.06 * (noise[i] - lowSlow)
                val snare = (lowFast - lowSlow) * exp(-local * 55.0)
                // corpo da caixa: tom curto e discreto, só pra
                // dar peso sem virar tambor grave
                val freq = 185.0 + 45.0 * exp(-local * 90.0)
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val body = sin(phase) * exp(-local * 85.0)
                // ataque de 1ms, sem clique digital
                val attack = (local * 1000.0).coerceAtMost(1.0)
                mix[i] += gain * attack * (snare * 1.15 + body * 0.32)
            }
            start += 0.034 - 0.015 * progress
            hit++
        }
        // batida final de chamada, um tiquinho antes do BOOM,
        // com a esteira morrendo na pausa do escuro
        val accentFirst = (0.88 * SAMPLE_RATE).toInt()
        var lowSlow = 0.0
        var lowFast = 0.0
        var phase = 0.0
        for (j in 0 until (SAMPLE_RATE * 0.06).toInt()) {
            val i = accentFirst + j
            if (i >= frames) break
            val local = j.toDouble() / SAMPLE_RATE
            lowFast += 0.55 * (noise[i] - lowFast)
            lowSlow += 0.06 * (noise[i] - lowSlow)
            val snare = (lowFast - lowSlow) * exp(-local * 48.0)
            phase += 2.0 * PI * 190.0 / SAMPLE_RATE
            val body = sin(phase) * exp(-local * 75.0)
            val attack = (local * 1000.0).coerceAtMost(1.0)
            mix[i] += attack * (snare * 1.25 + body * 0.38)
        }
        // normaliza pelo pico pra não estourar nem ficar baixinho
        val peak = mix.maxOf { kotlin.math.abs(it) }.coerceAtLeast(0.001)
        return ShortArray(frames) { i ->
            (mix[i] / peak * 0.62 * Short.MAX_VALUE)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun synthesizeFanfare(): ShortArray {
        // "paraaam!": notinha de chamada e o acorde grandão
        // segurando, com caudinha curta pra não virar novela
        val frames = (SAMPLE_RATE * 0.85).toInt()
        val mix = DoubleArray(frames)
        // começo, duração, notas (Hz) e força de cada sopro
        val blows = listOf(
            Triple(0.0, 0.11, listOf(523.25)), // dó, a chamada
            Triple(0.11, 0.74, listOf(523.25, 659.25, 783.99, 1046.5))
        )
        for ((blowStart, duration, notes) in blows) {
            val first = (blowStart * SAMPLE_RATE).toInt()
            val blowFrames = (duration * SAMPLE_RATE).toInt()
            for (note in notes) {
                var phase = 0.0
                for (j in 0 until blowFrames) {
                    val i = first + j
                    if (i >= frames) break
                    val local = j.toDouble() / SAMPLE_RATE
                    // trompetinho: harmônicos caindo devagar, com
                    // vibrato entrando depois do ataque e um
                    // escorregãozinho de altura pra cima no começo
                    val vibrato = 1.0 + 0.004 * sin(2.0 * PI * 5.5 * local) *
                        (1.0 - exp(-local * 6.0))
                    val scoop = 1.0 - 0.02 * exp(-local * 40.0)
                    phase += 2.0 * PI * note * vibrato * scoop / SAMPLE_RATE
                    var tone = 0.0
                    for (harmonic in 1..6) {
                        tone += sin(phase * harmonic) / harmonic
                    }
                    // ataque de sopro e queda suave no fim do acorde
                    val attack = 1.0 - exp(-local * 160.0)
                    val release = exp(-maxOf(0.0, local - duration * 0.55) * 7.0)
                    mix[i] += attack * release * tone / notes.size
                }
            }
        }
        return ShortArray(frames) { i ->
            (mix[i] * 0.22 * Short.MAX_VALUE)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
    }
}

@Composable
internal fun PackOpening(
    cards: List<Photocard>,
    difficulty: GoalDifficulty = GoalDifficulty.Media,
    onClose: () -> Unit
) {
    // 0 pacotinho fechado · 1 tremendo/rasgando · 2 cartas saindo · 3 pilha virando · 4 acabou
    var phase by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    // pré-carrega frente e verso de todas: na hora de mostrar
    // nenhuma carta entra em branco nem troca de foto no meio
    cards.forEach { card ->
        rememberPhotocardPhoto(card.entry)
        rememberPhotocardBack(card.entry)
    }
    val current = cards.getOrNull(index)
    val isRare = current != null && current.rarity.ordinal >= PhotocardRarity.Raro.ordinal
    // card da wishlist ganha suspense próprio (carta preta
    // tremendo + BOOM), seja qual for a raridade dele
    val isWish = current?.inWishlist == true
    val isCelebration = isRare || isWish

    val shake = remember { Animatable(0f) }
    // antecipação: o pacotinho aperta (squash) antes de rasgar;
    // packDrop é ele caindo depois do rasgo, separado das cartas
    val squeeze = remember { Animatable(0f) }
    val packDrop = remember { Animatable(0f) }
    val emerge = remember { Animatable(0f) }
    // a pilha de cartas entrando em cena (e cada carta nova)
    val stackIn = remember { Animatable(0f) }
    val bannerPop = remember { Animatable(0f) }
    val flip = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    val flashAlpha = remember { Animatable(0f) }
    val shine = remember { Animatable(0f) }
    // suspense da wishlist: escurecer + tremer crescendo
    val wishDark = remember { Animatable(0f) }
    val wishShake = remember { Animatable(0f) }
    var wishSuspense by remember { mutableStateOf(false) }
    // tambor do suspense + fanfarra do BOOM, sintetizados
    val wishSound = remember { WishSuspenseSound() }
    DisposableEffect(wishSound) {
        onDispose { wishSound.release() }
    }
    // giro 3d na mão: pacotinho fechado e carta já revelada
    val packSpinState = remember { mutableFloatStateOf(0f) }
    var packSpin by packSpinState
    val cardSpinState = remember { mutableFloatStateOf(0f) }
    var cardSpin by cardSpinState
    // inclinação no outro eixo: de repouso, olhando um pouquinho
    // de cima, igual à câmera do quartinho da casinha
    val packTiltState = remember { mutableFloatStateOf(-4f) }
    val cardTiltState = remember { mutableFloatStateOf(-4f) }
    var spinJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    fun settleSpin(
        current: Float,
        tiltState: androidx.compose.runtime.MutableFloatState,
        apply: (Float) -> Unit
    ) {
        spinJob?.cancel()
        val target = (current / 360f).roundToInt() * 360f
        val tiltFrom = tiltState.floatValue
        spinJob = scope.launch {
            launch {
                animate(tiltFrom, -4f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 140f)) { value, _ ->
                    tiltState.floatValue = value
                }
            }
            animate(current, target, animationSpec = spring(dampingRatio = 0.62f, stiffness = 140f)) { value, _ ->
                apply(value)
            }
        }
    }
    var burstTick by remember { mutableIntStateOf(0) }
    var flashTick by remember { mutableIntStateOf(0) }

    // pacotinho respirando, esperando o toque
    val idle = rememberInfiniteTransition(label = "pacotinho")
    val bob by idle.animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(1650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flutuando"
    )
    val idleTilt by idle.animateFloat(
        initialValue = -1.6f, targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(2350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "balancinho"
    )

    /*
     * a coreografia da abertura, em tempos: antecipação curta
     * (aperta, segura um instante, treme crescendo), rasgo com
     * pausa de impacto, cartas saindo em cascata com overshoot
     * enquanto o pacotinho cai e some, pilha entrando de cima,
     * flip em dois tempos (acelera, assenta com molinha) com a
     * festa no instante em que a frente aparece, e saída da
     * carta acelerando pra fora. nada disso mexe no sorteio:
     * as cartas já estavam na coleção antes da animação.
     */
    suspend fun openPack() {
        busy = true
        spinJob?.cancel()
        if (packSpin % 360f != 0f) {
            val target = (packSpin / 360f).roundToInt() * 360f
            animate(
                packSpin, target,
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            ) { value, _ -> packSpin = value }
        }
        phase = 1
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        // antecipação: aperta (squash) e segura um instante,
        // que nem respirar fundo antes de rasgar
        squeeze.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
        delay(70)
        // tremidinha crescendo: amplitude sobe, ritmo aperta
        repeat(9) { i ->
            val amplitude = 0.25f + 0.75f * (i / 8f)
            shake.animateTo(
                if (i % 2 == 0) amplitude else -amplitude,
                tween(44 - i * 2)
            )
        }
        shake.animateTo(0f, tween(36))
        // pausa de impacto, bem curtinha, antes do rasgo
        delay(60)
        phase = 2
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        burstTick += 1
        // o pacotinho cai acelerando (gravidade) e some,
        // enquanto as cartas sobem em leque com molinha
        scope.launch {
            squeeze.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
        scope.launch {
            packDrop.animateTo(
                1f,
                tween(640, easing = CubicBezierEasing(0.55f, 0f, 0.85f, 0.36f))
            )
        }
        emerge.animateTo(
            1f,
            spring(dampingRatio = 0.68f, stiffness = 220f)
        )
        // follow-through: deixa o leque assentar e ser lido
        delay(240)
        phase = 3
        busy = false
        scope.launch {
            stackIn.snapTo(0f)
            stackIn.animateTo(
                1f,
                spring(dampingRatio = 0.68f, stiffness = 240f)
            )
        }
    }

    suspend fun revealCard() {
        busy = true
        shine.snapTo(0f)
        bannerPop.snapTo(0f)
        wishDark.snapTo(0f)
        wishShake.snapTo(0f)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isWish) {
            // suspense da wishlist: a carta escurece até ficar
            // preta e treme cada vez mais forte e mais rápido,
            // segura um instante no escuro... e aí o BOOM do
            // flip aqui embaixo, com clarão e brilhos
            wishSuspense = true
            // o tambor rufa crescendo junto com a tremidinha
            // e para bem no BOOM do flip aqui embaixo
            wishSound.drumroll()
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                wishDark.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            }
            repeat(15) { i ->
                val amplitude = 0.2f + 0.8f * (i / 14f)
                wishShake.animateTo(
                    if (i % 2 == 0) amplitude else -amplitude,
                    tween(62 - i * 2)
                )
                if (i == 5 || i == 10) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            wishShake.animateTo(0f, tween(40))
            // pausa no escuro, carta preta parada: o suspense
            delay(180)
            wishSuspense = false
            // o preto se desfaz no clarão do BOOM, durante o flip
            scope.launch {
                delay(170)
                wishDark.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
            }
        }
        // a festa entra quando a frente aparece (meio do giro),
        // não só depois que ele termina de assentar
        scope.launch {
            delay(if (isWish) 260 else 300)
            revealed = true
            burstTick += 1
            if (isCelebration) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                flashTick += 1
                // BOOM: o "paraaam!" de trompetinho entra junto
                // com o clarão, logo depois do tambor parar
                if (isWish) wishSound.fanfare()
            }
        }
        // flip em dois tempos: acelera até quase lá e assenta
        // com molinha, passadinha de leve dos 180°
        flip.animateTo(
            166f,
            tween(360, easing = CubicBezierEasing(0.55f, 0f, 0.85f, 0.4f))
        )
        flip.animateTo(
            180f,
            spring(dampingRatio = 0.55f, stiffness = 260f)
        )
        // brilho varrendo a foto logo depois de assentar;
        // na wishlist ele varre duas vezes, pra durar o BOOM
        scope.launch {
            delay(70)
            shine.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
            if (isWish) {
                shine.snapTo(0f)
                shine.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            }
        }
        if (isCelebration) {
            scope.launch {
                delay(90)
                bannerPop.animateTo(
                    1f,
                    spring(dampingRatio = 0.38f, stiffness = 320f)
                )
            }
        }
        busy = false
    }

    suspend fun nextCard() {
        busy = true
        // saída acelerando pra fora, em arco, sem frear no fim
        fly.animateTo(
            1f,
            tween(380, easing = CubicBezierEasing(0.5f, 0f, 0.8f, 0.4f))
        )
        stackIn.snapTo(0f)
        index += 1
        revealed = false
        cardSpin = 0f
        cardTiltState.floatValue = -4f
        flip.snapTo(0f)
        fly.snapTo(0f)
        shine.snapTo(0f)
        bannerPop.snapTo(0f)
        wishDark.snapTo(0f)
        wishShake.snapTo(0f)
        wishSuspense = false
        if (index >= cards.size) {
            phase = 4
            burstTick += 1
        } else {
            // a próxima já entra subindo, sem esperar a entrada
            // acabar pra ela poder tocar de novo
            scope.launch {
                stackIn.animateTo(
                    1f,
                    spring(dampingRatio = 0.7f, stiffness = 300f)
                )
            }
        }
        busy = false
    }

    // relógio das partículas/clarão: chave separada pra não cancelar a animação
    LaunchedEffect(burstTick) {
        if (burstTick > 0) {
            burst.snapTo(0f)
            burst.animateTo(
                1f,
                tween(if (isCelebration && phase == 3) 1400 else 1050, easing = LinearEasing)
            )
        }
    }
    LaunchedEffect(flashTick) {
        if (flashTick > 0) {
            flashAlpha.snapTo(0.75f)
            flashAlpha.animateTo(
                0f,
                tween(650, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
            )
        }
    }

    fun performTap() {
        if (busy) return
        // busy já aqui, no toque: dois toques rápidos não
        // disparam a mesma carta duas vezes
        when {
            phase == 0 -> { busy = true; scope.launch { openPack() } }
            phase == 3 && !revealed -> { busy = true; scope.launch { revealCard() } }
            phase == 3 && revealed -> { busy = true; scope.launch { nextCard() } }
        }
    }

    Box(Modifier.fillMaxSize().clickable(enabled = !busy) { performTap() }) {
        // o brilho de rara só entra com a frente aparecendo,
        // pra não entregar a raridade antes do flip
        SkyBackground(
            rareGlow = revealed && isCelebration && phase == 3 && flip.value > 90f
        )

        // no suspense da wishlist o fundo escurece junto,
        // pra carta preta tremendo ser o centro das atenções
        if (wishDark.value > 0.01f) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f * wishDark.value))
            )
        }

        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("seu ${difficulty.packLabel} 𖹭", color = Ink, fontSize = 26.sp)
            Text(
                when (phase) {
                    0 -> "arrasta pra girar 𖹭 toca pra abrir"
                    1 -> "tá rasgando..."
                    2 -> "olha elas saindo..."
                    3 -> if (wishSuspense) "pera... tem alguma coisa aí ✧"
                    else if (!revealed) "toca na carta pra virar (${index + 1} de ${cards.size})"
                    else "arrasta pra girar 𖹭 toca pra próxima"
                    else -> "prontinho! já estão guardados no seu binder"
                },
                color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center
            )

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (phase) {
                    0, 1, 2 -> {
                        // as 5 cartas com o verso oficial da era saindo em leque de trás do pacote
                        if (phase == 2) {
                            // cascata: cada carta sai um tiquinho
                            // depois da vizinha e passa do ponto
                            // antes de assentar no leque
                            repeat(cards.size.coerceAtMost(5)) { i ->
                                val local = ((emerge.value * 1.5f) - i * 0.12f)
                                    .coerceIn(0f, 1f)
                                val eased = easeOutBack(local)
                                CardBackFace(
                                    entry = cards[i].entry,
                                    modifier = Modifier.width(180.dp)
                                        .offset {
                                            IntOffset(
                                                ((i - 2) * 34 * eased).dp.roundToPx(),
                                                (-eased * (150 - kotlin.math.abs(i - 2) * 22)).dp.roundToPx()
                                            )
                                        }
                                        .graphicsLayer {
                                            rotationZ = (i - 2) * 9f * eased
                                            alpha = (local * 1.6f).coerceIn(0f, 1f)
                                            val sc = 0.78f + 0.22f * eased
                                            scaleX = sc; scaleY = sc
                                        }
                                )
                            }
                        }
                        // pacotinho 3d com volume: arrastar gira (e
                        // inclina), mostra o verso e as laterais
                        // douradas de ladinho; toque abre
                        val packShowingBack = cos(packSpin * PI / 180f) < 0.0
                        val packTilt = packTiltState.floatValue
                        // depois do rasgo ele cai e some de vez,
                        // sem ficar fantasma atrás das cartas
                        val packAlpha = 1f - packDrop.value
                        val packTiltZ = -12f +
                            (if (phase == 0) idleTilt else shake.value * 3.5f) -
                            squeeze.value * 3f +
                            packDrop.value * 24f
                        val packScale = 1f -
                            squeeze.value * 0.055f +
                            kotlin.math.abs(shake.value) * 0.035f -
                            packDrop.value * 0.12f +
                            if (phase == 0) bob / 5f * 0.008f else 0f
                        Box(
                            Modifier.width(215.dp)
                                .offset {
                                    IntOffset(
                                        (shake.value * 7).dp.roundToPx(),
                                        ((if (phase == 0) bob else 0f) +
                                            squeeze.value * 7f +
                                            packDrop.value * 520f).dp.roundToPx()
                                    )
                                }
                                .dragToSpin3d(
                                    enabled = phase == 0 && !busy,
                                    onDrag = { dx, dy ->
                                        spinJob?.cancel()
                                        packSpinState.floatValue += dx * 0.45f
                                        packTiltState.floatValue =
                                            (packTiltState.floatValue + dy * 0.12f)
                                                .coerceIn(-16f, 12f)
                                    },
                                    onDragEnd = {
                                        settleSpin(packSpinState.floatValue, packTiltState) {
                                            packSpinState.floatValue = it
                                        }
                                    },
                                    onTap = { performTap() }
                                )
                        ) {
                            Volume3dFaces(
                                spinDeg = packSpin,
                                tiltDeg = packTilt,
                                thicknessDp = 16f,
                                leftColor = GoldDeep,
                                rightColor = GoldDeep,
                                topColor = Gold,
                                bottomColor = GoldDeep,
                                alpha = packAlpha,
                                cornerRadiusDp = 10f,
                                rotationZDeg = packTiltZ,
                                scale = packScale,
                                modifier = Modifier.matchParentSize()
                            )
                            Box(
                                Modifier.graphicsLayer {
                                    rotationY = packSpin
                                    rotationX = packTilt
                                    rotationZ = packTiltZ
                                    // a face mora na frente da caixinha,
                                    // não no meio dela
                                    val faceOff = volumeFaceOffsetPx(
                                        packSpin, packTilt, 16f, density,
                                        packShowingBack, packScale
                                    )
                                    translationX = faceOff.x
                                    translationY = faceOff.y
                                    scaleX = packScale; scaleY = packScale
                                    alpha = packAlpha
                                    cameraDistance = VolumeCameraFactor * density
                                }
                            ) {
                                if (packShowingBack) {
                                    Box(Modifier.graphicsLayer { rotationY = 180f }) {
                                        GoldenPack(Modifier.fillMaxWidth(), back = true)
                                    }
                                } else {
                                    GoldenPack(Modifier.fillMaxWidth())
                                }
                            }
                            Volume3dFaces(
                                spinDeg = packSpin,
                                tiltDeg = packTilt,
                                thicknessDp = 16f,
                                leftColor = GoldDeep,
                                rightColor = GoldDeep,
                                topColor = Gold,
                                bottomColor = GoldDeep,
                                alpha = packAlpha,
                                overlayShading = true,
                                cornerRadiusDp = 10f,
                                rotationZDeg = packTiltZ,
                                scale = packScale,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }

                    3 -> {
                        if (current != null) {
                            // a pilha entra subindo do leque, com
                            // as de trás um tiquinho atrasadas
                            val stackEased = easeOutBack(stackIn.value, 1.1f)
                            for (behind in 2 downTo 1) {
                                if (index + behind < cards.size) {
                                    CardBackFace(
                                        entry = cards[index + behind].entry,
                                        modifier = Modifier.width(225.dp)
                                            .offset {
                                                IntOffset(
                                                    (behind * 14).dp.roundToPx(),
                                                    (behind * 10 +
                                                        (1f - stackEased) * -46f)
                                                        .dp.roundToPx()
                                                )
                                            }
                                            .rotate(behind * 4f)
                                            .graphicsLayer {
                                                alpha = 0.9f *
                                                    stackIn.value.coerceIn(0f, 1f)
                                            }
                                    )
                                }
                            }
                            // carta 3d com espessurinha: flip revela,
                            // arrastar depois gira (e inclina) e
                            // mostra o verso oficial e a bordinha
                            val cardAngle = flip.value + cardSpin
                            val cardShowingFront = cos(cardAngle * PI / 180f) < 0.0
                            val cardTilt = cardTiltState.floatValue
                            val cardAlpha = (1f - fly.value * 0.85f) *
                                stackIn.value.coerceIn(0f, 1f)
                            val cardTiltZ = -4f + fly.value * 42f +
                                (1f - stackEased) * -5f +
                                wishShake.value * 2.4f
                            // pop no meio do giro, igual carta de verdade
                            // pulando; no BOOM da wishlist o pulo é maior
                            val cardPop = 1f + (if (isWish) 0.19f else 0.10f) *
                                kotlin.math.abs(sin(cardAngle * PI / 180f).toFloat()) -
                                wishDark.value * 0.03f
                            val cardScale = cardPop *
                                (1f - fly.value * 0.62f) *
                                (0.88f + 0.12f * stackEased)
                            key(index) {
                            Box(
                                Modifier.width(235.dp)
                                    .offset {
                                        IntOffset(
                                            (fly.value * 350 +
                                                wishShake.value * 9f).dp.roundToPx(),
                                            (-fly.value * fly.value * 230 +
                                                fly.value * 40 +
                                                wishShake.value * 4f +
                                                (1f - stackEased) * -64f)
                                                .dp.roundToPx()
                                        )
                                    }
                                    .dragToSpin3d(
                                        enabled = revealed && !busy,
                                        onDrag = { dx, dy ->
                                            spinJob?.cancel()
                                            cardSpinState.floatValue += dx * 0.45f
                                            cardTiltState.floatValue =
                                                (cardTiltState.floatValue + dy * 0.12f)
                                                    .coerceIn(-16f, 12f)
                                        },
                                        onDragEnd = {
                                            settleSpin(cardSpinState.floatValue, cardTiltState) {
                                                cardSpinState.floatValue = it
                                            }
                                        },
                                        onTap = { performTap() }
                                    )
                            ) {
                                // photocard é plano mesmo: só uma
                                // bordinha mínima, sem fingir volume
                                Volume3dFaces(
                                    spinDeg = cardAngle,
                                    tiltDeg = cardTilt,
                                    thicknessDp = 2f,
                                    leftColor = Color(0xFFF3DDE4),
                                    rightColor = Color.White,
                                    topColor = Color.White,
                                    bottomColor = Color(0xFFF3DDE4),
                                    alpha = cardAlpha,
                                    cornerRadiusDp = 14f,
                                    rotationZDeg = cardTiltZ,
                                    scale = cardScale,
                                    modifier = Modifier.matchParentSize()
                                )
                                Box(
                                    Modifier.graphicsLayer {
                                        rotationY = cardAngle
                                        rotationX = cardTilt
                                        rotationZ = cardTiltZ
                                        val faceOff = volumeFaceOffsetPx(
                                            cardAngle, cardTilt, 2f, density,
                                            cardShowingFront, cardScale
                                        )
                                        translationX = faceOff.x
                                        translationY = faceOff.y
                                        scaleX = cardScale
                                        scaleY = cardScale
                                        alpha = cardAlpha
                                        cameraDistance = VolumeCameraFactor * density
                                    }
                                ) {
                                if (!cardShowingFront) {
                                    CardBackFace(
                                        entry = current.entry,
                                        modifier = Modifier.fillMaxWidth(),
                                        darkness = wishDark.value
                                    )
                                } else {
                                    Box(Modifier.graphicsLayer { rotationY = 180f }) {
                                        CardFrontFace(current, number = index + 1, modifier = Modifier.fillMaxWidth())
                                        // brilho varrendo a foto depois de revelar
                                        if (shine.value in 0.01f..0.99f) {
                                            Box(
                                                Modifier.matchParentSize().clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        Brush.linearGradient(
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                Color.White.copy(alpha = 0.45f),
                                                                Color.Transparent
                                                            ),
                                                            start = Offset(shine.value * 900f - 450f, 0f),
                                                            end = Offset(shine.value * 900f, 700f)
                                                        )
                                                    )
                                            )
                                        }
                                    }
                                }
                                }
                                Volume3dFaces(
                                    spinDeg = cardAngle,
                                    tiltDeg = cardTilt,
                                    thicknessDp = 2f,
                                    leftColor = Color(0xFFF3DDE4),
                                    rightColor = Color.White,
                                    topColor = Color.White,
                                    bottomColor = Color(0xFFF3DDE4),
                                    alpha = cardAlpha,
                                    overlayShading = true,
                                    cornerRadiusDp = 14f,
                                    rotationZDeg = cardTiltZ,
                                    scale = cardScale,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            }
                            if (revealed && isCelebration && cardShowingFront &&
                                bannerPop.value > 0.01f
                            ) {
                                val pop = bannerPop.value
                                Column(
                                    Modifier.align(Alignment.TopCenter)
                                        .graphicsLayer {
                                            scaleX = pop; scaleY = pop
                                            rotationZ = -3f + 3f * pop
                                            alpha = pop.coerceIn(0f, 1f)
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isWish) {
                                        // o BOOM da wishlist, além do
                                        // selinho no cantinho da carta
                                        Box(
                                            Modifier.background(
                                                Brush.horizontalGradient(
                                                    listOf(RoseDeep, CardPinkDeep, RoseDeep)
                                                ),
                                                RoundedCornerShape(50)
                                            ).padding(horizontal = 20.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                "✧ na sua wishlist! ✧",
                                                color = Color.White, fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold, maxLines = 1
                                            )
                                        }
                                    }
                                    if (isRare) {
                                        Box(
                                            Modifier.background(
                                                Brush.horizontalGradient(listOf(GoldDeep, Gold, GoldDeep)),
                                                RoundedCornerShape(50)
                                            ).padding(horizontal = 20.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                "✧ ${current.rarity.label} ✧",
                                                color = Color.White, fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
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
                            Text("✧", color = RoseDeep, fontSize = 44.sp)
                            if (best != null) {
                                Text(
                                    "o mais raro do pacotinho:\n${best.entry.title} · ${best.rarity.label} 𖹭",
                                    color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center
                                )
                            }
                            CushionButton(text = "guardar no binder 𖹭", onClick = onClose)
                        }
                    }
                }
            }
        }

        ParticleBurst(progress = burst.value, rare = isCelebration && phase == 3)

        if (flashAlpha.value > 0f) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color(0xFFFFF6D8).copy(alpha = flashAlpha.value))
            )
        }
    }
}
