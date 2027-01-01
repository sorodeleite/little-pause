package com.littlepause

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/*
 * a paleta nova do little pause: casinha de boneca à noite.
 * creme e rosa clarinho mandam, rosa e lavanda acompanham,
 * menta/amarelo/azul são os acentos, e o índigo é o céu atrás da cena.
 * o texto é ameixa, nunca preto.
 */

val Paper = Color(0xFFFFFDF8)
val Cream = Color(0xFFFFE4F0)
val Blush = Color(0xFFFFE4F0)
val Lilac = Color(0xFFF0DCEE)
val Sand = Color(0xFFFFFDF8)
val Ink = Color(0xFF5A3068)
val Muted = Color(0xFF8C5494)
val Rose = Color(0xFFF27CB4)
val RoseDeep = Color(0xFFE0408A)
val Line = Color(0xFFE0B8D4)

val Indigo = Color(0xFF2B2A5E)
val IndigoSoft = Color(0xFF4A3F7A)
val Lavender = Color(0xFFD8C4E6)
val Mint = Color(0xFF9ADBCB)
val MintDeep = Color(0xFF3E8E7E)
val Butter = Color(0xFFF7D774)
val Sky = Color(0xFF8FC7E8)
val Cherry = Color(0xFFE94F5E)
val Caramel = Color(0xFFC98A5A)

/** a linhazinha tracejada de costura, por dentro da borda do cartão. */
fun Modifier.stitchedBorder(
    color: Color = Rose.copy(alpha = 0.55f),
    corner: Dp = 20.dp,
    inset: Dp = 5.dp
): Modifier = drawWithContent {
    drawContent()
    val insetPx = inset.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(insetPx, insetPx),
        size = Size(size.width - insetPx * 2, size.height - insetPx * 2),
        cornerRadius = CornerRadius((corner - inset).toPx()),
        style = Stroke(
            width = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
        )
    )
}

/** a segunda linhazinha rosa por dentro da borda, igual às janelinhas da casinha. */
fun Modifier.doubleBorder(corner: Dp = 14.dp, inset: Dp = 4.dp): Modifier = drawWithContent {
    drawContent()
    val insetPx = inset.toPx()
    drawRoundRect(
        color = Color(0xFFF0C8DE),
        topLeft = Offset(insetPx, insetPx),
        size = Size(size.width - insetPx * 2, size.height - insetPx * 2),
        cornerRadius = CornerRadius((corner - inset).toPx()),
        style = Stroke(width = 1.6.dp.toPx())
    )
}

/** o xadrez rosa e branco dos painéis, desenhado sem precisar de imagem. */
fun Modifier.gingham(cell: Dp = 14.dp): Modifier = drawWithContent {
    drawRect(Paper)
    val step = cell.toPx() * 2
    val stripe = cell.toPx()
    var x = 0f
    while (x < size.width) {
        drawRect(Rose.copy(alpha = 0.30f), Offset(x, 0f), Size(stripe, size.height))
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawRect(Rose.copy(alpha = 0.30f), Offset(0f, y), Size(size.width, stripe))
        y += step
    }
    drawContent()
}

private fun DrawScope.drawLittleHeart(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + radius * 0.85f)
        cubicTo(
            center.x - radius * 1.5f, center.y - radius * 0.1f,
            center.x - radius * 0.75f, center.y - radius * 1.15f,
            center.x, center.y - radius * 0.4f
        )
        cubicTo(
            center.x + radius * 0.75f, center.y - radius * 1.15f,
            center.x + radius * 1.5f, center.y - radius * 0.1f,
            center.x, center.y + radius * 0.85f
        )
        close()
    }
    drawPath(path, color)
}

/**
 * o fundo da casinha de verdade: papel quadriculado lilás clarinho,
 * degradê de #f6e4fb pra #d9c2f0 com a gradezinha branca por cima.
 */
fun Modifier.gridPaper(): Modifier = drawWithContent {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF6E4FB), Color(0xFFD9C2F0))))
    val step = 22.dp.toPx()
    var x = step
    while (x < size.width) {
        drawLine(Color.White.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), 1.2f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 1.2f)
        y += step
    }
    drawContent()
}

