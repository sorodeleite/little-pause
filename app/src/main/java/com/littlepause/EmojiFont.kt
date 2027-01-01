package com.littlepause

import android.content.Context
import android.util.Base64
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import java.io.File

/*
 * emojis estilo iPhone 𖹭
 *
 * a fonte é a mesma "Pooftie Apple Emoji" que o sleep-my-angel usa
 * (e que um dia morou aqui, no calendário antigo): um ttf de emoji
 * colorido (CBDT, o formato que o android lê nativamente). ela mora
 * em assets/fonts/apple-emoji.ttf, com o gêmeo apple-emoji.ttf.b64
 * em texto ao lado pra quando a publicação só aceita texto, igual
 * aos photocards. o app usa qualquer um dos dois: lê o .ttf se
 * existir, senão decodifica o .b64. nos dois casos o arquivo vai
 * parar no filesDir, porque a Font do compose precisa de um File
 * de verdade, não de um asset.
 *
 * só emoji colorido de verdade usa essa fonte. os símbolozinhos
 * decorativos da casa (𖹭 ୨୧ ✿ ✧ ☁ ★ ♪) não existem nela, então
 * continuam na fonte de sempre — senão viram tofu.
 */

private const val EMOJI_FONT_ASSET = "fonts/apple-emoji.ttf"

/** tamanho exato do arquivo, pra saber se a cópia guardada tá inteira. */
private const val EMOJI_FONT_BYTES = 2_691_100L

/** a fonte carregada; começa no padrão e troca quando o arquivo tá pronto. */
var AppleEmojiFont by mutableStateOf<FontFamily>(FontFamily.Default)
    private set

@Volatile
private var emojiFontLoaded = false

/**
 * carrega a fonte uma vez só. qualquer tropeço (asset faltando,
 * arquivo cortado) deixa tudo como estava, no emoji do android.
 */
fun loadAppleEmojiFont(context: Context) {
    if (emojiFontLoaded) return
    synchronized(EMOJI_FONT_ASSET) {
        if (emojiFontLoaded) return
        runCatching {
            val file = File(context.filesDir, "apple-emoji.ttf")
            if (!file.exists() || file.length() != EMOJI_FONT_BYTES) {
                val bytes = runCatching {
                    context.assets.open(EMOJI_FONT_ASSET).use { it.readBytes() }
                }.getOrElse {
                    // sem o .ttf, o gêmeo em texto resolve
                    val encoded = context.assets.open("$EMOJI_FONT_ASSET.b64")
                        .bufferedReader().use { it.readText() }
                    Base64.decode(encoded, Base64.DEFAULT)
                }
                check(bytes.size.toLong() == EMOJI_FONT_BYTES) { "fonte cortada" }
                file.writeBytes(bytes)
            }
            AppleEmojiFont = FontFamily(Font(file))
            emojiFontLoaded = true
        }
    }
}

/** a fonte pronta pra usar num Text; carrega na primeira vez que aparece. */
@Composable
fun rememberAppleEmojiFontFamily(): FontFamily {
    val context = LocalContext.current
    LaunchedEffect(Unit) { loadAppleEmojiFont(context) }
    return AppleEmojiFont
}

/** os símbolozinhos decorativos que nunca vão pra fonte de emoji. */
private val decorativeGlyphs = setOf("𖹭", "୨୧", "✿", "✧", "☁", "★", "♪")

/**
 * é só emoji colorido de verdade (🎀🍓🍒🌙⭐🫧🖼), sem letra junto
 * e sem símbolozinho decorativo? olha os codepoints, porque 𖹭
 * também é um par de surrogates e não pode cair na fonte errada —
 * e a fonte de emoji não tem letra nenhuma, então texto misturado
 * (tipo um título com emoji no meio) fica na fonte de sempre.
 */
internal fun isColorEmoji(text: String): Boolean {
    if (text.isEmpty() || text in decorativeGlyphs) return false
    var sawEmoji = false
    var index = 0
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        when {
            codePoint >= 0x1F000 || codePoint == 0x2B50 -> sawEmoji = true
            // seletor de apresentação e juntador de emoji composto
            codePoint == 0xFE0F || codePoint == 0x200D -> Unit
            else -> return false
        }
        index += Character.charCount(codePoint)
    }
    return sawEmoji
}

/**
 * um Text que mostra emoji colorido no estilo iPhone e deixa o
 * resto (inclusive os decorativos) exatamente como sempre foi.
 */
@Composable
fun EmojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null
) {
    val emojiFont = rememberAppleEmojiFontFamily()
    val colorEmoji = isColorEmoji(text)
    Text(
        // o quadrinho de foto só existe na fonte com o seletor de
        // apresentação junto (🖼 + U+FE0F); sem ele, tofu
        text = if (text == "🖼") "🖼\uFE0F" else text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        fontFamily = if (colorEmoji) emojiFont else null
    )
}
