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

val Paper = Color(0xFFFFFDF6)
val Cream = Color(0xFFFFF0F5)
val Blush = Color(0xFFFDEBF2)
val Lilac = Color(0xFFE3D7F5)
val Sand = Color(0xFFFFF8EE)
val Ink = Color(0xFF4A2B4F)
val Muted = Color(0xFF8A6B84)
val Rose = Color(0xFFF27CA7)
val RoseDeep = Color(0xFFE94F8A)
val Line = Color(0xFFF3C6D8)

val Indigo = Color(0xFF2B2A5E)
val IndigoSoft = Color(0xFF4A3F7A)
val Lavender = Color(0xFFC9B8E8)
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

/** o xadrez rosa e branco dos painéis, desenhado sem precisar de imagem. */
fun Modifier.gingham(cell: Dp = 14.dp): Modifier = drawWithContent {
    drawRect(Paper)
    val step = cell.toPx() * 2
    val stripe = cell.toPx()
    var x = 0f
    while (x < size.width) {
        drawRect(Rose.copy(alpha = 0.16f), Offset(x, 0f), Size(stripe, size.height))
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawRect(Rose.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, stripe))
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
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(container, shape)
            .border(1.2.dp, Rose.copy(alpha = 0.45f), shape)
            .stitchedBorder()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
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
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = modifier.padding(bottom = 4.dp)) {
        Box(
            Modifier.matchParentSize().offset(y = 4.dp)
                .background(if (enabled) shadow else Lavender, shape)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (enabled) container else Lilac, shape)
                .border(1.2.dp, if (enabled) shadow.copy(alpha = 0.6f) else Lavender, shape)
                .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = if (enabled) contentColor else Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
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