/** o céu índigo da casinha, com coraçõezinhos apagados de papel de parede. */
fun Modifier.indigoHearts(): Modifier = drawWithContent {
    drawRect(Brush.verticalGradient(listOf(Indigo, IndigoSoft)))
    val stepX = 46.dp.toPx()
    val stepY = 42.dp.toPx()
    var row = 0
    var y = stepY / 2
    while (y < size.height) {
        var x = if (row % 2 == 0) stepX / 2 else stepX
        while (x < size.width) {
            drawLittleHeart(Offset(x, y), 5.dp.toPx(), Rose.copy(alpha = 0.14f))
            x += stepX
        }
        y += stepY
        row += 1
    }
    drawContent()
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    container: Color = Paper,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier = modifier.padding(bottom = 5.dp)) {
      Box(Modifier.matchParentSize().offset(y = 5.dp)
          .background(Color(0xFFD8C4E6), shape))
      Box(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(container, shape)
            .border(2.dp, Color(0xFFE0B8D4), shape)
            .doubleBorder(corner = 14.dp)
      ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
      }
    }
}

/**
 * o botão almofadinha: arredondado, com uma sombrinha sólida embaixo,
 * igual botão de brinquedo. sem borrão, sem material design.
 */
@Composable
fun CushionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Rose,
    shadow: Color = RoseDeep,
    contentColor: Color = Paper,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier = modifier.padding(bottom = 5.dp)) {
        Box(
            Modifier.matchParentSize().offset(y = 4.dp)
                .background(if (enabled) shadow else Lavender, shape)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (enabled) container else Lilac, shape)
                .border(2.dp, if (enabled) Color(0xFFA0306C).copy(alpha = 0.55f) else Lavender, shape)
                .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = if (enabled) contentColor else Muted,
                fontSize = 13.sp,
                fontFamily = PixelFont,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    detail: String? = null,
    kicker: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (kicker != null) Text(kicker, color = RoseDeep, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            if (detail != null) Text(detail, color = Muted, fontSize = 11.sp)
        }
        action?.invoke()
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, active: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = CircleShape
    val base = if (active) Rose else Paper
    Row(
        modifier = modifier
            .background(base, shape)
            .border(1.dp, if (active) RoseDeep else Line, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text,
            color = if (active) Paper else Muted,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Confirmação com uma espera curtinha: a pausa não é uma prisão, mas também
 * não se desfaz sem pensar. O botão só acende depois da contagem.
 */
@Composable
fun GentleConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    waitSeconds: Int = 6,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var remaining by remember { mutableIntStateOf(waitSeconds) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1000)
            remaining -= 1
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, color = Ink, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, color = Muted, fontSize = 13.sp)
                if (remaining > 0) {
                    Text(
                        "respira mais $remaining segundinho${if (remaining == 1) "" else "s"}...",
                        color = RoseDeep, fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = remaining == 0) {
                Text(
                    if (remaining > 0) "espera $remaining s" else confirmLabel,
                    color = if (remaining > 0) Muted else RoseDeep
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("deixa quieto", color = Muted) }
        }
    )
}

/* ---- segunda passada: o quartinho da referência, desenhado em Compose ---- */

var PixelFont by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.font.FontFamily>(
    androidx.compose.ui.text.font.FontFamily.Monospace
)

/**
 * carrega a Galmuri (a fonte pixel da casinha) do arquivo em base64 nos
 * assets e troca a PixelFont por ela. o Android não lê woff2, então a
 * cópia em assets/casinha/fonts/Galmuri11.ttf.b64 é um ttf recortado
 * (latim + acentos + coraçãozinho) codificado em texto.
 */
fun loadPixelFont(context: android.content.Context) {
    runCatching {
        val encoded = context.assets.open("casinha/fonts/Galmuri11.ttf.b64")
            .bufferedReader().use { it.readText() }
        val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
        val file = java.io.File(context.cacheDir, "Galmuri11.ttf")
        if (!file.exists() || file.length() != bytes.size.toLong()) {
            file.writeBytes(bytes)
        }
        PixelFont = androidx.compose.ui.text.font.FontFamily(
            androidx.compose.ui.text.font.Font(file)
        )
    }
}

@Composable
fun PixelText(text: String, color: Color = Ink, size: Int = 26, modifier: Modifier = Modifier) {
    Box(modifier) {
        Text(text, color = Rose.copy(alpha = 0.55f), fontSize = size.sp, fontFamily = PixelFont,
            fontWeight = FontWeight.Bold, modifier = Modifier.offset(x = 2.dp, y = 2.dp))
        Text(text, color = color, fontSize = size.sp, fontFamily = PixelFont, fontWeight = FontWeight.Bold)
    }
}

/** rendinha de bolinhas da borda dos painéis gingham. */
@Composable
fun LaceTrim(modifier: Modifier = Modifier, color: Color = Paper) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val r = 5.dp.toPx(); var x = r
        while (x < size.width) { drawCircle(color, r, Offset(x, 0f)); x += r * 2 }
    }
}

