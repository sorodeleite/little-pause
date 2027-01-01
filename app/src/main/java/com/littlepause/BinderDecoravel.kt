package com.littlepause

import android.content.Context
import android.util.Base64
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * o binder decorável 𖹭
 *
 * a casinha não deu pra virar binder de verdade: o diário dela pede
 * upload de foto, e na cópia local o WebView não abre o seletor de
 * arquivos; fora que lá não tem bolsinho, é só página de diário.
 * então o binder mora aqui, nativo, do ladinho das metinhas:
 * páginas com bolsinhos pros cards ganhos, adesivinhos pra colar
 * onde quiser e fundo da página escolhível. tudo guardado no
 * cantinho de sempre (SharedPreferences com json), sem tocar na
 * coleção — ela continua sendo o inventário, aqui é só a vitrine.
 *
 * cada binder é um volume com capinha própria (foto ou cor,
 * título dela, adesivinhos na capa) e no máximo 30 páginas:
 * encheu, começa outro volume do ladinho, binder 1, binder 2...
 * tocar na capa fechada abre o binder com uma viradinha fofa;
 * arrastar a capa pro lado gira o binder inteiro em 360, com
 * contracapa bonitinha atrás, e ao soltar ele volta pra frente
 * com spring molinha, igual ao diário 3D do quartinho.
 */

private const val BINDER_KEY = "photocard_binder_decoravel_json"
private const val SLOTS_PER_PAGE = 9
private const val MAX_PAGES_PER_VOLUME = 30

/**
 * um adesivinho colado: ou um símbolozinho da paleta ([glyph]),
 * ou uma imagem que ela importou da galeria ([image] é o nome do
 * arquivinho copiado pra dentro do app), ou um adesivo antigo do
 * calendário ([asset] é o caminho em assets/stickers/...).
 */
private data class BinderSticker(
    val glyph: String = "",
    val image: String? = null,
    val asset: String? = null,
    val x: Float,
    val y: Float,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipped: Boolean = false,
    /** sombrinha suave embaixo, igual editor de diário. */
    val shadow: Boolean = false,
    /** bordinha branca de adesivo em volta. */
    val border: Boolean = false,
    /** trancado: não arrasta, não gira, não apaga sem destrancar. */
    val locked: Boolean = false
)

private data class BinderPage(
    val background: Int = 0,
    /** foto dela como fundo da página (nome do arquivo interno), se tiver. */
    val backgroundImage: String? = null,
    val slots: List<String?> = List(SLOTS_PER_PAGE) { null },
    val stickers: List<BinderSticker> = emptyList(),
    /** divisória entre seções (ILLIT, KiiiKiii, pippp...): não é página de bolsinhos. */
    val isDivider: Boolean = false,
    val dividerTitle: String = "",
    val dividerGroup: String = "ILLIT"
)

/**
 * um volume do binder: capinha personalizável (título dela, foto
 * ou cor/xadrez de fundo, adesivinhos colados na capa) e as
 * páginas 3x3, no máximo [MAX_PAGES_PER_VOLUME] por volume.
 */
private data class BinderVolume(
    val title: String = "",
    val coverBackground: Int = 0,
    /** foto dela como fundo da capa (nome do arquivo interno), se tiver. */
    val coverImage: String? = null,
    val coverStickers: List<BinderSticker> = emptyList(),
    /**
     * a lombada e a contracapa, personalizáveis igual à capa.
     * fundo -1 = segue o fundinho da capa, até ela escolher outro.
     */
    val spineBackground: Int = -1,
    val spineImage: String? = null,
    /** textinho vertical da lombada, se ela quiser um. */
    val spineText: String = "",
    val backBackground: Int = -1,
    val backImage: String? = null,
    val backStickers: List<BinderSticker> = emptyList(),
    /** a parte de dentro da capa, decorável igual à contracapa. */
    val insideBackground: Int = -1,
    val insideImage: String? = null,
    val insideStickers: List<BinderSticker> = emptyList(),
    /** false = dentro da capa sem texto nenhum, só a arte dela. */
    val insideShowText: Boolean = true,
    /**
     * o pingente do chaveirinho pendurado na lombada, no mesmo formatinho
     * da paleta ("glyph:🎀", "asset:<caminho>", "img:<arquivo>") ou um
     * photocard da coleção ("card:<id>"). null = sem chaveirinho.
     */
    val keychain: String? = "glyph:🎀",
    val pages: List<BinderPage> = listOf(BinderPage())
)

/** tudo do binder num json só: volumes, adesivos importados e a ordem dos cards. */
private data class BinderData(
    val volumes: List<BinderVolume> = listOf(BinderVolume()),
    val importedStickers: List<String> = emptyList(),
    val sort: CardSort = CardSort.Member
)

/** jeitinhos de ordenar os cards, no seletor do bolsinho e na coleção. */
internal enum class CardSort(val label: String) {
    Member("por membro"),
    Rarity("por raridade"),
    Album("por álbum"),
    Quantity("repetidos")
}

private val albumOrder = mapOf(
    "super real me" to 0,
    "i'll like you" to 1,
    "bomb" to 2,
    "not cute anymore" to 3,
    "mamihlapinatapai" to 4,
    "break even" to 5
)

internal fun sortedPhotocards(
    entries: List<PhotocardCatalogEntry>,
    collection: Map<String, Int>,
    sort: CardSort
): List<PhotocardCatalogEntry> = when (sort) {
    CardSort.Member -> entries.sortedWith(
        compareBy(
            { it.member.ordinal },
            { albumOrder[it.albumEra] ?: 9 },
            { -it.rarity.ordinal },
            { it.id }
        )
    )
    CardSort.Rarity -> entries.sortedWith(
        compareBy(
            { -it.rarity.ordinal },
            { it.member.ordinal },
            { albumOrder[it.albumEra] ?: 9 },
            { it.id }
        )
    )
    CardSort.Album -> entries.sortedWith(
        compareBy(
            { albumOrder[it.albumEra] ?: 9 },
            { it.member.ordinal },
            { -it.rarity.ordinal },
            { it.id }
        )
    )
    CardSort.Quantity -> entries.sortedWith(
        compareBy(
            { -(collection[it.id] ?: 0) },
            { it.member.ordinal },
            { -it.rarity.ordinal },
            { it.id }
        )
    )
}

/** os botõezinhos de ordem, compartilhados pelo seletor e pela coleção. */
@Composable
internal fun CardSortChips(sort: CardSort, onChange: (CardSort) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CardSort.entries.forEach { candidate ->
            val selected = sort == candidate
            Text(
                candidate.label,
                color = if (selected) Color.White else DiaryMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.clip(CircleShape)
                    .background(if (selected) DiaryRose else Color.White, CircleShape)
                    .border(1.dp, DiaryLine, CircleShape)
                    .clickable { onChange(candidate) }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            )
        }
    }
}

private val stickerPalette = listOf(
    "𖹭", "୨୧", "🎀", "✿", "✧", "🍓", "🍒", "🌙", "☁", "♪", "⭐", "🫧"
)

/** os fundinhos da página: nome fofo + como pintar. */
private data class PageBackground(val label: String, val base: Color, val stripe: Color?)

private val pageBackgrounds = listOf(
    PageBackground("rosa", Color(0xFFFDF3F6), null),
    PageBackground("lavanda", Color(0xFFF6F2FA), null),
    PageBackground("creme", Color(0xFFFFFBF3), null),
    PageBackground("xadrez rosa", Color(0xFFFFFEFE), Color(0xFFF6E3EA)),
    PageBackground("xadrez lavanda", Color(0xFFFFFEFE), Color(0xFFEAE3F2))
)

private fun Modifier.pageBackground(index: Int): Modifier = drawWithContent {
    val bg = pageBackgrounds[index.coerceIn(pageBackgrounds.indices)]
    drawRect(bg.base)
    if (bg.stripe != null) {
        val step = 30.dp.toPx()
        val band = 15.dp.toPx()
        var d = -size.height
        while (d < size.width + size.height) {
            drawLine(bg.stripe, Offset(d, 0f), Offset(d + size.height, size.height), band)
            drawLine(
                bg.stripe.copy(alpha = 0.55f),
                Offset(d + size.height, 0f), Offset(d, size.height), band
            )
            d += step
        }
    }
    drawContent()
}

private fun parseBinderSticker(item: JSONObject): BinderSticker? {
    val glyph = item.optString("glyph")
    val image = item.optString("image").takeIf { it.isNotEmpty() }
    val asset = item.optString("asset").takeIf { it.isNotEmpty() }
    if (glyph.isEmpty() && image == null && asset == null) return null
    return BinderSticker(
        glyph = glyph,
        image = image,
        asset = asset,
        x = item.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
        y = item.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
        scale = item.optDouble("scale", 1.0).toFloat().coerceIn(0.35f, 3f),
        rotation = item.optDouble("rotation", 0.0).toFloat(),
        flipped = item.optBoolean("flipped", false),
        shadow = item.optBoolean("shadow", false),
        border = item.optBoolean("border", false),
        locked = item.optBoolean("locked", false)
    )
}

private fun parseBinderStickers(json: JSONArray?): List<BinderSticker> {
    val array = json ?: return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        array.optJSONObject(i)?.let(::parseBinderSticker)
    }
}

private fun parseBinderPage(item: JSONObject): BinderPage {
    val slotsJson = item.optJSONArray("slots") ?: JSONArray()
    val slots = (0 until SLOTS_PER_PAGE).map { s ->
        slotsJson.optString(s).takeIf { id ->
            id.isNotEmpty() && photocardCatalog.any { it.id == id }
        }
    }
    return BinderPage(
        background = item.optInt("background", 0).coerceIn(pageBackgrounds.indices),
        backgroundImage = item.optString("backgroundImage").takeIf { it.isNotEmpty() },
        slots = slots,
        stickers = parseBinderStickers(item.optJSONArray("stickers")),
        isDivider = item.optBoolean("isDivider", false),
        dividerTitle = item.optString("dividerTitle"),
        dividerGroup = item.optString("dividerGroup").ifBlank { "ILLIT" }
    )
}

private fun parseBinderPages(json: JSONArray?): List<BinderPage> {
    val array = json ?: return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        array.optJSONObject(i)?.let(::parseBinderPage)
    }
}

private fun parseBinderVolume(item: JSONObject): BinderVolume = BinderVolume(
    title = item.optString("title"),
    coverBackground = item.optInt("coverBackground", 0).coerceIn(pageBackgrounds.indices),
    coverImage = item.optString("coverImage").takeIf { it.isNotEmpty() },
    coverStickers = parseBinderStickers(item.optJSONArray("coverStickers")),
    spineBackground = item.optInt("spineBackground", -1)
        .coerceIn(-1, pageBackgrounds.lastIndex),
    spineImage = item.optString("spineImage").takeIf { it.isNotEmpty() },
    spineText = item.optString("spineText"),
    backBackground = item.optInt("backBackground", -1)
        .coerceIn(-1, pageBackgrounds.lastIndex),
    backImage = item.optString("backImage").takeIf { it.isNotEmpty() },
    backStickers = parseBinderStickers(item.optJSONArray("backStickers")),
    insideBackground = item.optInt("insideBackground", -1)
        .coerceIn(-1, pageBackgrounds.lastIndex),
    insideImage = item.optString("insideImage").takeIf { it.isNotEmpty() },
    insideStickers = parseBinderStickers(item.optJSONArray("insideStickers")),
    insideShowText = item.optBoolean("insideShowText", true),
    // binder de antes do chaveirinho nasce com um lacinho; se ela
    // tirar, fica "" guardado e não volta sozinho
    keychain = if (item.has("keychain")) {
        item.optString("keychain").takeIf { it.isNotEmpty() }
    } else {
        "glyph:🎀"
    },
    pages = parseBinderPages(item.optJSONArray("pages"))
)

/**
 * garante o limite de páginas por volume sem perder nada: volume
 * que passar de 30 páginas se parte em volumes novos (a capinha
 * fica com o primeiro pedaço), e volume sem página ganha uma
 * limpinha. também é a migração do binder antigo, que era um só:
 * as páginas dele viram o binder 1 (e o 2, se já tiver passado).
 */
private fun normalizeVolumes(volumes: List<BinderVolume>): List<BinderVolume> {
    val normalized = volumes.flatMap { volume ->
        val pages = volume.pages.ifEmpty { listOf(BinderPage()) }
        pages.chunked(MAX_PAGES_PER_VOLUME).mapIndexed { index, chunk ->
            if (index == 0) volume.copy(pages = chunk)
            else BinderVolume(pages = chunk)
        }
    }
    return normalized.ifEmpty { listOf(BinderVolume()) }
}

private fun loadBinder(prefs: SharedPreferences): BinderData {
    val raw = prefs.getString(BINDER_KEY, null)?.trim().orEmpty()
    // formato mais antigo ainda: só a lista de páginas, sem volume.
    if (raw.startsWith("[")) {
        val json = runCatching { JSONArray(raw) }.getOrNull() ?: JSONArray()
        return BinderData(
            volumes = normalizeVolumes(listOf(BinderVolume(pages = parseBinderPages(json))))
        )
    }
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
    val volumesJson = json.optJSONArray("volumes")
    val volumes = if (volumesJson != null) {
        (0 until volumesJson.length()).mapNotNull { i ->
            volumesJson.optJSONObject(i)?.let(::parseBinderVolume)
        }
    } else {
        // formato anterior: um binder só, com as páginas soltas no
        // objeto. vira o binder 1, com tudo que já tava colado.
        listOf(BinderVolume(pages = parseBinderPages(json.optJSONArray("pages"))))
    }
    val importedJson = json.optJSONArray("importedStickers") ?: JSONArray()
    val imported = (0 until importedJson.length())
        .map { importedJson.optString(it) }
        .filter { it.isNotEmpty() }
        .distinct()
    val sort = CardSort.entries.firstOrNull { it.name == json.optString("sort") }
        ?: CardSort.Member
    return BinderData(
        volumes = normalizeVolumes(volumes),
        importedStickers = imported,
        sort = sort
    )
}

private fun stickerToJson(sticker: BinderSticker): JSONObject = JSONObject()
    .put("glyph", sticker.glyph)
    .put("image", sticker.image ?: "")
    .put("asset", sticker.asset ?: "")
    .put("x", sticker.x.toDouble())
    .put("y", sticker.y.toDouble())
    .put("scale", sticker.scale.toDouble())
    .put("rotation", sticker.rotation.toDouble())
    .put("flipped", sticker.flipped)
    .put("shadow", sticker.shadow)
    .put("border", sticker.border)
    .put("locked", sticker.locked)

private fun saveBinder(prefs: SharedPreferences, data: BinderData) {
    val volumes = JSONArray()
    data.volumes.forEach { volume ->
        val pages = JSONArray()
        volume.pages.forEach { page ->
            val stickers = JSONArray()
            page.stickers.forEach { sticker -> stickers.put(stickerToJson(sticker)) }
            pages.put(
                JSONObject()
                    .put("background", page.background)
                    .put("backgroundImage", page.backgroundImage ?: "")
                    .put("slots", JSONArray(page.slots.map { it ?: "" }))
                    .put("stickers", stickers)
                    .put("isDivider", page.isDivider)
                    .put("dividerTitle", page.dividerTitle)
                    .put("dividerGroup", page.dividerGroup)
            )
        }
        val coverStickers = JSONArray()
        volume.coverStickers.forEachIndexed { i, sticker -> coverStickers.put(stickerToJson(sticker)) }
        val backStickers = JSONArray()
        volume.backStickers.forEach { sticker -> backStickers.put(stickerToJson(sticker)) }
        val insideStickers = JSONArray()
        volume.insideStickers.forEachIndexed { i, sticker -> insideStickers.put(stickerToJson(sticker)) }
        volumes.put(
            JSONObject()
                .put("title", volume.title)
                .put("coverBackground", volume.coverBackground)
                .put("coverImage", volume.coverImage ?: "")
                .put("coverStickers", coverStickers)
                .put("spineBackground", volume.spineBackground)
                .put("spineImage", volume.spineImage ?: "")
                .put("spineText", volume.spineText)
                .put("backBackground", volume.backBackground)
                .put("backImage", volume.backImage ?: "")
                .put("backStickers", backStickers)
                .put("insideBackground", volume.insideBackground)
                .put("insideImage", volume.insideImage ?: "")
                .put("insideStickers", insideStickers)
                .put("insideShowText", volume.insideShowText)
                .put("keychain", volume.keychain ?: "")
                .put("pages", pages)
        )
    }
    val json = JSONObject()
        .put("volumes", volumes)
        .put("importedStickers", JSONArray(data.importedStickers))
        .put("sort", data.sort.name)
    prefs.edit().putString(BINDER_KEY, json.toString()).apply()
}

/** a ordem escolhida, pra coleção ler e guardar sem pisar no resto do binder. */
internal fun loadCardSort(prefs: SharedPreferences): CardSort = loadBinder(prefs).sort

internal fun saveCardSort(prefs: SharedPreferences, sort: CardSort) {
    saveBinder(prefs, loadBinder(prefs).copy(sort = sort))
}

/*
 * importar da galeria: o seletor de fotos do android (photo picker)
 * não pede permissão nenhuma, e a imagem escolhida é copiada pra
 * dentro do app, diminuída, pra continuar aqui mesmo se ela apagar
 * o original da galeria. adesivo guarda em png pra manter o fundo
 * transparente; fundo de página vai em jpeg, mais levinho.
 */

private fun importedDir(context: Context): File =
    File(context.filesDir, "binder-importados").apply { mkdirs() }

private fun importGalleryImage(
    context: Context,
    uri: Uri,
    maxSize: Int,
    keepTransparency: Boolean
): String? = runCatching {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSize) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    var bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return@runCatching null
    // foto de celular vem deitada nos metadados; endireita antes de guardar
    val orientation = resolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
        )
    } ?: ExifInterface.ORIENTATION_NORMAL
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
    }
    if (!matrix.isIdentity) {
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
    val longest = max(bitmap.width, bitmap.height)
    if (longest > maxSize) {
        val scale = maxSize.toFloat() / longest
        bitmap = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }
    val name = "importado-${UUID.randomUUID()}.${if (keepTransparency) "png" else "jpg"}"
    FileOutputStream(File(importedDir(context), name)).use { out ->
        if (keepTransparency) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        else bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
    }
    name
}.getOrNull()