private fun DrawScope.rr(color: Color, x: Float, y: Float, w: Float, h: Float, rad: Float = 0f) {
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(rad, rad))
}
private fun DrawScope.outline(x: Float, y: Float, w: Float, h: Float, rad: Float = 0f, c: Color = Ink) {
    drawRoundRect(c.copy(alpha = 0.55f), Offset(x, y), Size(w, h), CornerRadius(rad, rad),
        style = Stroke(width = 2.5f))
}

/**
 * o quartinho dollhouse: paredes lavanda listradas, janela em arco com lua,
 * cama rosa, tapete coração xadrez, luzinhas e o gatinho tricolor em pixel.
 * tudo desenhado aqui, nenhum asset de fora.
 */
@Composable
fun DollhouseRoom(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        fun X(f: Float) = w * f
        fun Y(f: Float) = h * f
        // céu índigo com coraçõezinhos
        drawRect(Brush.verticalGradient(listOf(Indigo, IndigoSoft)))
        var row = 0; var hy = Y(0.06f)
        while (hy < h) { var hx = if (row % 2 == 0) X(0.05f) else X(0.11f)
            while (hx < w) { drawLittleHeart(Offset(hx, hy), 4.dp.toPx(), Rose.copy(alpha = 0.30f)); hx += X(0.12f) }
            hy += Y(0.11f); row++ }
        // caixa do quarto
        val rx = X(0.06f); val ry = Y(0.10f); val rw = X(0.88f); val rh = Y(0.82f)
        rr(Paper, rx - 6f, ry - 6f, rw + 12f, rh + 12f, 26f) // contorno adesivo branco
        // parede do fundo listrada lavanda
        rr(Color(0xFFE9DEF8), rx, ry, rw, rh * 0.72f, 20f)
        var sx = rx + X(0.03f)
        while (sx < rx + rw) { drawRect(Lavender.copy(alpha = 0.45f), Offset(sx, ry), Size(X(0.022f), rh * 0.72f)); sx += X(0.055f) }
        // parede lateral esquerda mais escura (isométrico de mentirinha)
        val side = Path().apply { moveTo(rx, ry); lineTo(rx + X(0.14f), ry + Y(0.07f))
            lineTo(rx + X(0.14f), ry + rh * 0.72f); lineTo(rx, ry + rh * 0.72f); close() }
        drawPath(side, Color(0xFFD9C6F2))
        // piso de tábuas clarinhas
        rr(Color(0xFFF6E3CE), rx, ry + rh * 0.72f, rw, rh * 0.28f, 16f)
        var fy = ry + rh * 0.72f + Y(0.05f)
        while (fy < ry + rh) { drawLine(Caramel.copy(alpha = 0.35f), Offset(rx, fy), Offset(rx + rw, fy), 2f); fy += Y(0.055f) }
        drawLine(Ink.copy(alpha = 0.4f), Offset(rx, ry + rh * 0.72f), Offset(rx + rw, ry + rh * 0.72f), 2.5f)
        // janela em arco com céu noturno, lua e cortinas
        val wx = X(0.56f); val wy = Y(0.17f); val ww = X(0.30f); val wh = Y(0.40f)
        val arch = Path().apply { moveTo(wx, wy + wh); lineTo(wx, wy + ww / 2)
            arcTo(androidx.compose.ui.geometry.Rect(wx, wy, wx + ww, wy + ww), 180f, 180f, false)
            lineTo(wx + ww, wy + wh); close() }
        drawPath(arch, Paper)
        val archIn = Path().apply { val i = 7f; moveTo(wx + i, wy + wh - i); lineTo(wx + i, wy + ww / 2)
            arcTo(androidx.compose.ui.geometry.Rect(wx + i, wy + i, wx + ww - i, wy + ww - i), 180f, 180f, false)
            lineTo(wx + ww - i, wy + wh - i); close() }
        drawPath(archIn, Indigo)
        drawCircle(Butter, X(0.035f), Offset(wx + ww * 0.68f, wy + wh * 0.30f))
        drawCircle(Indigo, X(0.030f), Offset(wx + ww * 0.75f, wy + wh * 0.25f))
        listOf(0.25f to 0.35f, 0.45f to 0.55f, 0.30f to 0.70f, 0.75f to 0.65f).forEach { (a, b) ->
            drawCircle(Paper, 3.5f, Offset(wx + ww * a, wy + wh * b)) }
        drawLine(Paper, Offset(wx + ww / 2, wy + 6f), Offset(wx + ww / 2, wy + wh - 6f), 5f)
        drawLine(Paper, Offset(wx + 6f, wy + wh * 0.55f), Offset(wx + ww - 6f, wy + wh * 0.55f), 5f)
        // cortinas rosas
        rr(Rose.copy(alpha = 0.85f), wx - X(0.015f), wy + Y(0.02f), X(0.055f), wh * 0.92f, 14f)
        rr(Rose.copy(alpha = 0.85f), wx + ww - X(0.04f), wy + Y(0.02f), X(0.055f), wh * 0.92f, 14f)
        // luzinhas penduradas
        val bulbCols = listOf(Butter, Rose, Mint, Sky, Lavender)
        for (i in 0..10) { val t = i / 10f; val bx = rx + rw * (0.05f + 0.9f * t)
            val by = ry + Y(0.035f) + kotlin.math.sin(t * 3.14159f) * Y(0.045f)
            drawCircle(bulbCols[i % 5], 5f, Offset(bx, by + 7f)) }
        // estante branca com livrinhos e pelúcia
        val shx = X(0.13f); val shy = Y(0.24f)
        rr(Paper, shx, shy, X(0.20f), Y(0.34f), 8f); outline(shx, shy, X(0.20f), Y(0.34f), 8f)
        drawLine(Line, Offset(shx, shy + Y(0.17f)), Offset(shx + X(0.20f), shy + Y(0.17f)), 4f)
        listOf(Rose, Mint, Butter, Sky).forEachIndexed { i, c ->
            rr(c, shx + X(0.02f) + i * X(0.04f), shy + Y(0.05f), X(0.03f), Y(0.11f), 3f) }
        drawCircle(Blush, X(0.035f), Offset(shx + X(0.14f), shy + Y(0.26f))) // pelúcia
        drawCircle(Blush, X(0.016f), Offset(shx + X(0.115f), shy + Y(0.225f)))
        drawCircle(Blush, X(0.016f), Offset(shx + X(0.165f), shy + Y(0.225f)))
        drawCircle(Ink, 2.5f, Offset(shx + X(0.128f), shy + Y(0.26f)))
        drawCircle(Ink, 2.5f, Offset(shx + X(0.152f), shy + Y(0.26f)))
        // cama rosa com travesseiro e cobertor xadrez
        val bx = X(0.10f); val by = Y(0.60f); val bw = X(0.46f); val bh = Y(0.20f)
        rr(Color(0xFFF6B8CF), bx, by - Y(0.07f), X(0.07f), bh + Y(0.07f), 14f) // cabeceira
        outline(bx, by - Y(0.07f), X(0.07f), bh + Y(0.07f), 14f)
        rr(Paper, bx + X(0.03f), by, bw, bh * 0.55f, 14f); outline(bx + X(0.03f), by, bw, bh * 0.55f, 14f)
        rr(Paper, bx + X(0.06f), by - Y(0.035f), X(0.15f), Y(0.075f), 16f); outline(bx + X(0.06f), by - Y(0.035f), X(0.15f), Y(0.075f), 16f)
        rr(Rose, bx + X(0.20f), by + Y(0.01f), bw * 0.62f, bh * 0.62f, 14f)
        var gx = bx + X(0.20f)
        while (gx < bx + X(0.20f) + bw * 0.62f) { drawRect(Paper.copy(alpha = 0.35f), Offset(gx, by + Y(0.01f)), Size(X(0.025f), bh * 0.62f)); gx += X(0.05f) }
        rr(Color(0xFFF6B8CF), bx + X(0.03f), by + bh * 0.55f, bw, bh * 0.30f, 10f)
        // escrivaninha com abajur
        val dx = X(0.66f); val dy = Y(0.62f)
        rr(Paper, dx, dy, X(0.24f), Y(0.03f), 6f); outline(dx, dy, X(0.24f), Y(0.03f), 6f)
        rr(Paper, dx + X(0.02f), dy + Y(0.03f), X(0.03f), Y(0.14f), 4f)
        rr(Paper, dx + X(0.19f), dy + Y(0.03f), X(0.03f), Y(0.14f), 4f)
        val lamp = Path().apply { moveTo(dx + X(0.05f), dy); lineTo(dx + X(0.075f), dy - Y(0.07f))
            lineTo(dx + X(0.115f), dy - Y(0.07f)); lineTo(dx + X(0.14f), dy); close() }
        drawPath(lamp, Butter); drawCircle(Butter.copy(alpha = 0.35f), X(0.07f), Offset(dx + X(0.095f), dy - Y(0.03f)))
        rr(Mint, dx + X(0.16f), dy - Y(0.025f), X(0.06f), Y(0.025f), 3f) // caderninho
        // tapete coração xadrez rosa
        val rug = Path().apply { val cx = X(0.50f); val cy = Y(0.84f); val r = X(0.16f)
            moveTo(cx, cy + r * 0.95f)
            cubicTo(cx - r * 1.7f, cy - r * 0.1f, cx - r * 0.85f, cy - r * 1.25f, cx, cy - r * 0.45f)
            cubicTo(cx + r * 0.85f, cy - r * 1.25f, cx + r * 1.7f, cy - r * 0.1f, cx, cy + r * 0.95f); close() }
        drawPath(rug, Color(0xFFFBD3E2))
        drawPath(rug, Rose.copy(alpha = 0.55f), style = Stroke(width = 3f))
        drawLittleHeart(Offset(X(0.50f), Y(0.83f)), X(0.055f), Rose.copy(alpha = 0.35f))
        // gatinho tricolor em pixel, sentado no tapete
        val cat = listOf(
            ".W....W.", ".WW..WW.", ".WWWWWW.", "WWoWWkWW", "WWWWWWWW",
            ".WWWWWW.", "..WWWW..", ".WW..WW.")
        val px = X(0.016f); val catX = X(0.60f); val catY = Y(0.76f)
        cat.forEachIndexed { rI, line -> line.forEachIndexed { cI, ch ->
            val col = when (ch) { 'W' -> Paper; 'o' -> Caramel; 'k' -> Ink; else -> null }
            if (col != null) drawRect(col, Offset(catX + cI * px, catY + rI * px), Size(px, px)) } }
        drawCircle(Ink, 2.5f, Offset(catX + px * 2.5f, catY + px * 3.5f))
        drawCircle(Ink, 2.5f, Offset(catX + px * 5.5f, catY + px * 3.5f))
        drawLittleHeart(Offset(catX + px * 4f, catY + px * 4.6f), 4f, Rose)
        // adesivinhos: morango, estrela, laço
        drawLittleHeart(Offset(X(0.42f), Y(0.30f)), 9f, Cherry)
        drawCircle(MintDeep, 4f, Offset(X(0.42f), Y(0.30f) - 11f))
        drawCircle(Butter, 7f, Offset(X(0.47f), Y(0.42f)))
        drawLittleHeart(Offset(X(0.90f), Y(0.66f)), 8f, Rose)
    }
}