@Composable
private fun rememberImportedBitmap(name: String?): androidx.compose.ui.graphics.ImageBitmap? {
    val context = LocalContext.current
    return remember(name) {
        name?.let {
            runCatching {
                BitmapFactory.decodeFile(File(importedDir(context), it).absolutePath)
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
}

/** os adesivinhos antigos já decodificados, pra paleta não reler o arquivo. */
private val assetBitmapCache = mutableMapOf<String, ImageBitmap?>()

/**
 * um adesivo antigo dos assets: lê o arquivo se existir, senão
 * decodifica o gêmeo .b64 em texto, igual aos photocards.
 */
@Composable
private fun rememberAssetBitmap(path: String?): ImageBitmap? {
    val context = LocalContext.current
    return remember(path) {
        path?.let { assetPath ->
            if (assetBitmapCache.containsKey(assetPath)) {
                assetBitmapCache[assetPath]
            } else {
                val bitmap = runCatching {
                    context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
                }.getOrNull() ?: runCatching {
                    val encoded = context.assets.open("$assetPath.b64")
                        .bufferedReader().use { it.readText() }
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
                bitmap?.asImageBitmap().also { assetBitmapCache[assetPath] = it }
            }
        }
    }
}

/** o adesivo escolhido na paleta, prontinho pra colar no lugar tocado. */
private fun stickerFromSelection(selected: String, x: Float, y: Float): BinderSticker = when {
    selected.startsWith("img:") ->
        BinderSticker(image = selected.removePrefix("img:"), x = x, y = y)
    selected.startsWith("asset:") ->
        BinderSticker(asset = selected.removePrefix("asset:"), x = x, y = y)
    else ->
        BinderSticker(glyph = selected.removePrefix("glyph:"), x = x, y = y)
}

/**
 * um adesivinho/foto já colado, livre igual editor de diário:
 * arrasta pra qualquer lugar, alça de cima gira, alça do canto
 * redimensiona, X apaga. selecionado ganha caixinha tracejada;
 * sombra e bordinha são opcionais; trancado não mexe.
 */
@Composable
private fun PlacedSticker(
    sticker: BinderSticker,
    areaSize: IntSize,
    sizeDp: Int = 56,
    selected: Boolean = false,
    editing: Boolean = false,
    onSelect: (() -> Unit)? = null,
    onChange: ((BinderSticker) -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val imported = rememberImportedBitmap(sticker.image)
    val asset = rememberAssetBitmap(sticker.asset)
    val bitmap = imported ?: asset
    val density = LocalDensity.current
    val finalSize = (sizeDp * sticker.scale).roundToInt().coerceIn(18, 260)
    val canEdit = editing && onChange != null && !sticker.locked
    // posição da alça durante o arrasto, pra girar/redimensionar
    // pelo ângulo e distância de verdade a partir do centro
    var handlePos by remember(sticker.x, sticker.y, sticker.scale, sticker.rotation) {
        mutableStateOf<Offset?>(null)
    }
    var dragStartScale by remember { mutableFloatStateOf(sticker.scale) }

    Box(
        Modifier.size(finalSize.dp).offset {
            IntOffset(
                x = (sticker.x * areaSize.width).roundToInt() - finalSize / 2,
                y = (sticker.y * areaSize.height).roundToInt() - finalSize / 2
            )
        }
    ) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    rotationZ = sticker.rotation
                    scaleX = if (sticker.flipped) -1f else 1f
                }
                .then(
                    if (sticker.border) Modifier
                        .background(Color.White, RoundedCornerShape(14.dp))
                        .border(3.dp, Color.White, RoundedCornerShape(14.dp))
                        .padding(5.dp)
                    else Modifier
                )
                .pointerInput(canEdit, sticker, areaSize) {
                    if (editing) detectTapGestures { onSelect?.invoke() }
                }
                .pointerInput(canEdit, sticker, areaSize) {
                    if (canEdit) detectDragGestures(
                        onDragStart = { onSelect?.invoke() },
                        onDrag = { change, drag ->
                            change.consume()
                            if (areaSize.width > 0 && areaSize.height > 0) {
                                onChange?.invoke(sticker.copy(
                                    x = (sticker.x + drag.x / areaSize.width)
                                        .coerceIn(0.02f, 0.98f),
                                    y = (sticker.y + drag.y / areaSize.height)
                                        .coerceIn(0.02f, 0.98f)
                                ))
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (sticker.shadow) {
                // sombrinha: cópia escura e clarinha deslocada
                Box(Modifier.fillMaxSize().offset(x = 4.dp, y = 5.dp),
                    contentAlignment = Alignment.Center) {
                    if (bitmap != null) Image(
                        bitmap, null, contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Color.Black),
                        alpha = 0.22f, modifier = Modifier.fillMaxSize()
                    ) else if (sticker.image == null && sticker.asset == null) {
                        EmojiText(sticker.glyph, fontSize = (26 * sticker.scale).sp,
                            color = Color.Black.copy(alpha = 0.22f))
                    }
                }
            }
            if (bitmap != null) {
                Image(bitmap, "adesivo colado", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize())
            } else if (sticker.image == null && sticker.asset == null) {
                EmojiText(sticker.glyph, fontSize = (26 * sticker.scale).sp, color = DiaryRose)
            }
        }

        if (selected && editing) {
            // caixinha tracejada em volta, igual à referência
            Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = sticker.rotation }) {
                drawRoundRect(
                    color = DiaryRose, style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    ),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    size = Size(size.width, size.height)
                )
            }
            if (sticker.locked) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-10).dp)
                        .size(26.dp).clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, DiaryRose, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("🔒", fontSize = 12.sp) }
            } else {
                // alça de girar, em cima, com fiozinho até a caixinha
                Box(
                    Modifier.align(Alignment.TopCenter).offset(y = (-30).dp)
                        .size(28.dp).clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, DiaryRose, CircleShape)
                        .pointerInput(sticker, areaSize) {
                            detectDragGestures(
                                onDragStart = {
                                    handlePos = Offset(
                                        sticker.x * areaSize.width,
                                        sticker.y * areaSize.height -
                                            with(density) { (finalSize / 2 + 16).dp.toPx() }
                                    )
                                },
                                onDragEnd = { handlePos = null },
                                onDragCancel = { handlePos = null },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val center = Offset(
                                        sticker.x * areaSize.width,
                                        sticker.y * areaSize.height
                                    )
                                    val pos = (handlePos ?: center) + drag
                                    handlePos = pos
                                    val angle = Math.toDegrees(
                                        atan2((pos.y - center.y).toDouble(),
                                            (pos.x - center.x).toDouble())
                                    ).toFloat() + 90f
                                    onChange?.invoke(sticker.copy(rotation = angle))
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) { Text("↻", color = DiaryRose, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                // X de apagar, no canto de cima
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-12).dp)
                        .size(28.dp).clip(CircleShape)
                        .background(Color(0xFFF06292), CircleShape)
                        .clickable { onDelete?.invoke() },
                    contentAlignment = Alignment.Center
                ) { Text("×", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                // alça de redimensionar, no canto de baixo
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp)
                        .size(28.dp).clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, DiaryRose, CircleShape)
                        .pointerInput(sticker, areaSize) {
                            detectDragGestures(
                                onDragStart = {
                                    dragStartScale = sticker.scale
                                    handlePos = Offset(
                                        sticker.x * areaSize.width +
                                            with(density) { (finalSize / 2).dp.toPx() },
                                        sticker.y * areaSize.height +
                                            with(density) { (finalSize / 2).dp.toPx() }
                                    )
                                },
                                onDragEnd = { handlePos = null },
                                onDragCancel = { handlePos = null },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val center = Offset(
                                        sticker.x * areaSize.width,
                                        sticker.y * areaSize.height
                                    )
                                    val startDist = with(density) {
                                        (sizeDp * dragStartScale / 2).dp.toPx() * 1.4142f
                                    }.coerceAtLeast(1f)
                                    val pos = (handlePos ?: center) + drag
                                    handlePos = pos
                                    val dist = hypot(pos.x - center.x, pos.y - center.y)
                                    onChange?.invoke(sticker.copy(
                                        scale = (dragStartScale * dist / startDist)
                                            .coerceIn(0.35f, 4f)
                                    ))
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) { Text("⤡", color = DiaryRose, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/**
 * menu do item selecionado, igual ao editor da referência:
 * Frente/Trás (camadas), + Sombra, + Bordinha, Espelhar,
 * Substituir e Trancar. trancado, só destranca e pronto.
 */
@Composable
private fun StickerEditMenu(
    sticker: BinderSticker,
    replacing: Boolean,
    onFront: () -> Unit, onBack: () -> Unit,
    onShadow: () -> Unit, onBorder: () -> Unit,
    onFlip: () -> Unit, onReplace: () -> Unit,
    onLock: () -> Unit, onDone: () -> Unit
) {
    @Composable
    fun MenuButton(label: String, active: Boolean, modifier: Modifier, action: () -> Unit) {
        Text(
            label,
            color = if (active) Color.White else DiaryBrown,
            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 1,
            modifier = modifier.clip(RoundedCornerShape(12.dp))
                .background(if (active) DiaryRose else Color(0xFFF7EFEA),
                    RoundedCornerShape(12.dp))
                .border(1.dp, DiaryLine, RoundedCornerShape(12.dp))
                .clickable { action() }
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clip(RoundedCornerShape(18.dp))
            .background(Color.White, RoundedCornerShape(18.dp))
            .border(1.dp, DiaryLine, RoundedCornerShape(18.dp))
            .padding(10.dp)
    ) {
        Text(
            if (sticker.locked) "item trancado 🔒 destranca pra mexer"
            else if (replacing) "escolhe na grade o que vai no lugar dele 𖹭"
            else "arrasta o item · alça de cima gira · alça do canto aumenta",
            color = DiaryMuted, fontSize = 11.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MenuButton("⬆ Frente", false, Modifier.weight(1f), onFront)
            MenuButton("⬇ Trás", false, Modifier.weight(1f), onBack)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MenuButton(if (sticker.shadow) "☁ Sombra ✓" else "☁ + Sombra",
                sticker.shadow, Modifier.weight(1f), onShadow)
            MenuButton(if (sticker.border) "▢ Bordinha ✓" else "▢ + Bordinha",
                sticker.border, Modifier.weight(1f), onBorder)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MenuButton("⇋ Espelhar", sticker.flipped, Modifier.weight(1f), onFlip)
            MenuButton("🖼 Substituir", replacing, Modifier.weight(1f), onReplace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MenuButton(if (sticker.locked) "🔓 Destrancar" else "🔒 Trancar",
                sticker.locked, Modifier.weight(1f), onLock)
            MenuButton("pronto 𖹭", false, Modifier.weight(1f), onDone)
        }
    }
}

/** título clarinho de seção dentro do personalizar. */
@Composable
private fun GridSectionTitle(text: String, count: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, color = DiaryBrown, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (count != null) Text("$count", color = Color.White, fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).background(DiaryRose, CircleShape)
                .padding(horizontal = 7.dp, vertical = 2.dp))
    }
}

/**
 * um quadradinho da grade de adesivos: miniatura grande, cantos
 * redondos e selinho de escolhido. grade de verdade, sem bolinha
 * apertada em fileira.
 */
@Composable
private fun StickerTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.aspectRatio(1f).clip(shape)
            .background(if (selected) DiaryRoseSoft else Color.White, shape)
            .border(if (selected) 2.5.dp else 1.dp,
                if (selected) DiaryRose else DiaryLine, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
        if (selected) Box(
            Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp)
                .clip(CircleShape).background(DiaryRose, CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

/**
 * a paleta de adesivinhos em GRADE: categorias em grade de
 * abinhas com contagem, adesivos em quadradinhos 4 por fileira
 * com miniatura grande, e a galeria dela como categoria própria
 * (o primeiro quadradinho importa foto nova). serve pra capa,
 * página, atrás, dentro, divisória e chaveirinho.
 */
@Composable
private fun StickerPalette(
    selectedSticker: String,
    erasing: Boolean,
    importedStickers: List<String>,
    onSelect: (String) -> Unit,
    onEraseToggle: () -> Unit,
    onImport: () -> Unit,
    onRemoveImported: (String) -> Unit,
    hint: String
) {
    // categorias: símbolos, as antigas por tema e a galeria dela
    val tabs = buildList {
        add("símbolos" to stickerPalette.size)
        addAll(stickerCategories.map { it.label to it.assets.size })
        add("da galeria" to importedStickers.size)
    }
    var tabIndex by remember { mutableIntStateOf(0) }
    val safeTab = tabIndex.coerceIn(tabs.indices)
    val galleryTab = tabs.lastIndex

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GridSectionTitle("adesivinhos", tabs.sumOf { it.second })
        // categorias em grade: 3 abinhas por fileira, sem rolar de lado
        tabs.chunked(3).forEach { rowTabs ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowTabs.forEach { (label, count) ->
                    val index = tabs.indexOfFirst { it.first == label }
                    val selected = index == safeTab
                    Text(
                        "$label · $count",
                        color = if (selected) Color.White else DiaryMuted,
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(CircleShape)
                            .background(if (selected) DiaryRose else Color.White, CircleShape)
                            .border(1.dp, DiaryLine, CircleShape)
                            .clickable { tabIndex = index }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    )
                }
                repeat(3 - rowTabs.size) { Box(Modifier.weight(1f)) }
            }
        }

        GridSectionTitle(tabs[safeTab].first, tabs[safeTab].second)
        when {
            safeTab == 0 -> stickerPalette.chunked(4).forEach { rowGlyphs ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowGlyphs.forEach { glyph ->
                        StickerTile(
                            selected = !erasing && selectedSticker == "glyph:$glyph",
                            onClick = { onSelect("glyph:$glyph") },
                            modifier = Modifier.weight(1f)
                        ) { EmojiText(glyph, fontSize = 30.sp, color = DiaryRose) }
                    }
                    repeat(4 - rowGlyphs.size) { Box(Modifier.weight(1f)) }
                }
            }
            safeTab < galleryTab -> {
                val category = stickerCategories[safeTab - 1]
                category.assets.chunked(4).forEach { rowAssets ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowAssets.forEach { assetPath ->
                            val thumb = rememberAssetBitmap(assetPath)
                            StickerTile(
                                selected = !erasing && selectedSticker == "asset:$assetPath",
                                onClick = { onSelect("asset:$assetPath") },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (thumb != null) Image(
                                    bitmap = thumb,
                                    contentDescription = "adesivo ${category.label}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(7.dp)
                                ) else Text("𖹭", fontSize = 24.sp, color = DiaryRose)
                            }
                        }
                        repeat(4 - rowAssets.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
            else -> {
                // galeria dela: primeiro quadradinho importa, depois as fotos dela
                val cells: List<String?> = listOf(null) + importedStickers
                cells.chunked(4).forEach { rowCells ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowCells.forEach { name ->
                            if (name == null) {
                                StickerTile(selected = false, onClick = onImport,
                                    modifier = Modifier.weight(1f)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("+", color = DiaryRose, fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text("importar", color = DiaryMuted, fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            } else {
                                val thumb = rememberImportedBitmap(name)
                                Box(Modifier.weight(1f)) {
                                    StickerTile(
                                        selected = !erasing && selectedSticker == "img:$name",
                                        onClick = { onSelect("img:$name") },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (thumb != null) Image(
                                            bitmap = thumb,
                                            contentDescription = "adesivo importado",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(6.dp)
                                        ) else Text("𖹭", fontSize = 24.sp, color = DiaryRose)
                                    }
                                    // o xizinho tira da paleta (o colado fica)
                                    Box(
                                        Modifier.size(20.dp).align(Alignment.TopStart)
                                            .offset(x = (-4).dp, y = (-4).dp)
                                            .clip(CircleShape)
                                            .background(Color.White, CircleShape)
                                            .border(1.dp, DiaryLine, CircleShape)
                                            .clickable { onRemoveImported(name) },
                                        contentAlignment = Alignment.Center
                                    ) { Text("×", fontSize = 13.sp, color = DiaryMuted) }
                                }
                            }
                        }
                        repeat(4 - rowCells.size) { Box(Modifier.weight(1f)) }
                    }
                }
                if (importedStickers.isEmpty()) Text(
                    "nenhuma foto importada ainda: toca no + pra trazer da galeria 𖹭",
                    color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "+ importar da galeria",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(CircleShape)
                    .background(DiaryRose, CircleShape)
                    .clickable { onImport() }
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            )
            Text(
                "borrachinha",
                color = if (erasing) Color.White else DiaryMuted,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(CircleShape)
                    .background(if (erasing) DiaryRose else Color.White, CircleShape)
                    .border(1.dp, DiaryLine, CircleShape)
                    .clickable { onEraseToggle() }
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            )
        }
        Text(hint, color = DiaryMuted, fontSize = 11.sp)
    }
}

/** os furinhos das argolas, do ladinho esquerdo da página aberta. */
@Composable
private fun BinderRings(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(74.dp)) {
        repeat(3) {
            Box(
                Modifier.size(13.dp).clip(CircleShape)
                    .background(Color.White, CircleShape)
                    .border(1.5.dp, DiaryRose, CircleShape)
            )
        }
    }
}

/**
 * o sininho do chaveirinho: um "timtim" sintetizado na hora,
 * sem arquivo de som e sem permissão nova. são duas batidinhas
 * de sino (fundamental + parciais inarmônicos com decaimento
 * exponencial, que nem sininho de verdade), volume baixinho.
 * throttle de 380ms pra mexer rápido não virar metralhadora, e
 * cada AudioTrack se libera sozinho quando acaba de tocar.
 */
private class KeychainBell {
    private var track: AudioTrack? = null
    private var lastPlayMs = 0L
    private val pcm: ShortArray by lazy { synthesize() }

    fun timtim() {
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayMs < 380L) return
        lastPlayMs = now
        runCatching {
            releaseTrack()
            val bell = AudioTrack.Builder()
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
            track = bell
            bell.write(pcm, 0, pcm.size)
            bell.setNotificationMarkerPosition(pcm.size)
            bell.setPlaybackPositionUpdateListener(
                object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(finished: AudioTrack?) {
                        if (finished === track) releaseTrack()
                    }

                    override fun onPeriodicNotification(track: AudioTrack?) = Unit
                },
                Handler(Looper.getMainLooper())
            )
            bell.setVolume(0.55f)
            bell.play()
        }.onFailure { releaseTrack() }
    }

    fun release() = releaseTrack()

    private fun releaseTrack() {
        track?.let { old ->
            runCatching { old.stop() }
            old.release()
        }
        track = null
    }

    private fun synthesize(): ShortArray {
        val frames = SAMPLE_RATE // 1 segundinho de cauda
        val samples = ShortArray(frames)
        // as duas batidinhas do timtim: dó agudinho e mi, a
        // segunda um tiquinho depois e mais baixinho
        val strikes = listOf(
            Triple(0.0, 2093.0, 0.55),
            Triple(0.16, 2637.0, 0.38)
        )
        // parciais de sino: razão pra fundamental, peso e
        // velocidade do decaimento (os agudos morrem primeiro)
        val partials = listOf(
            Triple(1.0, 1.0, 5.5),
            Triple(2.76, 0.35, 14.0),
            Triple(5.40, 0.12, 26.0),
            Triple(8.93, 0.05, 42.0)
        )
        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            var value = 0.0
            for ((start, fundamental, gain) in strikes) {
                val local = t - start
                if (local < 0.0) continue
                // ataque rapidinho mas sem clique
                val attack = 1.0 - exp(-local * 320.0)
                for ((ratio, weight, decay) in partials) {
                    value += gain * weight * attack * exp(-local * decay) *
                        sin(2.0 * PI * fundamental * ratio * local)
                }
            }
            samples[i] = (value * 0.16 * Short.MAX_VALUE)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return samples
    }

    private companion object {
        const val SAMPLE_RATE = 44100
    }
}

/**
 * o chaveirinho pendurado no topo da lombada 𖹭
 *
 * argolinha e correntinha desenhadas, pingente embaixo girando em
 * 3D: arrastar pro lado gira o pingente (rotationY com câmera,
 * igual ao diário 3D do quartinho) e desloca o pêndulo; ao
 * soltar, ele cai e balança com gravidade de verdade (integra
 * ângulo e velocidade angular quadro a quadro, com
 * amortecimento, até parar no prumo). toque rapidinho dá um
 * girinho completo comemorativo e um empurrãozinho no pêndulo.
 * mexer nele faz "timtim" de sininho. o verso é só o 𖹭 livre,
 * sem cartãozinho, pra foto não aparecer espelhada quando ele
 * vira de costas (photocard mostra o verso oficial da era).
 * o gesto é só dele: não abre a capa nem cola adesivo.
 */
@Composable
private fun BinderKeychain(charm: String, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val rotationY = remember(charm) { Animatable(0f) }
    // o pêndulo: ângulo em graus a partir do prumo e velocidade
    // angular em graus/segundo. começa deslocadinho pra já
    // balançar de leve quando aparece, que nem pendurado agora.
    var angle by remember(charm) { mutableFloatStateOf(5f) }
    var angularVelocity by remember(charm) { mutableFloatStateOf(0f) }
    var physicsJob by remember(charm) { mutableStateOf<Job?>(null) }
    var spinning by remember(charm) { mutableStateOf(false) }
    // altura da frente, pro verso livre ocupar o mesmo lugar
    var pendantHeightPx by remember(charm) { mutableIntStateOf(0) }
    val bell = remember(charm) { KeychainBell() }
    DisposableEffect(charm) {
        onDispose {
            physicsJob?.cancel()
            bell.release()
        }
    }

    // gravidade de verdade: α = -(g/L)·sin(θ) - c·ω, integrado
    // em passinhos. g/L = 39/s² dá período de ~1s (chaveirinho
    // de verdade seria rápido demais e viraria tremedeira);
    // c = 0,85/s amortece em poucos balanços, sem parar seco.
    fun startPendulum() {
        physicsJob?.cancel()
        physicsJob = scope.launch {
            var lastFrame = withFrameNanos { it }
            while (true) {
                val frame = withFrameNanos { it }
                val dt = ((frame - lastFrame) / 1_000_000_000f)
                    .coerceIn(0f, 1f / 30f)
                lastFrame = frame
                if (dt > 0f) {
                    val step = dt / 4f
                    repeat(4) {
                        val thetaRad = (angle * PI / 180.0).toFloat()
                        val acceleration =
                            -2235f * sin(thetaRad) - 0.85f * angularVelocity
                        angularVelocity += acceleration * step
                        angle += angularVelocity * step
                    }
                }
                if (abs(angle) < 0.08f && abs(angularVelocity) < 1.2f) {
                    angle = 0f
                    angularVelocity = 0f
                    break
                }
            }
        }
    }

    LaunchedEffect(charm) { startPendulum() }

    // velocidade do giro 3D durante o arrasto, pra soltar com
    // embalo em vez de frear de repente
    var spinVelocity by remember(charm) { mutableFloatStateOf(0f) }
    var tiltX by remember(charm) { mutableFloatStateOf(-5f) }
    var lastDragMs by remember(charm) { mutableStateOf(0L) }

    fun settle() {
        // volta pra frente (ou pra volta completa mais perto)
        // com o embalo do arrasto, e o pêndulo segue sozinho
        val target = (rotationY.value / 360f).roundToInt() * 360f
        scope.launch {
            rotationY.animateTo(
                target,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                initialVelocity = spinVelocity.coerceIn(-720f, 720f)
            )
        }
        tiltX = -5f
        if (abs(angularVelocity) > 200f) bell.timtim()
        startPendulum()
    }

    Column(
        modifier.width(92.dp)
            .pointerInput(charm) {
                // um gesto só (antes toque e arrasto brigavam e o giro
                // travava): arrastar gira livre nos dois eixos, toque
                // rapidinho sem arrastar dá a volta completa
                var totalDrag = 0f
                var downMs = 0L
                detectDragGestures(
                    onDragStart = {
                        bell.timtim()
                        physicsJob?.cancel()
                        spinVelocity = 0f
                        totalDrag = 0f
                        downMs = SystemClock.uptimeMillis()
                        scope.launch { rotationY.stop(); spinning = false }
                    },
                    onDragEnd = {
                        val quickTap = totalDrag < 14f &&
                            SystemClock.uptimeMillis() - downMs < 350L
                        if (quickTap) {
                            angularVelocity += if (angularVelocity < -20f) -175f else 175f
                            startPendulum()
                            if (!spinning) {
                                spinning = true
                                scope.launch {
                                    try {
                                        rotationY.animateTo(rotationY.value + 360f,
                                            tween(780, easing = FastOutSlowInEasing))
                                    } finally { spinning = false }
                                }
                            }
                        } else settle()
                    },
                    onDragCancel = { settle() }
                ) { change, dragAmount ->
                    change.consume()
                    totalDrag += abs(dragAmount.x) + abs(dragAmount.y)
                    val radiusPx = 105f * density
                    val deltaAngle = dragAmount.x / radiusPx * 180f / PI.toFloat()
                    val before = angle
                    angle = (angle + deltaAngle).coerceIn(-58f, 58f)
                    val applied = angle - before
                    tiltX = (tiltX - dragAmount.y * 0.12f).coerceIn(-28f, 18f)
                    val now = change.uptimeMillis
                    if (lastDragMs > 0L && now > lastDragMs) {
                        val dtSec = (now - lastDragMs) / 1000f
                        angularVelocity = angularVelocity * 0.6f +
                            (applied / dtSec).coerceIn(-420f, 420f) * 0.4f
                        spinVelocity = spinVelocity * 0.6f +
                            (dragAmount.x * 0.85f / dtSec).coerceIn(-1100f, 1100f) * 0.4f
                    }
                    lastDragMs = now
                    scope.launch { rotationY.snapTo(rotationY.value + dragAmount.x * 0.85f) }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // a argolinha presa no topo da lombada (o ponto fixo)
        Box(
            Modifier.size(17.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.65f), CircleShape)
                .border(2.5.dp, DiaryRose, CircleShape)
        )
        // correntinha e pingente balançando juntos a partir da
        // argolinha, que nem chaveiro pendurado de verdade
        Column(
            Modifier.offset(y = (-4).dp).graphicsLayer {
                rotationZ = angle
                transformOrigin = TransformOrigin(0.5f, 0f)
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                repeat(3) { index ->
                    Box(
                        Modifier.size(width = 7.dp, height = 11.dp)
                            .border(1.8.dp, DiaryRose, CircleShape)
                            .graphicsLayer {
                                rotationZ = if (index % 2 == 0) 14f else -14f
                            }
                    )
                }
            }
            // o pingente, girando em 3D a partir da correntinha
            Box(
                Modifier.offset(y = (-3).dp).graphicsLayer {
                    this.rotationY = rotationY.value
                    rotationX = tiltX
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    cameraDistance = 8f * density
                },
                contentAlignment = Alignment.Center
            ) {
                val showingBack =
                    cos(Math.toRadians(rotationY.value.toDouble())) < 0.0
                // se o pingente é photocard, o verso é o fundo oficial da era
                val backEntry = if (charm.startsWith("card:")) {
                    photocardCatalog.firstOrNull {
                        it.id == charm.removePrefix("card:")
                    }
                } else {
                    null
                }
                val backPhoto = backEntry?.let { rememberPhotocardBack(it) }
                if (showingBack && backPhoto != null && backEntry != null) {
                    Box(
                        Modifier.size(width = 66.dp, height = 96.dp)
                            .shadow(5.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                            .padding(3.dp)
                    ) {
                        Image(
                            bitmap = backPhoto,
                            contentDescription =
                                "verso do photocard ${backEntry.albumEra}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                                .clip(RoundedCornerShape(9.dp))
                        )
                        Box(
                            Modifier.align(Alignment.TopCenter)
                                .padding(top = 4.dp)
                                .size(9.dp).clip(CircleShape)
                                .background(
                                    Color.White.copy(alpha = 0.85f),
                                    CircleShape
                                )
                                .border(1.5.dp, DiaryRose, CircleShape)
                        )
                    }
                } else if (showingBack) {
                    // verso de chaveiro de verdade: a mesma arte,
                    // espelhada (versão oposta), pra encaixar
                    // certinho com a frente quando ele gira
                    Box(Modifier.graphicsLayer { scaleX = -1f }) {
                        KeychainPendant(charm)
                    }
                } else {
                    Box(Modifier.onSizeChanged { pendantHeightPx = it.height }) {
                        KeychainPendant(charm)
                    }
                }
            }
        }
    }
}

/** a argolinha pequenininha que prende o pingente na correntinha. */
@Composable
private fun KeychainJumpRing(modifier: Modifier = Modifier) {
    Box(
        modifier.size(11.dp).clip(CircleShape)
            .border(2.dp, DiaryRose, CircleShape)
    )
}

/**
 * a frente do pingente, livre sem disquinho de acrílico:
 * símbolozinho grandão sem fundo, adesivo ou foto dela no
 * formato dela (transparência preservada, sem recorte redondo
 * nem moldura) ou o mini photocard, que continua card.
 */
@Composable
private fun KeychainPendant(charm: String) {
    val imported = rememberImportedBitmap(
        charm.removePrefix("img:").takeIf { charm.startsWith("img:") }
    )
    val asset = rememberAssetBitmap(
        charm.removePrefix("asset:").takeIf { charm.startsWith("asset:") }
    )
    val entry = if (charm.startsWith("card:")) {
        photocardCatalog.firstOrNull { it.id == charm.removePrefix("card:") }
    } else {
        null
    }
    val photo = entry?.let { rememberPhotocardPhoto(it) }
    val bitmap = imported ?: asset

    when {
        entry != null -> {
            // mini photocard pendurado, com furinho e moldura branquinha
            Box(
                Modifier.size(width = 66.dp, height = 96.dp)
                    .shadow(5.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                    .padding(3.dp)
            ) {
                if (photo != null) {
                    Image(
                        bitmap = photo,
                        contentDescription = "chaveirinho ${entry.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .clip(RoundedCornerShape(9.dp))
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(DiaryRoseSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        EmojiText(entry.member.motif, fontSize = 30.sp)
                    }
                }
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
                        .size(9.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.85f), CircleShape)
                        .border(1.5.dp, DiaryRose, CircleShape)
                )
                Text(
                    entry.member.displayName,
                    color = Color.White, fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                        .background(DiaryBrown.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
        bitmap != null -> {
            // adesivinho ou foto dela, livre no formato dela:
            // cabe em 84×104dp mantendo a proporção, sem
            // recortar, sem moldura e sem fundo
            val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
            val widthDp = minOf(84f, 104f * aspect)
            val heightDp = widthDp / aspect
            Box(contentAlignment = Alignment.TopCenter) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "chaveirinho",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.padding(top = 5.dp)
                        .size(width = widthDp.dp, height = heightDp.dp)
                )
                KeychainJumpRing()
            }
        }
        else -> {
            // símbolozinho da paleta, grandão e livre, sem disquinho
            Box(
                Modifier.size(width = 76.dp, height = 80.dp),
                contentAlignment = Alignment.Center
            ) {
                EmojiText(
                    charm.removePrefix("glyph:"),
                    fontSize = 54.sp,
                    color = DiaryRose,
                    modifier = Modifier.padding(top = 8.dp)
                )
                KeychainJumpRing(Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

/** o fundinho que vale: o escolhido, ou o da capa se ela não mexeu. */
private fun BinderVolume.spineBg(): Int =
    if (spineBackground in pageBackgrounds.indices) spineBackground else coverBackground

private fun BinderVolume.backBg(): Int =
    if (backBackground in pageBackgrounds.indices) backBackground else coverBackground

private fun BinderVolume.insideBg(): Int =
    if (insideBackground in pageBackgrounds.indices) insideBackground else coverBackground

/**
 * a lombadinha do binder: cor/xadrez ou foto dela, com o textinho
 * vertical subindo. mora na beirinha da capa e da contracapa, e é
 * ela que aparece de ladinho no meio do giro 360.
 */
@Composable
private fun BinderSpineStrip(volume: BinderVolume, modifier: Modifier = Modifier) {
    val spineBitmap = rememberImportedBitmap(volume.spineImage)
    Box(
        modifier.width(34.dp).fillMaxHeight()
            .pageBackground(volume.spineBg()),
        contentAlignment = Alignment.Center
    ) {
        if (spineBitmap != null) {
            Image(
                bitmap = spineBitmap,
                contentDescription = "foto da lombada",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier.matchParentSize()
                    .background(Color.White.copy(alpha = 0.30f))
            )
        }
        Box(
            Modifier.matchParentSize()
                .background(DiaryRose.copy(alpha = 0.16f))
        )
        val label = volume.spineText.ifBlank { volume.title }
        if (label.isNotBlank()) {
            Text(
                label,
                color = DiaryBrown,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.offset(x = 7.dp).width(240.dp)
                    .graphicsLayer { rotationZ = -90f }
            )
        }
    }
}

/**
 * a contracapa do volume, que aparece atrás no giro 360: fundo
 * dela (foto ou cor/xadrez), lombada na beirinha, título e os
 * adesivinhos colados atrás. [mirrored] desfaz o espelho do giro,
 * pra texto e foto não aparecerem virados. no modo de
 * personalizar, tocar cola (ou tira) adesivo, igual à capa.
 */
@Composable
private fun BinderBackCover(
    volume: BinderVolume,
    volumeNumber: Int,
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
    editing: Boolean = false,
    onStickerTap: (Float, Float) -> Unit = { _, _ -> },
    selectedStickerIndex: Int? = null,
    onStickerSelect: (Int) -> Unit = {},
    onStickerChange: (Int, BinderSticker) -> Unit = { _, _ -> },
    onStickerDelete: (Int) -> Unit = {}
) {
    var backSize by remember { mutableStateOf(IntSize.Zero) }
    val backBitmap = rememberImportedBitmap(volume.backImage)
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.shadow(6.dp, shape).clip(shape)
            .pageBackground(volume.backBg())
            .border(1.dp, DiaryLine, shape)
            .onSizeChanged { backSize = it }
            .pointerInput(editing) {
                if (editing) {
                    detectTapGestures { offset ->
                        val fx = if (size.width > 0) offset.x / size.width else 0.5f
                        val fy = if (size.height > 0) offset.y / size.height else 0.5f
                        onStickerTap(
                            fx.coerceIn(0.03f, 0.97f),
                            fy.coerceIn(0.03f, 0.97f)
                        )
                    }
                }
            }
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // no giro, o binder tá de costas: sem isso, título e
                // foto da contracapa apareceriam espelhados
                if (mirrored) scaleX = -1f
            }
        ) {
            if (backBitmap != null) {
                Image(
                    bitmap = backBitmap,
                    contentDescription = "foto da contracapa",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    Modifier.matchParentSize()
                        .background(Color.White.copy(alpha = 0.35f))
                )
            }
            // a lombada, do lado de cá, é a beirinha da direita
            BinderSpineStrip(
                volume,
                Modifier.align(Alignment.CenterEnd)
            )
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("𖹭", color = DiaryRose, fontSize = 34.sp)
                if (volume.title.isNotBlank()) Text(
                    volume.title, color = DiaryBrown, fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                )
                Text(
                    "little pause · binder $volumeNumber",
                    color = DiaryMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                if (editing) "toca atrás pra colar · toca num adesivo pra tirar"
                else "arrasta pra voltar 𖹭",
                color = DiaryMuted,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp, end = 34.dp)
            )
            volume.backStickers.forEachIndexed { i, sticker ->
                PlacedSticker(sticker, backSize, sizeDp = 64,
                    selected = selectedStickerIndex == i, editing = editing,
                    onSelect = { onStickerSelect(i) },
                    onChange = { onStickerChange(i, it) },
                    onDelete = { onStickerDelete(i) })
            }
        }
    }
}


/**
 * a parte de dentro da capa, primeira vista ao abrir o binder:
 * fundo dela (foto ou cor/xadrez), lombada na beirinha e os
 * adesivinhos colados por dentro. [editing] deixa tocar pra
 * colar (ou tirar) adesivo, igual à contracapa.
 */
@Composable
private fun BinderInsideCover(
    volume: BinderVolume,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    onStickerTap: (Float, Float) -> Unit = { _, _ -> },
    selectedStickerIndex: Int? = null,
    onStickerSelect: (Int) -> Unit = {},
    onStickerChange: (Int, BinderSticker) -> Unit = { _, _ -> },
    onStickerDelete: (Int) -> Unit = {}
) {
    var insideSize by remember { mutableStateOf(IntSize.Zero) }
    val insideBitmap = rememberImportedBitmap(volume.insideImage)
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.shadow(6.dp, shape).clip(shape)
            .pageBackground(volume.insideBg())
            .border(1.dp, DiaryLine, shape)
            .onSizeChanged { insideSize = it }
            .pointerInput(editing) {
                if (editing) {
                    detectTapGestures { offset ->
                        val fx = if (size.width > 0) offset.x / size.width else 0.5f
                        val fy = if (size.height > 0) offset.y / size.height else 0.5f
                        onStickerTap(
                            fx.coerceIn(0.03f, 0.97f),
                            fy.coerceIn(0.03f, 0.97f)
                        )
                    }
                }
            }
    ) {
        if (insideBitmap != null) {
            Image(
                bitmap = insideBitmap,
                contentDescription = "foto de dentro da capa",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier.matchParentSize()
                    .background(Color.White.copy(alpha = 0.35f))
            )
        }
        // a lombada por dentro, na beirinha da esquerda
        BinderSpineStrip(volume, Modifier.align(Alignment.CenterStart))
        if (volume.insideShowText) Column(
            Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("𖹭", color = DiaryRose, fontSize = 34.sp)
            if (volume.title.isNotBlank()) Text(
                volume.title, color = DiaryBrown, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
            Text("verso da capa ✿", color = DiaryMuted, fontSize = 12.sp,
                textAlign = TextAlign.Center)
        }
        Text(
            if (editing) "toca pra colar · toca num adesivo pra tirar"
            else "isso é o verso da capa, não uma folha · setinha pra página 1 𖹭",
            color = DiaryMuted,
            fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 34.dp)
        )
        volume.insideStickers.forEachIndexed { i, sticker ->
            PlacedSticker(sticker, insideSize, sizeDp = 64,
                selected = selectedStickerIndex == i, editing = editing,
                onSelect = { onStickerSelect(i) },
                onChange = { onStickerChange(i, it) },
                onDelete = { onStickerDelete(i) })
        }
    }
}

/**
 * a capinha fechada do volume: fundo dela (foto ou cor/xadrez),
 * título no meio e adesivinhos colados (sem furinhos na capa).
 * fora do modo de personalizar, tocar abre o binder; personalizando,
 * o toque cola (ou tira) adesivo, igualzinho à página.
 */
@Composable
private fun BinderCover(
    volume: BinderVolume,
    volumeNumber: Int,
    editing: Boolean,
    onTap: () -> Unit,
    onStickerTap: (Float, Float) -> Unit,
    selectedStickerIndex: Int? = null,
    onStickerSelect: (Int) -> Unit = {},
    onStickerChange: (Int, BinderSticker) -> Unit = { _, _ -> },
    onStickerDelete: (Int) -> Unit = {}
) {
    var coverSize by remember { mutableStateOf(IntSize.Zero) }
    val coverBitmap = rememberImportedBitmap(volume.coverImage)
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxSize().shadow(6.dp, shape).clip(shape)
            .pageBackground(volume.coverBackground)
            .border(1.dp, DiaryLine, shape)
            .onSizeChanged { coverSize = it }
            .pointerInput(editing) {
                detectTapGestures { offset ->
                    if (editing) {
                        val fx = if (size.width > 0) offset.x / size.width else 0.5f
                        val fy = if (size.height > 0) offset.y / size.height else 0.5f
                        onStickerTap(
                            fx.coerceIn(0.03f, 0.97f),
                            fy.coerceIn(0.03f, 0.97f)
                        )
                    } else {
                        onTap()
                    }
                }
            }
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = "foto da capa",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier.matchParentSize()
                    .background(Color.White.copy(alpha = 0.35f))
            )
        }
        // a lombadinha personalizada na beirinha (sem furinhos na capa)
        BinderSpineStrip(volume, Modifier.align(Alignment.CenterStart))
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EmojiText("🎀", fontSize = 34.sp)
            if (volume.title.isNotBlank()) Text(
                volume.title, color = DiaryBrown, fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
            Text(
                "binder $volumeNumber · ${volume.pages.size} " +
                    "página${if (volume.pages.size == 1) "" else "s"} 𖹭",
                color = DiaryMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
        Text(
            if (editing) "toca na capa pra colar · toca num adesivo pra tirar"
            else "toca pra abrir · arrasta pra girar 𖹭",
            color = DiaryMuted,
            fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
        )
        volume.coverStickers.forEachIndexed { i, sticker ->
            PlacedSticker(sticker, coverSize, sizeDp = 64,
                selected = selectedStickerIndex == i, editing = editing,
                onSelect = { onStickerSelect(i) },
                onChange = { onStickerChange(i, it) },
                onDelete = { onStickerDelete(i) })
        }
    }
}

/**
 * a primeira página espiando por baixo da capa enquanto ela abre:
 * os bolsinhos 3x3 e os adesivos, sem toque nenhum. é ela que a
 * animação revela antes de entregar a página de verdade.
 */
@Composable
private fun BinderPagePreview(page: BinderPage) {
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    val backgroundBitmap = rememberImportedBitmap(page.backgroundImage)
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).pageBackground(page.background)
            .border(1.dp, DiaryLine, shape)
            .onSizeChanged { pageSize = it }
    ) {
        if (backgroundBitmap != null) {
            Image(
                bitmap = backgroundBitmap,
                contentDescription = "fundo da página",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier.matchParentSize()
                    .background(Color.White.copy(alpha = 0.55f))
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 14.dp, top = 16.dp, bottom = 16.dp)) {
            BinderRings(Modifier.padding(top = 26.dp))
            Column(
                Modifier.weight(1f).padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                page.slots.chunked(3).forEach { rowSlots ->
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        rowSlots.forEach { cardId ->
                            Box(Modifier.weight(1f)) {
                                BinderPocket(
                                    entry = cardId?.let { id ->
                                        photocardCatalog.firstOrNull { it.id == id }
                                    },
                                    picking = false,
                                    onClick = {}
                                )
                            }
                        }
                    }
                }
            }
        }
        page.stickers.forEach { sticker ->
            PlacedSticker(sticker, pageSize)
        }
    }
}

private enum class BinderMode { Cards, Stickers }

/**
 * a grade de fundinhos: cores/xadrez em quadradinhos com
 * prévia e nome, e a foto dela como quadradinho próprio com
 * miniatura. [selected] -1 = "igual à capa" (quando
 * [onPickFollowCover] existe). usada na capa, lombada, atrás,
 * dentro da capa, página e divisória.
 */
@Composable
private fun BackgroundPickerGrid(
    selected: Int,
    imageName: String?,
    onPickFollowCover: (() -> Unit)? = null,
    onPickColor: (Int) -> Unit,
    onPickPhoto: () -> Unit
) {
    val hasImage = imageName != null
    val photoThumb = rememberImportedBitmap(imageName)
    // células da grade: -2 igual à capa, 0.. cores, -3 foto dela
    val cells = buildList {
        if (onPickFollowCover != null) add(-2)
        addAll(pageBackgrounds.indices)
        add(-3)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GridSectionTitle("fundo: cor, xadrez ou foto sua")
        cells.chunked(3).forEach { rowCells ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowCells.forEach { cell ->
                    val isSelected = when (cell) {
                        -2 -> selected < 0 && !hasImage
                        -3 -> hasImage
                        else -> !hasImage && selected == cell
                    }
                    val label = when (cell) {
                        -2 -> "igual à capa"
                        -3 -> if (hasImage) "foto sua ✓" else "foto da galeria"
                        else -> pageBackgrounds[cell].label
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val shape = RoundedCornerShape(16.dp)
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1.35f).clip(shape)
                                .then(
                                    when (cell) {
                                        -2 -> Modifier.pageBackground(0)
                                        -3 -> Modifier.background(Color.White, shape)
                                        else -> Modifier.pageBackground(cell)
                                    }
                                )
                                .border(if (isSelected) 2.5.dp else 1.dp,
                                    if (isSelected) DiaryRose else DiaryLine, shape)
                                .clickable {
                                    when (cell) {
                                        -2 -> onPickFollowCover?.invoke()
                                        -3 -> onPickPhoto()
                                        else -> onPickColor(cell)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                cell == -3 && photoThumb != null -> Image(
                                    bitmap = photoThumb,
                                    contentDescription = "foto de fundo escolhida",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                cell == -3 -> EmojiText("🖼", fontSize = 24.sp)
                                cell == -2 -> Text("𖹭", color = DiaryRose, fontSize = 20.sp)
                            }
                            if (isSelected) Box(
                                Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp)
                                    .clip(CircleShape).background(DiaryRose, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✓", color = Color.White, fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(label, color = if (isSelected) DiaryRose else DiaryMuted,
                            fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - rowCells.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun DecorativeBinder(prefs: SharedPreferences, collection: Map<String, Int>) {
    val context = LocalContext.current
    var data by remember { mutableStateOf(loadBinder(prefs)) }
    var volumeIndex by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(BinderMode.Cards) }
    // o adesivo escolhido: "glyph:🎀" símbolo, "asset:<caminho>" antigo
    // do calendário ou "img:<arquivo>" importado da galeria
    var selectedSticker by remember { mutableStateOf("glyph:${stickerPalette.first()}") }
    var erasing by remember { mutableStateOf(false) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    // a capa: fechada ela mostra a capinha; abrindo, ela gira e
    // revela a primeira página; aberta, quem aparece são as páginas
    var coverOpen by remember { mutableStateOf(false) }
    // aberto, a primeira vista é dentro da capa; daí pras páginas
    var showingInside by remember { mutableStateOf(false) }
    var binderSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    var editingCover by remember { mutableStateOf(false) }
    val coverProgress = remember { Animatable(0f) }
    // o giro 360 do binder fechado: arrastar gira, soltar volta
    // pra frente com spring molinha
    val binderSpin = remember { Animatable(0f) }
    var binderTiltExtra by remember { mutableFloatStateOf(0f) }
    var personalizeTab by remember { mutableIntStateOf(0) }
    var selSurface by remember { mutableStateOf<String?>(null) }
    var replacingSticker by remember { mutableStateOf(false) }
    var selIndex by remember { mutableStateOf<Int?>(null) }
    var editZoom by remember { mutableFloatStateOf(1f) }
    var showingBinder by remember { mutableStateOf(false) }
    var showStep by remember { mutableIntStateOf(-1) }
    val showAnim = remember { Animatable(0f) }
    var cardFilter by remember { mutableStateOf("livres") }
    // a viradinha 3D ao trocar de página nas setinhas
    val pageFlip = remember { Animatable(0f) }
    var pageFlipDirection by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    val volumes = data.volumes
    val safeVolume = volumeIndex.coerceIn(volumes.indices)
    val volume = volumes[safeVolume]
    val pages = volume.pages
    val safeIndex = pageIndex.coerceIn(pages.indices)
    val page = pages[safeIndex]

    fun persist(updated: BinderData, keepStoredSort: Boolean = true) {
        // a coleção também guarda a ordem; não pisa nela sem querer
        val final = if (keepStoredSort) updated.copy(sort = loadBinder(prefs).sort) else updated
        data = final
        saveBinder(prefs, final)
    }

    fun updateVolume(transform: (BinderVolume) -> BinderVolume) {
        persist(
            data.copy(
                volumes = volumes.mapIndexed { i, v ->
                    if (i == safeVolume) transform(v) else v
                }
            )
        )
    }

    fun updatePage(transform: (BinderPage) -> BinderPage) {
        updateVolume { current ->
            current.copy(
                pages = current.pages.mapIndexed { i, p ->
                    if (i == safeIndex) transform(p) else p
                }
            )
        }
    }

    /** soltou o giro: volta pra frente (volta completa mais perto). */
    fun settleSpin(velocity: Float = 0f) {
        scope.launch {
            // embalo do dedo continua e pousa na volta mais perto
            val projected = binderSpin.value + velocity * 0.22f
            val target = (projected / 360f).roundToInt() * 360f
            binderSpin.animateTo(
                target,
                spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
                initialVelocity = velocity.coerceIn(-1400f, 1400f)
            )
            binderSpin.snapTo(0f)
            binderTiltExtra = 0f
        }
    }

    /** troca de volume e volta pra capinha fechada dele. */
    fun switchVolume(index: Int) {
        volumeIndex = index
        pageIndex = 0
        pickingSlot = null
        editingCover = false
        coverOpen = false
        showingInside = false
        scope.launch {
            coverProgress.snapTo(0f)
            binderSpin.snapTo(0f)
        }
    }

    /** um volume novinho no fim da prateleira, já na capinha dele. */
    fun createVolume() {
        val updated = data.copy(volumes = volumes + BinderVolume())
        persist(updated)
        switchVolume(updated.volumes.lastIndex)
    }

    /** a viradinha da capa: gira pra esquerda e revela dentro dela. */
    fun openBinder() {
        if (editingCover) return
        pageIndex = 0
        pickingSlot = null
        showingInside = true
        scope.launch {
            binderSpin.snapTo(0f)
            coverProgress.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
            coverOpen = true
        }
    }

    /** fecha o binder: a capa volta girando por cima do que tiver aberto. */
    fun closeBinder() {
        pickingSlot = null
        scope.launch {
            binderSpin.snapTo(0f)
            coverOpen = false
            coverProgress.animateTo(0f, tween(550, easing = FastOutSlowInEasing))
            showingInside = false
        }
    }

    // ---- editor de adesivos: tocar seleciona (caixinha), tocar
    // no vazio cola o da paleta já selecionado; a barrinha mexe
    // em tamanho/giro/espelho. vale pra capa, atrás, dentro,
    // página e divisória, tudo igual.
    fun stickersOf(surface: String): List<BinderSticker> = when (surface) {
        "cover" -> volume.coverStickers
        "back" -> volume.backStickers
        "inside" -> volume.insideStickers
        else -> page.stickers
    }
    fun setStickers(surface: String, list: List<BinderSticker>) {
        when (surface) {
            "cover" -> updateVolume { it.copy(coverStickers = list) }
            "back" -> updateVolume { it.copy(backStickers = list) }
            "inside" -> updateVolume { it.copy(insideStickers = list) }
            else -> updatePage { it.copy(stickers = list) }
        }
    }
    fun stickerTap(surface: String, fx: Float, fy: Float) {
        val list = stickersOf(surface)
        val nearIndex = list.indexOfLast { sticker ->
            abs(sticker.x - fx) < 0.09f * sticker.scale &&
                abs(sticker.y - fy) < 0.07f * sticker.scale
        }
        when {
            erasing && nearIndex >= 0 && !list[nearIndex].locked -> {
                setStickers(surface, list.filterIndexed { i, _ -> i != nearIndex })
                selSurface = null; selIndex = null
            }
            nearIndex >= 0 -> {
                selSurface = surface; selIndex = nearIndex; replacingSticker = false
            }
            !erasing -> {
                val added = stickerFromSelection(selectedSticker, fx, fy)
                setStickers(surface, list + added)
                selSurface = surface; selIndex = list.size
            }
            else -> { selSurface = null; selIndex = null }
        }
    }
    fun editSelected(
        allowLocked: Boolean = false,
        transform: (BinderSticker) -> BinderSticker
    ) {
        val surface = selSurface ?: return
        val index = selIndex ?: return
        val list = stickersOf(surface)
        if (index !in list.indices) return
        if (list[index].locked && !allowLocked) return
        setStickers(surface, list.mapIndexed { i, st -> if (i == index) transform(st) else st })
    }
    fun selectedStickerItem(): BinderSticker? {
        val surface = selSurface ?: return null
        val index = selIndex ?: return null
        return stickersOf(surface).getOrNull(index)
    }
    /** camadas: frente = mais pra cima na pilha, trás = mais pra baixo. */
    fun moveSelectedLayer(delta: Int) {
        val surface = selSurface ?: return
        val index = selIndex ?: return
        val list = stickersOf(surface).toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        if (list[index].locked) return
        val item = list.removeAt(index)
        list.add(target, item)
        setStickers(surface, list)
        selIndex = target
    }
    fun deleteSelected() {
        val surface = selSurface ?: return
        val index = selIndex ?: return
        val list = stickersOf(surface)
        if (index !in list.indices || list[index].locked) return
        setStickers(surface, list.filterIndexed { i, _ -> i != index })
        selSurface = null; selIndex = null; replacingSticker = false
    }
    /** escolher na grade: normalmente arma o próximo a colar;
     *  no modo substituir, troca o item selecionado no lugar. */
    fun chooseSticker(chosen: String) {
        if (replacingSticker && selectedStickerItem() != null) {
            val replacement = stickerFromSelection(chosen, 0f, 0f)
            editSelected { current ->
                current.copy(
                    glyph = replacement.glyph,
                    image = replacement.image,
                    asset = replacement.asset
                )
            }
            replacingSticker = false
        } else {
            selectedSticker = chosen
        }
        erasing = false
    }
    /** callbacks do editor livre pra uma superfície. */
    fun stickerSelect(surface: String): (Int) -> Unit = { index ->
        selSurface = surface; selIndex = index
    }
    fun stickerChange(surface: String): (Int, BinderSticker) -> Unit = { index, updated ->
        val list = stickersOf(surface)
        if (index in list.indices && !list[index].locked) {
            setStickers(surface, list.mapIndexed { i, st -> if (i == index) updated else st })
            selSurface = surface; selIndex = index
        }
    }
    fun stickerDelete(surface: String): (Int) -> Unit = { index ->
        selSurface = surface; selIndex = index; deleteSelected()
    }
    fun insideStickerTap(fx: Float, fy: Float) = stickerTap("inside", fx, fy)

    /** tira um importado da paleta; o arquivo só some se nada tiver ele colado. */
    fun removeImported(name: String) {
        val stillUsed = volumes.any { current ->
            current.keychain == "img:$name" ||
                current.coverStickers.any { it.image == name } ||
                current.backStickers.any { it.image == name } ||
                current.insideStickers.any { it.image == name } ||
                current.pages.any { pg -> pg.stickers.any { it.image == name } }
        }
        if (!stillUsed) {
            runCatching { File(importedDir(context), name).delete() }
        }
        if (selectedSticker == "img:$name") {
            selectedSticker = "glyph:${stickerPalette.first()}"
        }
        persist(data.copy(importedStickers = data.importedStickers - name))
    }

    // seletor de fotos do android: sem permissão, ela escolhe e pronto
    val stickerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 512, keepTransparency = true)
                ?.let { name ->
                    persist(
                        data.copy(importedStickers = data.importedStickers + name)
                    )
                    selectedSticker = "img:$name"
                    erasing = false
                }
        }
    }
    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 1200, keepTransparency = false)
                ?.let { name -> updatePage { it.copy(backgroundImage = name) } }
        }
    }
    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 1200, keepTransparency = false)
                ?.let { name -> updateVolume { it.copy(coverImage = name) } }
        }
    }
    val keychainPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 512, keepTransparency = true)
                ?.let { name ->
                    persist(
                        data.copy(
                            volumes = volumes.mapIndexed { i, v ->
                                if (i == safeVolume) v.copy(keychain = "img:$name") else v
                            },
                            importedStickers = data.importedStickers + name
                        )
                    )
                }
        }
    }
    val spinePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 800, keepTransparency = false)
                ?.let { name -> updateVolume { it.copy(spineImage = name) } }
        }
    }
    val backPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 1200, keepTransparency = false)
                ?.let { name -> updateVolume { it.copy(backImage = name) } }
        }
    }
    val insidePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importGalleryImage(context, uri, maxSize = 1200, keepTransparency = false)
                ?.let { name -> updateVolume { it.copy(insideImage = name) } }
        }
    }
    fun pickSticker() = stickerPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickBackground() = backgroundPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickCoverBackground() = coverPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickKeychainPhoto() = keychainPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickSpineBackground() = spinePicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickBackBackground() = backPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    fun pickInsideBackground() = insidePicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )

    // quantas cópias de cada card já estão nos bolsinhos (todos os
    // volumes, todas as páginas). o bolsinho sendo trocado não
    // conta contra ele mesmo.
    fun placedCount(cardId: String, exceptSlot: Int?): Int =
        volumes.withIndex().sumOf { (v, current) ->
            current.pages.withIndex().sumOf { (i, p) ->
                p.slots.withIndex().count { (s, id) ->
                    id == cardId &&
                        !(v == safeVolume && i == safeIndex && s == exceptSlot)
                }
            }
        }

    // trocou de página nas setinhas: a página nova entra virando
    // em 3D a partir da lombada, igual folhear de verdade
    LaunchedEffect(safeIndex, safeVolume) {
        val direction = pageFlipDirection
        if (direction != 0) {
            pageFlip.snapTo(62f * direction)
            pageFlip.animateTo(
                0f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            pageFlipDirection = 0
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "meu binder 𖹭",
            detail = "toca num bolsinho pra pôr um card, e decora do seu jeitinho"
        )

        // a prateleirinha: binder 1, binder 2... e um novinho quando quiser
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            volumes.forEachIndexed { index, current ->
                val selected = index == safeVolume
                Text(
                    if (current.title.isBlank()) "binder ${index + 1}"
                    else "${index + 1} · ${current.title}",
                    color = if (selected) Color.White else DiaryMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.clip(CircleShape)
                        .background(if (selected) DiaryRose else Color.White, CircleShape)
                        .border(1.dp, DiaryLine, CircleShape)
                        .clickable { switchVolume(index) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
            Text(
                "+ binder novo",
                color = DiaryRose,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.clip(CircleShape)
                    .background(Color.White, CircleShape)
                    .border(1.dp, DiaryRose, CircleShape)
                    .clickable { createVolume() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }

        if (showingBinder) {
            // mostrar binder: menu abrindo em 3D (inspirado no
            // heyhi do KiiiKiii): capa gira pela lombada, verso
            // da capa aparece, páginas folheiam uma a uma
            Text("mostrar binder ✿", color = DiaryBrown, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().aspectRatio(0.82f)) {
                // o que a capa revela: verso da capa, depois páginas/divisórias
                when {
                    showStep <= 0 -> BinderInsideCover(volume, Modifier.fillMaxSize())
                    else -> {
                        val showPage = pages[(showStep - 1).coerceIn(pages.indices)]
                        if (showPage.isDivider) Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp))
                                .pageBackground(showPage.background)
                                .border(1.dp, DiaryLine, RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("✿", color = DiaryRose, fontSize = 34.sp)
                                Text(showPage.dividerGroup, color = DiaryBrown,
                                    fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                if (showPage.dividerTitle.isNotBlank())
                                    Text(showPage.dividerTitle, color = DiaryMuted, fontSize = 15.sp)
                            }
                        } else BinderPagePreview(showPage)
                    }
                }
                if (showStep < 0 || showAnim.value < 1f) Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        rotationY = -168f * showAnim.value
                        rotationX = -4f * showAnim.value
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        cameraDistance = 7.5f * density.density
                        alpha = if (showAnim.value < 0.94f) 1f
                            else 1f - (showAnim.value - 0.94f) / 0.06f
                    }
                ) {
                    BinderCover(volume, safeVolume + 1, editing = false,
                        onTap = {}, onStickerTap = { _, _ -> })
                }
                volume.keychain?.let { charm ->
                    BinderKeychain(charm, Modifier.align(Alignment.TopStart)
                        .offset(x = (-22).dp, y = 2.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                DiaryArrow("‹") {
                    if (showStep > 0) showStep -= 1
                }
                Text(
                    when {
                        showStep < 0 -> "abrindo…"
                        showStep == 0 -> "verso da capa 𖹭"
                        else -> {
                            val pg = pages[(showStep - 1).coerceIn(pages.indices)]
                            if (pg.isDivider) "divisória ${pg.dividerGroup}"
                            else "página $showStep de ${pages.size}"
                        }
                    },
                    color = DiaryBrown, fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
                DiaryArrow("›") {
                    if (showStep in 0 until pages.size) showStep += 1
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("folhear sozinho 𖹭", color = Color.White, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(DiaryRose, CircleShape)
                        .clickable {
                            scope.launch {
                                if (showStep < 0) return@launch
                                while (showStep < pages.size) {
                                    kotlinx.coroutines.delay(1100)
                                    showStep += 1
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp))
                Text("fechar o mostrar ✿", color = DiaryBrown, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(Color.White, CircleShape)
                        .border(1.dp, DiaryLine, CircleShape)
                        .clickable {
                            scope.launch {
                                showStep = -1
                                showAnim.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
                                showingBinder = false
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp))
            }
        } else if (!coverOpen) {
            // o binder fechado: tocar na capa abre com a viradinha,
            // arrastar pro lado gira ele inteiro em 360 (contracapa
            // atrás, sem espelhar) e soltar volta pra frente com
            // spring. o gesto mora aqui fora, sem girar junto, pra
            // coordenada não inverter quando ele tá de costas; o
            // chaveirinho consome o arrasto dele e não gira o binder.
            // personalizando, o arrasto desliga e o toque cola adesivo.
            Box(
                Modifier.onSizeChanged { binderSize = it }
                    .pointerInput(editingCover) {
                    if (!editingCover) {
                        var velocity = 0f
                        var lastMs = 0L
                        detectDragGestures(
                            onDragStart = {
                                velocity = 0f; lastMs = 0L
                                scope.launch { binderSpin.stop() }
                            },
                            onDragEnd = { settleSpin(velocity) },
                            onDragCancel = { settleSpin(velocity) }
                        ) { change, dragAmount ->
                            change.consume()
                            val now = change.uptimeMillis
                            if (lastMs > 0L && now > lastMs) {
                                val dt = (now - lastMs) / 1000f
                                velocity = velocity * 0.55f +
                                    (dragAmount.x * 0.75f / dt).coerceIn(-1600f, 1600f) * 0.45f
                            }
                            lastMs = now
                            binderTiltExtra = (binderTiltExtra - dragAmount.y * 0.05f)
                                .coerceIn(-14f, 10f)
                            scope.launch {
                                binderSpin.snapTo(binderSpin.value + dragAmount.x * 0.75f)
                            }
                        }
                    }
                }
            ) {
                val spin = binderSpin.value
                val showingBack =
                    cos(Math.toRadians(spin.toDouble())) < 0.0
                // volume de verdade, no espírito da casinha (lá é
                // WebGL com malha e câmera girando): o binder é
                // uma caixinha grossa, com lombada de um lado,
                // borda de páginas do outro, topo de páginas e
                // sombra no chão acompanhando o giro. a inclinação
                // é a câmera olhando um pouquinho de cima, e ela
                // aumenta de ladinho pra mostrar o topo.
                val binderTilt = binderTiltExtra -(2f + 6f *
                    abs(sin(Math.toRadians(spin.toDouble()))).toFloat())
                val spineFaceColor = androidx.compose.ui.graphics.lerp(
                    pageBackgrounds[volume.spineBg()].base, DiaryRose, 0.45f
                )
                // o chaveirinho mora no topo da lombada, como na
                // maioria dos binders: a argolinha acompanha a
                // projeção do topo da lombada no giro 360 (na
                // frente ela fica na esquerda, de costas vai pra
                // direita junto com a lombada), e o pingente
                // pendura retinho, sem girar junto nem espelhar.
                // quando a lombada passa pra trás, ele vai pra
                // trás do binder também, em vez de flutuar na frente.
                val spinRad = Math.toRadians(spin.toDouble())
                val tiltRad = Math.toRadians(binderTilt.toDouble())
                val hwPx = binderSize.width / 2f
                val hhPx = binderSize.height / 2f
                val spineX1 = -hwPx * cos(spinRad).toFloat()
                val spineZ1 = hwPx * sin(spinRad).toFloat()
                val spineY2 = -hhPx * cos(tiltRad).toFloat() -
                    spineZ1 * sin(tiltRad).toFloat()
                val spineZ2 = -hhPx * sin(tiltRad).toFloat() +
                    spineZ1 * cos(tiltRad).toFloat()
                val camPx = VolumeCameraFactor * density.density * 72f
                val spineScale = if (binderSize.width > 0) {
                    camPx / (camPx - spineZ2)
                } else {
                    1f
                }
                val ringCenterXPx = hwPx + spineX1 * spineScale +
                    with(density) { 24.dp.toPx() } * cos(spinRad).toFloat()
                val ringTopYPx = hhPx + spineY2 * spineScale +
                    with(density) { 2.dp.toPx() }
                val keychainBehind = spineZ2 < 0f && binderSize.width > 0
                val spineKeychain: @Composable () -> Unit = {
                    volume.keychain?.let { charm ->
                        key("spine-keychain") {
                            BinderKeychain(
                                charm = charm,
                                modifier = Modifier.offset {
                                    IntOffset(
                                        (ringCenterXPx -
                                            with(density) { 46.dp.toPx() })
                                            .roundToInt(),
                                        ringTopYPx.roundToInt()
                                    )
                                }
                            )
                        }
                    }
                }
                if (keychainBehind) spineKeychain()
                Volume3dFaces(
                    spinDeg = spin,
                    tiltDeg = binderTilt,
                    thicknessDp = 38f,
                    leftColor = spineFaceColor,
                    rightColor = Color(0xFFFFF6E8),
                    topColor = Color(0xFFFFF6E8),
                    bottomColor = Color(0xFFF0DFC8),
                    rightStriped = true,
                    topStriped = true,
                    cornerRadiusDp = 22f,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    Modifier.graphicsLayer {
                        rotationY = spin
                        rotationX = binderTilt
                        // a capa mora na frente da caixinha grossa,
                        // a contracapa atrás dela: o deslocamento é
                        // a projeção exata do centro da face, pra
                        // borda dela casar com a lombada
                        val faceOff = volumeFaceOffsetPx(
                            spin, binderTilt, 38f, density.density, showingBack
                        )
                        translationX = faceOff.x
                        translationY = faceOff.y
                        cameraDistance = VolumeCameraFactor * density.density
                    }
                ) {
                // por baixo da capa girando: dentro da capa, que
                // é a primeira vista ao abrir (a página embaixo
                // só dá a altura do binder). fechando a partir
                // das páginas, quem espia é a página mesmo.
                if (showingInside) {
                    Box {
                        BinderPagePreview(page)
                        BinderInsideCover(
                            volume = volume,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                } else {
                    BinderPagePreview(page)
                }
                if (showingBack) {
                    BinderBackCover(
                        volume = volume,
                        volumeNumber = safeVolume + 1,
                        modifier = Modifier.matchParentSize(),
                        mirrored = true
                    )
                } else Box(
                    Modifier.matchParentSize().graphicsLayer {
                        val progress = coverProgress.value
                        rotationY = -165f * progress
                        rotationX = -3f * progress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        cameraDistance = 8.5f * density.density
                        alpha = if (progress < 0.92f) 1f else 1f - (progress - 0.92f) / 0.08f
                    }
                ) {
                    BinderCover(
                        volume = volume,
                        volumeNumber = safeVolume + 1,
                        editing = editingCover,
                        onTap = { openBinder() },
                        onStickerTap = { fx, fy -> stickerTap("cover", fx, fy) },
                        selectedStickerIndex = if (selSurface == "cover") selIndex else null,
                        onStickerSelect = stickerSelect("cover"),
                        onStickerChange = stickerChange("cover"),
                        onStickerDelete = stickerDelete("cover")
                    )
                }
                }
                // luz e brilho na capa/contracapa conforme o ângulo
                Volume3dFaces(
                    spinDeg = spin,
                    tiltDeg = binderTilt,
                    thicknessDp = 38f,
                    leftColor = spineFaceColor,
                    rightColor = Color(0xFFFFF6E8),
                    topColor = Color(0xFFFFF6E8),
                    bottomColor = Color(0xFFF0DFC8),
                    overlayShading = true,
                    cornerRadiusDp = 22f,
                    modifier = Modifier.matchParentSize()
                )
                if (!keychainBehind) spineKeychain()
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "abrir o binder 𖹭",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape)
                        .background(DiaryRose, CircleShape)
                        .clickable {
                            editingCover = false
                            openBinder()
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
                Text(
                    "mostrar binder ✿",
                    color = DiaryBrown, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .border(1.dp, DiaryRose, CircleShape)
                        .clickable {
                            editingCover = false
                            showingBinder = true
                            showStep = -1
                            scope.launch {
                                showAnim.snapTo(0f)
                                showAnim.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                                showStep = 0
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
                Text(
                    if (editingCover) "pronto 𖹭" else "personalizar a capa ✿",
                    color = if (editingCover) Color.White else DiaryBrown,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape)
                        .background(if (editingCover) DiaryRose else Color.White, CircleShape)
                        .border(1.dp, DiaryLine, CircleShape)
                        .clickable {
                            editingCover = !editingCover
                            // personalizando, o binder fica de frente
                            scope.launch { binderSpin.snapTo(0f) }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }

            if (editingCover) {
                DiaryCard {
                    // partes do personalizar em grade: uma de cada vez, sem rolar
                    GridSectionTitle("o que você quer mexer?")
                    listOf("capa", "chaveirinho", "lombada", "atrás", "dentro da capa")
                        .chunked(3).forEach { rowLabels ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowLabels.forEach { label ->
                                    val index = listOf("capa", "chaveirinho", "lombada",
                                        "atrás", "dentro da capa").indexOf(label)
                                    val selected = personalizeTab == index
                                    Text(label, color = if (selected) Color.White else DiaryMuted,
                                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f).clip(CircleShape)
                                            .background(if (selected) DiaryRose else Color.White, CircleShape)
                                            .border(1.dp, DiaryLine, CircleShape)
                                            .clickable { personalizeTab = index; selSurface = null; selIndex = null }
                                            .padding(horizontal = 8.dp, vertical = 9.dp))
                                }
                                repeat(3 - rowLabels.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    // zoom da área de personalizar + barrinha do selecionado
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("zoom", color = DiaryMuted, fontSize = 11.sp)
                        listOf("−" to -0.25f, "+" to 0.25f).forEach { (label, delta) ->
                            Text(label, color = DiaryBrown, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(CircleShape)
                                    .background(Color.White, CircleShape)
                                    .border(1.dp, DiaryLine, CircleShape)
                                    .clickable { editZoom = (editZoom + delta).coerceIn(0.75f, 2.5f) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                        Text("${(editZoom * 100).roundToInt()}%", color = DiaryMuted, fontSize = 11.sp)
                        if (editZoom != 1f) Text("voltar", color = DiaryRose, fontSize = 11.sp,
                            modifier = Modifier.clickable { editZoom = 1f }
                                .padding(horizontal = 6.dp, vertical = 5.dp))
                    }
                    selectedStickerItem()?.let { item ->
                        StickerEditMenu(
                            sticker = item,
                            replacing = replacingSticker,
                            onFront = { moveSelectedLayer(1) },
                            onBack = { moveSelectedLayer(-1) },
                            onShadow = { editSelected { it.copy(shadow = !it.shadow) } },
                            onBorder = { editSelected { it.copy(border = !it.border) } },
                            onFlip = { editSelected { it.copy(flipped = !it.flipped) } },
                            onReplace = {
                                if (!item.locked) replacingSticker = !replacingSticker
                            },
                            onLock = {
                                editSelected(allowLocked = true) {
                                    it.copy(locked = !it.locked)
                                }
                                replacingSticker = false
                            },
                            onDone = {
                                selSurface = null; selIndex = null
                                replacingSticker = false
                            }
                        )
                    }
                    if (personalizeTab == 0) {
                    Text(
                        "nome do binder (opcional) 𖹭",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedTextField(
                        value = volume.title,
                        onValueChange = { title ->
                            updateVolume { it.copy(title = title.take(40)) }
                        },
                        placeholder = { Text("nome do binder (se quiser, pode ficar sem)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    BackgroundPickerGrid(
                        selected = volume.coverBackground,
                        imageName = volume.coverImage,
                        onPickColor = { index ->
                            updateVolume { it.copy(coverBackground = index, coverImage = null) }
                        },
                        onPickPhoto = { pickCoverBackground() }
                    )
                    if (volume.coverImage != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pickCoverBackground() }) {
                                Text(
                                    "trocar a foto da capa",
                                    color = DiaryRose, fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = {
                                updateVolume { it.copy(coverImage = null) }
                            }) {
                                Text("voltar pra cor", color = DiaryMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    }
                    if (personalizeTab == 1) {
                    Text(
                        "o chaveirinho da lombada 𖹭",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "pendurado no topo da lombada: arrasta e solta " +
                            "que ele balança com gravidade e faz timtim, " +
                            "toca rapidinho pra dar um girinho",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    // uma foto da galeria como pingente, livre e
                    // sem circulozinho em volta
                    Text(
                        if (volume.keychain?.startsWith("img:") == true) {
                            "🖼 trocar a foto da galeria"
                        } else {
                            "🖼 uma foto da galeria"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape)
                            .background(DiaryRose, CircleShape)
                            .clickable { pickKeychainPhoto() }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                    Text(
                        "a foto fica livre no chaveirinho, no formato " +
                            "dela, sem moldura redonda 𖹭",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    StickerPalette(
                        selectedSticker = volume.keychain ?: "",
                        erasing = volume.keychain == null,
                        importedStickers = data.importedStickers,
                        onSelect = { chosen ->
                            updateVolume { it.copy(keychain = chosen) }
                        },
                        onEraseToggle = {
                            updateVolume {
                                it.copy(
                                    keychain = if (it.keychain == null) {
                                        "glyph:${stickerPalette.first()}"
                                    } else {
                                        null
                                    }
                                )
                            }
                        },
                        onImport = { pickKeychainPhoto() },
                        onRemoveImported = { name -> removeImported(name) },
                        hint = "escolhe um adesivinho pra virar pingente" +
                            (if (data.importedStickers.isNotEmpty())
                                " · o × tira o importado da paleta" else "")
                    )
                    Text(
                        "ou um photocard seu de pingente",
                        color = DiaryBrown, fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val ownedForKeychain = sortedPhotocards(
                        photocardCatalog.filter { (collection[it.id] ?: 0) > 0 },
                        collection,
                        data.sort
                    )
                    if (ownedForKeychain.isEmpty()) {
                        Text(
                            "ainda sem cards por aqui… bate uma metinha e " +
                                "abre um pacotinho ✿",
                            color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                        )
                    } else {
                        ownedForKeychain.chunked(4).forEach { rowEntries ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowEntries.forEach { entry ->
                                    Box(Modifier.weight(1f)) {
                                        BinderPocket(
                                            entry = entry,
                                            picking = volume.keychain == "card:${entry.id}",
                                            onClick = {
                                                updateVolume {
                                                    it.copy(keychain = "card:${entry.id}")
                                                }
                                            }
                                        )
                                    }
                                }
                                repeat(4 - rowEntries.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                    if (volume.keychain != null) {
                        TextButton(onClick = {
                            updateVolume { it.copy(keychain = null) }
                        }) {
                            Text(
                                "tirar o chaveirinho",
                                color = DiaryMuted, fontSize = 12.sp
                            )
                        }
                    }
                    }
                    if (personalizeTab == 0) {
                    Text(
                        "adesivinhos na capa ✿",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    StickerPalette(
                        selectedSticker = selectedSticker,
                        erasing = erasing,
                        importedStickers = data.importedStickers,
                        onSelect = { chosen -> chooseSticker(chosen) },
                        onEraseToggle = { erasing = !erasing },
                        onImport = { pickSticker() },
                        onRemoveImported = { name -> removeImported(name) },
                        hint = "toca na capa pra colar, toca num adesivo pra tirar" +
                            (if (data.importedStickers.isNotEmpty())
                                " · o × tira o importado da paleta" else "")
                    )
                    }
                    if (personalizeTab == 2) {
                    Text(
                        "a lombadinha 𖹭",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "a beirinha do binder, que aparece de ladinho " +
                            "no giro: cor, xadrez ou foto sua",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    BackgroundPickerGrid(
                        selected = volume.spineBackground,
                        imageName = volume.spineImage,
                        onPickFollowCover = {
                            updateVolume {
                                it.copy(spineBackground = -1, spineImage = null)
                            }
                        },
                        onPickColor = { index ->
                            updateVolume {
                                it.copy(spineBackground = index, spineImage = null)
                            }
                        },
                        onPickPhoto = { pickSpineBackground() }
                    )
                    if (volume.spineImage != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pickSpineBackground() }) {
                                Text(
                                    "trocar a foto da lombada",
                                    color = DiaryRose, fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = {
                                updateVolume { it.copy(spineImage = null) }
                            }) {
                                Text("voltar pra cor", color = DiaryMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = volume.spineText,
                        onValueChange = { text ->
                            updateVolume { it.copy(spineText = text.take(30)) }
                        },
                        placeholder = { Text("textinho da lombada (se quiser)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    }
                    if (personalizeTab == 3) {
                    Text(
                        "atrás do binder ✿",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "a contracapa que aparece no giro 360: fundo " +
                            "seu e adesivinhos colados atrás",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    BackgroundPickerGrid(
                        selected = volume.backBackground,
                        imageName = volume.backImage,
                        onPickFollowCover = {
                            updateVolume {
                                it.copy(backBackground = -1, backImage = null)
                            }
                        },
                        onPickColor = { index ->
                            updateVolume {
                                it.copy(backBackground = index, backImage = null)
                            }
                        },
                        onPickPhoto = { pickBackBackground() }
                    )
                    if (volume.backImage != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pickBackBackground() }) {
                                Text(
                                    "trocar a foto de trás",
                                    color = DiaryRose, fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = {
                                updateVolume { it.copy(backImage = null) }
                            }) {
                                Text("voltar pra cor", color = DiaryMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    // a prévia de trás, tocável pra colar adesivo
                    Box(Modifier.fillMaxWidth().height(300.dp).graphicsLayer { scaleX = editZoom; scaleY = editZoom }) {
                        BinderBackCover(
                            volume = volume,
                            volumeNumber = safeVolume + 1,
                            modifier = Modifier.fillMaxSize(),
                            editing = true,
                            onStickerTap = { fx, fy -> stickerTap("back", fx, fy) },
                            selectedStickerIndex = if (selSurface == "back") selIndex else null,
                            onStickerSelect = stickerSelect("back"),
                            onStickerChange = stickerChange("back"),
                            onStickerDelete = stickerDelete("back")
                        )
                    }
                    StickerPalette(
                        selectedSticker = selectedSticker,
                        erasing = erasing,
                        importedStickers = data.importedStickers,
                        onSelect = { chosen -> chooseSticker(chosen) },
                        onEraseToggle = { erasing = !erasing },
                        onImport = { pickSticker() },
                        onRemoveImported = { name -> removeImported(name) },
                        hint = "toca atrás pra colar, toca num adesivo pra tirar" +
                            (if (data.importedStickers.isNotEmpty())
                                " · o × tira o importado da paleta" else "")
                    )
                    }
                    if (personalizeTab == 4) {
                    Text(
                        "dentro da capa 𖹭",
                        color = DiaryBrown, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "a primeira vista ao abrir o binder: fundo " +
                            "seu e adesivinhos colados por dentro",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    BackgroundPickerGrid(
                        selected = volume.insideBackground,
                        imageName = volume.insideImage,
                        onPickFollowCover = {
                            updateVolume {
                                it.copy(insideBackground = -1, insideImage = null)
                            }
                        },
                        onPickColor = { index ->
                            updateVolume {
                                it.copy(insideBackground = index, insideImage = null)
                            }
                        },
                        onPickPhoto = { pickInsideBackground() }
                    )
                    if (volume.insideImage != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pickInsideBackground() }) {
                                Text(
                                    "trocar a foto de dentro",
                                    color = DiaryRose, fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = {
                                updateVolume { it.copy(insideImage = null) }
                            }) {
                                Text("voltar pra cor", color = DiaryMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    // a prévia de dentro, tocável pra colar adesivo
                    Box(Modifier.fillMaxWidth().height(300.dp).graphicsLayer { scaleX = editZoom; scaleY = editZoom }) {
                        BinderInsideCover(
                            volume = volume,
                            modifier = Modifier.fillMaxSize(),
                            editing = true,
                            onStickerTap = { fx, fy -> insideStickerTap(fx, fy) },
                            selectedStickerIndex = if (selSurface == "inside") selIndex else null,
                            onStickerSelect = stickerSelect("inside"),
                            onStickerChange = stickerChange("inside"),
                            onStickerDelete = stickerDelete("inside")
                        )
                    }
                    StickerPalette(
                        selectedSticker = selectedSticker,
                        erasing = erasing,
                        importedStickers = data.importedStickers,
                        onSelect = { chosen -> chooseSticker(chosen) },
                        onEraseToggle = { erasing = !erasing },
                        onImport = { pickSticker() },
                        onRemoveImported = { name -> removeImported(name) },
                        hint = "toca dentro da capa pra colar, toca num adesivo pra selecionar" +
                            (if (data.importedStickers.isNotEmpty())
                                " · o × tira o importado da paleta" else "")
                    )
                    // texto do verso da capa: pode tirar de vez
                    Text(
                        if (volume.insideShowText) "tirar o texto de dentro da capa"
                        else "pôr o texto de dentro da capa de volta",
                        color = DiaryRose, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape)
                            .background(Color.White, CircleShape)
                            .border(1.dp, DiaryLine, CircleShape)
                            .clickable {
                                updateVolume { it.copy(insideShowText = !it.insideShowText) }
                            }
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    )
                    }
                }
            }
        } else {

        // abinhas: cards ou adesivos, e o fechar de volta pra capa
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BinderMode.entries.forEach { candidate ->
                    val selected = mode == candidate
                    Text(
                        if (candidate == BinderMode.Cards) "cards 𖹭" else "adesivinhos ✿",
                        color = if (selected) Color.White else DiaryBrown,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape)
                            .background(if (selected) DiaryRose else Color.White, CircleShape)
                            .border(1.dp, DiaryLine, CircleShape)
                            .clickable {
                                mode = candidate
                                pickingSlot = null
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
            Text(
                "fechar ✿",
                color = DiaryBrown,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape)
                    .background(Color.White, CircleShape)
                    .border(1.dp, DiaryLine, CircleShape)
                    .clickable { closeBinder() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }

        if (mode == BinderMode.Stickers) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("zoom", color = DiaryMuted, fontSize = 11.sp)
                listOf("−" to -0.25f, "+" to 0.25f).forEach { (label, delta) ->
                    Text(label, color = DiaryBrown, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(Color.White, CircleShape)
                            .border(1.dp, DiaryLine, CircleShape)
                            .clickable { editZoom = (editZoom + delta).coerceIn(0.75f, 2.5f) }
                            .padding(horizontal = 12.dp, vertical = 5.dp))
                }
                Text("${(editZoom * 100).roundToInt()}%", color = DiaryMuted, fontSize = 11.sp)
                if (editZoom != 1f) Text("voltar", color = DiaryRose, fontSize = 11.sp,
                    modifier = Modifier.clickable { editZoom = 1f }.padding(6.dp))
            }
            selectedStickerItem()?.let { item ->
                        StickerEditMenu(
                            sticker = item,
                            replacing = replacingSticker,
                            onFront = { moveSelectedLayer(1) },
                            onBack = { moveSelectedLayer(-1) },
                            onShadow = { editSelected { it.copy(shadow = !it.shadow) } },
                            onBorder = { editSelected { it.copy(border = !it.border) } },
                            onFlip = { editSelected { it.copy(flipped = !it.flipped) } },
                            onReplace = {
                                if (!item.locked) replacingSticker = !replacingSticker
                            },
                            onLock = {
                                editSelected(allowLocked = true) {
                                    it.copy(locked = !it.locked)
                                }
                                replacingSticker = false
                            },
                            onDone = {
                                selSurface = null; selIndex = null
                                replacingSticker = false
                            }
                        )
                    }
            StickerPalette(
                selectedSticker = selectedSticker,
                erasing = erasing,
                importedStickers = data.importedStickers,
                onSelect = { chosen -> chooseSticker(chosen) },
                onEraseToggle = { erasing = !erasing },
                onImport = { pickSticker() },
                onRemoveImported = { name -> removeImported(name) },
                hint = (if (showingInside) "toca dentro da capa pra colar, toca num adesivo pra tirar"
                    else "toca na página pra colar, toca num adesivo pra tirar") +
                    (if (data.importedStickers.isNotEmpty())
                        " · o × tira o importado da paleta" else "")
            )
        }

        if (showingInside) {
            // dentro da capa: primeira vista ao abrir, decorável
            // no modo adesivinhos, com o chaveirinho pendurado
            // na lombada do ladinho, igual no binder fechado
            Box(Modifier.fillMaxWidth().aspectRatio(0.79f).graphicsLayer { val z = if (mode == BinderMode.Stickers) editZoom else 1f; scaleX = z; scaleY = z }) {
                BinderInsideCover(
                    volume = volume,
                    modifier = Modifier.fillMaxSize(),
                    editing = mode == BinderMode.Stickers,
                    onStickerTap = { fx, fy -> insideStickerTap(fx, fy) },
                    selectedStickerIndex = if (selSurface == "inside") selIndex else null,
                    onStickerSelect = stickerSelect("inside"),
                    onStickerChange = stickerChange("inside"),
                    onStickerDelete = stickerDelete("inside")
                )
                volume.keychain?.let { charm ->
                    BinderKeychain(
                        charm = charm,
                        modifier = Modifier.align(Alignment.TopStart)
                            .offset(x = (-22).dp, y = 2.dp)
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DiaryArrow("‹") { closeBinder() }
                Text(
                    "verso da capa 𖹭 a página 1 vem depois",
                    color = DiaryBrown, fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                DiaryArrow("›") {
                    showingInside = false
                    pageIndex = 0
                    pickingSlot = null
                }
            }
        } else {

        // a página em si, com o chaveirinho na lombada do ladinho
        Box {
        val pageShape = RoundedCornerShape(22.dp)
        val backgroundBitmap = rememberImportedBitmap(page.backgroundImage)
        Box(
            Modifier.fillMaxWidth().graphicsLayer {
                val z = if (mode == BinderMode.Stickers) editZoom else 1f
                scaleX = z; scaleY = z
                // a viradinha 3D da página, a partir da lombada
                rotationY = pageFlip.value
                rotationX = -2.5f * abs(pageFlip.value) / 62f
                transformOrigin = TransformOrigin(0f, 0.5f)
                cameraDistance = 8.5f * density.density
                alpha = 1f - abs(pageFlip.value) / 62f * 0.25f
            }.clip(pageShape).pageBackground(page.background)
                .border(1.dp, DiaryLine, pageShape)
                .onSizeChanged { pageSize = it }
        ) {
            // a foto dela como fundo, com um véuzinho clarinho por cima
            // pra os cards continuarem legíveis
            if (backgroundBitmap != null) {
                Image(
                    bitmap = backgroundBitmap,
                    contentDescription = "fundo da página",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    Modifier.matchParentSize()
                        .background(Color.White.copy(alpha = 0.55f))
                )
            }
            if (page.isDivider) {
                // divisória: folha de seção com abinha lateral,
                // sem bolsinhos; fundo/adesivos/texto editáveis
                Box(Modifier.fillMaxWidth().aspectRatio(0.79f)) {
                    Column(
                        Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("🍓", color = DiaryRose, fontSize = 30.sp)
                        Text(page.dividerGroup, color = DiaryBrown, fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        if (page.dividerTitle.isNotBlank()) Text(page.dividerTitle,
                            color = DiaryMuted, fontSize = 15.sp, textAlign = TextAlign.Center)
                        Text("divisória 𖹭", color = DiaryRose, fontSize = 11.sp)
                    }
                    // abinha da divisória, saindo do ladinho
                    Box(
                        Modifier.align(Alignment.CenterEnd).width(34.dp).height(120.dp)
                            .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                            .background(DiaryRoseSoft)
                            .border(1.dp, DiaryRose, RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(page.dividerGroup.take(8), color = DiaryBrown, fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.width(110.dp).graphicsLayer { rotationZ = 90f },
                            textAlign = TextAlign.Center)
                    }
                }
            } else Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 14.dp, top = 16.dp, bottom = 16.dp)) {
                BinderRings(Modifier.padding(top = 26.dp))
                Column(
                    Modifier.weight(1f).padding(start = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    page.slots.chunked(3).forEachIndexed { rowIndex, rowSlots ->
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            rowSlots.forEachIndexed { colIndex, cardId ->
                                val slot = rowIndex * 3 + colIndex
                                Box(Modifier.weight(1f)) {
                                    BinderPocket(
                                        entry = cardId?.let { id ->
                                            photocardCatalog.firstOrNull { it.id == id }
                                        },
                                        picking = pickingSlot == slot,
                                        onClick = {
                                            if (mode == BinderMode.Cards) {
                                                pickingSlot = if (pickingSlot == slot) null else slot
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (mode == BinderMode.Stickers) {
                Box(
                    Modifier.fillMaxSize().pointerInput(safeVolume, safeIndex, erasing, selectedSticker, pages) {
                        detectTapGestures { offset ->
                            val fx = if (size.width > 0) offset.x / size.width else 0.5f
                            val fy = if (size.height > 0) offset.y / size.height else 0.5f
                            stickerTap("page", fx.coerceIn(0.03f, 0.97f), fy.coerceIn(0.03f, 0.97f))
                        }
                    }
                )
            }

            // os adesivinhos colados, por cima de tudo e arrastáveis
            page.stickers.forEachIndexed { i, sticker ->
                PlacedSticker(sticker, pageSize,
                    selected = selSurface == "page" && selIndex == i,
                    editing = mode == BinderMode.Stickers,
                    onSelect = { stickerSelect("page")(i) },
                    onChange = { stickerChange("page")(i, it) },
                    onDelete = { stickerDelete("page")(i) })
            }
        }

        volume.keychain?.let { charm ->
            BinderKeychain(
                charm = charm,
                modifier = Modifier.align(Alignment.TopStart)
                    .offset(x = (-22).dp, y = 2.dp)
            )
        }
        }

        // virar a página, fundinho e página nova
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DiaryArrow("‹") {
                when {
                    safeIndex > 0 -> {
                        pageFlipDirection = -1
                        pageIndex = safeIndex - 1
                        pickingSlot = null
                    }
                    // primeira página pra trás: dentro da capa
                    else -> {
                        showingInside = true
                        pickingSlot = null
                    }
                }
            }
            Text(
                if (page.isDivider) "divisória ${page.dividerGroup} · ${safeIndex + 1} de ${pages.size}" else "binder ${safeVolume + 1} · página ${safeIndex + 1} de ${pages.size}",
                color = DiaryBrown, fontSize = 13.sp, fontWeight = FontWeight.Medium
            )
            DiaryArrow("›") {
                when {
                    safeIndex < pages.lastIndex -> {
                        pageFlipDirection = 1
                        pageIndex = safeIndex + 1
                        pickingSlot = null
                    }
                    // acabou esse volume: capa do próximo
                    safeVolume < volumes.lastIndex -> switchVolume(safeVolume + 1)
                }
            }
        }

        // navegação pelas divisórias (ILLIT, KiiiKiii, pippp...)
        val dividerPages = pages.withIndex().filter { it.value.isDivider }
        if (dividerPages.isNotEmpty()) Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            dividerPages.forEach { (index, divider) ->
                val selected = index == safeIndex
                Text("✿ ${divider.dividerGroup}",
                    color = if (selected) Color.White else DiaryMuted,
                    fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(CircleShape)
                        .background(if (selected) DiaryRose else Color.White, CircleShape)
                        .border(1.dp, DiaryLine, CircleShape)
                        .clickable {
                            pageFlipDirection = if (index > safeIndex) 1 else -1
                            pageIndex = index; pickingSlot = null
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
        if (page.isDivider) DiaryCard {
            Text("personalizar a divisória ✿", color = DiaryBrown, fontSize = 14.sp,
                fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("ILLIT", "KiiiKiii", "pippp", "outra").forEach { group ->
                    val selected = page.dividerGroup == group
                    Text(group, color = if (selected) Color.White else DiaryMuted,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(CircleShape)
                            .background(if (selected) DiaryRose else Color.White, CircleShape)
                            .border(1.dp, DiaryLine, CircleShape)
                            .clickable { updatePage { it.copy(dividerGroup = group) } }
                            .padding(horizontal = 13.dp, vertical = 8.dp))
                }
            }
            OutlinedTextField(
                value = page.dividerTitle,
                onValueChange = { text -> updatePage { it.copy(dividerTitle = text.take(40)) } },
                placeholder = { Text("textinho da divisória (se quiser)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Text("fundo cor/xadrez/foto e adesivos: usa os fundinhos aqui embaixo e a aba adesivinhos ✿ (com zoom, girar, espelhar e caixinha de seleção)",
                color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        BackgroundPickerGrid(
            selected = page.background,
            imageName = page.backgroundImage,
            onPickColor = { index ->
                updatePage { it.copy(background = index, backgroundImage = null) }
            },
            onPickPhoto = { pickBackground() }
        )
        if (page.backgroundImage != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { pickBackground() }) {
                    Text("trocar a foto do fundo", color = DiaryRose, fontSize = 12.sp)
                }
                TextButton(onClick = {
                    updatePage { it.copy(backgroundImage = null) }
                }) { Text("voltar pra cor", color = DiaryMuted, fontSize = 12.sp) }
            }
        }

        if (pages.size >= MAX_PAGES_PER_VOLUME) {
            Text(
                "esse binder encheu as $MAX_PAGES_PER_VOLUME páginas 𖹭 " +
                    "a próxima página começa um binder novo",
                color = DiaryMuted, fontSize = 11.sp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                if (pages.size < MAX_PAGES_PER_VOLUME) {
                    updateVolume { it.copy(pages = it.pages + BinderPage()) }
                    pageIndex = pages.size
                } else {
                    // encheu: a página nova já nasce no próximo volume,
                    // aberto nela, sem perder nada do que veio antes
                    val updated = data.copy(volumes = volumes + BinderVolume())
                    persist(updated)
                    volumeIndex = updated.volumes.lastIndex
                    pageIndex = 0
                    editingCover = false
                    coverOpen = true
                    showingInside = false
                    scope.launch { coverProgress.snapTo(1f) }
                }
                pickingSlot = null
            }) { Text("+ página nova", color = DiaryRose, fontSize = 12.sp) }
            TextButton(onClick = {
                if (pages.size < MAX_PAGES_PER_VOLUME) {
                    val divider = BinderPage(isDivider = true, dividerGroup = "KiiiKiii")
                    updateVolume { current ->
                        current.copy(pages = current.pages.toMutableList()
                            .apply { add(safeIndex + 1, divider) })
                    }
                    pageIndex = safeIndex + 1
                    pickingSlot = null
                }
            }) { Text("+ divisória ✧", color = DiaryRose, fontSize = 12.sp) }
            if (pages.size > 1) {
                TextButton(onClick = {
                    updateVolume { current ->
                        current.copy(
                            pages = current.pages.filterIndexed { i, _ -> i != safeIndex }
                        )
                    }
                    pageIndex = (safeIndex - 1).coerceAtLeast(0)
                    pickingSlot = null
                }) { Text("apagar esta página", color = DiaryMuted, fontSize = 12.sp) }
            }
        }

        // escolher o card do bolsinho tocado
        val slot = pickingSlot
        if (mode == BinderMode.Cards && slot != null) {
            val currentId = page.slots.getOrNull(slot)
            val ownedAll = sortedPhotocards(
                photocardCatalog.filter { (collection[it.id] ?: 0) > 0 },
                collection,
                data.sort
            )
            val owned = ownedAll.filter { entry ->
                val free = (collection[entry.id] ?: 0) - placedCount(entry.id, exceptSlot = slot)
                when (cardFilter) {
                    "livres" -> free > 0
                    "todas" -> true
                    else -> entry.albumEra == cardFilter
                }
            }
            DiaryCard {
                Text(
                    if (currentId == null) "bolsinho ${slot + 1}: qual card vai aqui? 𖹭"
                    else "bolsinho ${slot + 1}: trocar o card?",
                    color = DiaryBrown, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Text("toca num card pra pôr · cinzinha = todas já estão no binder",
                    color = DiaryMuted, fontSize = 11.sp)
                // filtros clarinhos: livres primeiro, depois por era
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    (listOf("livres", "todas") +
                        ownedAll.map { it.albumEra }.distinct()).forEach { filter ->
                        val selected = cardFilter == filter
                        Text(filter, color = if (selected) Color.White else DiaryMuted,
                            fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(CircleShape)
                                .background(if (selected) DiaryRose else Color.White, CircleShape)
                                .border(1.dp, DiaryLine, CircleShape)
                                .clickable { cardFilter = filter }
                                .padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
                CardSortChips(sort = data.sort) { chosen ->
                    persist(data.copy(sort = chosen), keepStoredSort = false)
                }
                if (owned.isEmpty()) {
                    Text(
                        if (ownedAll.isEmpty())
                            "ainda sem cards por aqui… bate uma metinha e abre um pacotinho ✿"
                        else "nenhum card nesse filtro… toca em \"todas\" pra ver tudo 𖹭",
                        color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                    )
                } else {
                    owned.chunked(4).forEach { rowEntries ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowEntries.forEach { entry ->
                                val available = ((collection[entry.id] ?: 0) -
                                    placedCount(entry.id, exceptSlot = slot)).coerceAtLeast(0)
                                Box(Modifier.weight(1f)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        BinderPocket(
                                            entry = entry,
                                            picking = entry.id == currentId,
                                            dimmed = available == 0,
                                            onClick = {
                                                if (available > 0) {
                                                    updatePage { p ->
                                                        p.copy(
                                                            slots = p.slots.mapIndexed { s, id ->
                                                                if (s == slot) entry.id else id
                                                            }
                                                        )
                                                    }
                                                    pickingSlot = null
                                                }
                                            }
                                        )
                                        Text(
                                            if (available > 0) "×$available livre${if (available == 1) "" else "s"}"
                                            else "todas no binder",
                                            color = DiaryMuted, fontSize = 9.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowEntries.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (currentId != null) {
                        TextButton(onClick = {
                            updatePage { p ->
                                p.copy(
                                    slots = p.slots.mapIndexed { s, id ->
                                        if (s == slot) null else id
                                    }
                                )
                            }
                            pickingSlot = null
                        }) { Text("tirar do bolsinho", color = DiaryRose, fontSize = 12.sp) }
                    }
                    TextButton(onClick = { pickingSlot = null }) {
                        Text("deixa quieto", color = DiaryMuted, fontSize = 12.sp)
                    }
                }
            }
        }
        }
        }
    }
}

/** um bolsinho: vazio esperando, ou com a foto do card dentro. */
@Composable
private fun BinderPocket(
    entry: PhotocardCatalogEntry?,
    picking: Boolean = false,
    dimmed: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val photo = entry?.let { rememberPhotocardPhoto(it) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape)
            .background(Color.White.copy(alpha = if (entry == null) 0.55f else 1f), shape)
            .border(
                if (picking) 2.5.dp else 1.5.dp,
                if (picking) DiaryRose else DiaryLine,
                shape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        when {
            entry == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("𖹭", color = DiaryRose.copy(alpha = 0.5f), fontSize = 22.sp)
                Text("bolsinho", color = DiaryMuted.copy(alpha = 0.7f), fontSize = 9.sp)
            }
            photo != null -> {
                Image(
                    bitmap = photo,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    alpha = if (dimmed) 0.35f else 1f,
                    modifier = Modifier.fillMaxSize()
                )
                Text(
                    entry.member.displayName,
                    color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                        .background(DiaryBrown.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EmojiText(entry.member.motif, fontSize = 26.sp)
                Text(
                    entry.member.displayName,
                    color = DiaryBrown, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
