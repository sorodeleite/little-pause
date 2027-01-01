package com.littlepause

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/*
 * as metas e os pacotinhos de photocard.
 * tudo mora no mesmo cantinho de sempre (SharedPreferences com json),
 * sem conta, sem servidor e sem dependência nova.
 */

/**
 * o nível da metinha, escolhido por ela (ou pela Muse no link).
 * a dificuldade muda a qualidade do pacotinho: meta fácil rende
 * pacotinho mais simples, meta difícil rende pacotinho caprichado.
 * os pesos são por carta, na ordem comum/especial/raro/super
 * raro/lendário, somando 1000 — ou seja, fácil é 70%/19%/7%/3%/1%,
 * média é 62%/22%/10%/4,5%/1,5% (como sempre foi) e difícil é
 * 46%/28%/15%/7,5%/3,5%. a garantia de pelo menos um especial ou
 * melhor por pacotinho continua valendo nos três níveis.
 */
internal enum class GoalDifficulty(
    val id: String,
    val label: String,
    val rarityWeights: List<Int>
) {
    Facil("facil", "fácil", listOf(700, 190, 70, 30, 10)),
    Media("media", "média", listOf(620, 220, 100, 45, 15)),
    Dificil("dificil", "difícil", listOf(460, 280, 150, 75, 35));

    /** o nomezinho do pacotinho que essa dificuldade rende. */
    val packLabel: String
        get() = when (this) {
            Facil -> "pacotinho simplesinho"
            Media -> "pacotinho"
            Dificil -> "pacotinho caprichado"
        }

    val packLabelPlural: String
        get() = when (this) {
            Facil -> "pacotinhos simplesinhos"
            Media -> "pacotinhos"
            Dificil -> "pacotinhos caprichados"
        }
}

/** aceita facil/media/dificil (com ou sem acento) vindo do link. */
internal fun parseGoalDifficulty(raw: String?): GoalDifficulty? =
    when (raw?.trim()?.lowercase()) {
        "facil", "fácil", "easy" -> GoalDifficulty.Facil
        "media", "média", "medio", "médio", "normal" -> GoalDifficulty.Media
        "dificil", "difícil", "hard" -> GoalDifficulty.Dificil
        else -> null
    }

internal data class LittleGoal(
    val id: Long,
    val title: String,
    val done: Boolean = false,
    val doneAt: Long = 0L,
    val difficulty: GoalDifficulty = GoalDifficulty.Media
)

private const val GOALS_KEY = "little_goals_json"
private const val PACKS_KEY = "photocard_packs_pending"
private const val PACK_QUEUE_KEY = "photocard_packs_queue_json"
private const val COLLECTION_KEY = "photocard_collection_json"
private const val WISHLIST_KEY = "photocard_wishlist_json"

internal fun loadGoals(prefs: SharedPreferences): List<LittleGoal> {
    val json = runCatching { JSONArray(prefs.getString(GOALS_KEY, "[]")) }.getOrNull() ?: JSONArray()
    return (0 until json.length()).mapNotNull { index ->
        val item = json.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("title").trim()
        if (title.isEmpty()) return@mapNotNull null
        LittleGoal(
            id = item.optLong("id"),
            title = title,
            done = item.optBoolean("done", false),
            doneAt = item.optLong("doneAt", 0L),
            // metinha de antes da dificuldade nasce média, sem drama
            difficulty = parseGoalDifficulty(item.optString("difficulty"))
                ?: GoalDifficulty.Media
        )
    }
}

internal fun saveGoals(prefs: SharedPreferences, goals: List<LittleGoal>) {
    val json = JSONArray()
    goals.forEach { goal ->
        json.put(
            JSONObject()
                .put("id", goal.id)
                .put("title", goal.title)
                .put("done", goal.done)
                .put("doneAt", goal.doneAt)
                .put("difficulty", goal.difficulty.id)
        )
    }
    prefs.edit().putString(GOALS_KEY, json.toString()).apply()
}

/*
 * a regra das metinhas num lugar só: o botão da tela e os links
 * littlepause://meta passam por aqui, então pacotinho só nasce
 * quando uma meta aberta vira batida — nunca duas vezes.
 */

internal enum class GoalLinkOutcome {
    Added, AlreadyOpen, Completed, AlreadyDone, NotFound, MissingTitle, Opened
}

private fun sameTitle(a: String, b: String): Boolean =
    a.trim().equals(b.trim(), ignoreCase = true)

internal fun addGoal(
    prefs: SharedPreferences,
    title: String,
    dedupeOpen: Boolean = false,
    difficulty: GoalDifficulty = GoalDifficulty.Media,
    difficultySpecified: Boolean = false
): Pair<List<LittleGoal>, Boolean> {
    val clean = title.trim()
    val goals = loadGoals(prefs)
    if (clean.isEmpty()) return goals to false
    val existing = goals.firstOrNull { !it.done && sameTitle(it.title, clean) }
    if (dedupeOpen && existing != null) {
        // link repetido não duplica a metinha, mas se ele trouxer a
        // dificuldade, ela vale: a Muse pode corrigir o nível depois
        if (difficultySpecified && existing.difficulty != difficulty) {
            val updated = goals.map {
                if (it.id == existing.id) it.copy(difficulty = difficulty) else it
            }
            saveGoals(prefs, updated)
            return updated to false
        }
        return goals to false
    }
    val nextId = maxOf(System.currentTimeMillis(), (goals.maxOfOrNull { it.id } ?: 0L) + 1)
    val updated = goals + LittleGoal(id = nextId, title = clean, difficulty = difficulty)
    saveGoals(prefs, updated)
    return updated to true
}

internal fun completeGoal(
    prefs: SharedPreferences,
    goalId: Long,
    difficultyOverride: GoalDifficulty? = null
): Pair<List<LittleGoal>, Boolean> {
    val goals = loadGoals(prefs)
    val target = goals.firstOrNull { it.id == goalId } ?: return goals to false
    if (target.done) return goals to false
    val difficulty = difficultyOverride ?: target.difficulty
    val updated = goals.map {
        if (it.id == goalId) {
            it.copy(done = true, doneAt = System.currentTimeMillis(), difficulty = difficulty)
        } else it
    }
    saveGoals(prefs, updated)
    // o pacotinho guarda a qualidade da meta que rendeu ele
    enqueuePendingPack(prefs, difficulty)
    return updated to true
}

/**
 * aplica um link littlepause://meta e conta o que aconteceu.
 * o link pode trazer &dificuldade=facil|media|dificil: no adicionar
 * ela nasce com o nível (e link repetido corrige o nível da que já
 * existe); no bater, o nível do link vale pro pacotinho daquela meta.
 */
internal fun applyGoalLink(
    prefs: SharedPreferences,
    action: String?,
    title: String?,
    difficulty: GoalDifficulty? = null
): GoalLinkOutcome {
    val clean = title?.trim().orEmpty()
    return when (action?.trim()?.lowercase()) {
        "abrir" -> GoalLinkOutcome.Opened
        "adicionar" -> {
            if (clean.isEmpty()) GoalLinkOutcome.MissingTitle
            else if (
                addGoal(
                    prefs, clean, dedupeOpen = true,
                    difficulty = difficulty ?: GoalDifficulty.Media,
                    difficultySpecified = difficulty != null
                ).second
            ) GoalLinkOutcome.Added
            else GoalLinkOutcome.AlreadyOpen
        }
        "bater" -> {
            if (clean.isEmpty()) {
                GoalLinkOutcome.MissingTitle
            } else {
                val goals = loadGoals(prefs)
                val open = goals.firstOrNull { !it.done && sameTitle(it.title, clean) }
                when {
                    open != null ->
                        if (completeGoal(prefs, open.id, difficulty).second) {
                            GoalLinkOutcome.Completed
                        } else GoalLinkOutcome.AlreadyDone
                    goals.any { it.done && sameTitle(it.title, clean) } ->
                        GoalLinkOutcome.AlreadyDone
                    else -> GoalLinkOutcome.NotFound
                }
            }
        }
        else -> GoalLinkOutcome.Opened
    }
}

/*
 * os pacotinhos esperando formam uma filinha, cada um com a
 * qualidade da meta que rendeu ele (fácil/média/difícil), e abrem
 * na ordem em que nasceram. pacotinho de antes dessa filinha era só
 * uma contagem: ele entra na fila como média, sem se perder.
 */
internal fun loadPendingPackQueue(prefs: SharedPreferences): List<GoalDifficulty> {
    val raw = prefs.getString(PACK_QUEUE_KEY, null)
    if (raw != null) {
        val json = runCatching { JSONArray(raw) }.getOrNull()
        if (json != null) {
            return (0 until json.length()).map {
                parseGoalDifficulty(json.optString(it)) ?: GoalDifficulty.Media
            }
        }
    }
    return List(prefs.getInt(PACKS_KEY, 0).coerceAtLeast(0)) { GoalDifficulty.Media }
}

internal fun savePendingPackQueue(prefs: SharedPreferences, queue: List<GoalDifficulty>) {
    val json = JSONArray()
    queue.forEach { json.put(it.id) }
    prefs.edit()
        .putString(PACK_QUEUE_KEY, json.toString())
        .putInt(PACKS_KEY, queue.size)
        .apply()
}

internal fun enqueuePendingPack(prefs: SharedPreferences, difficulty: GoalDifficulty) {
    savePendingPackQueue(prefs, loadPendingPackQueue(prefs) + difficulty)
}

/** tira o próximo pacotinho da fila e conta a qualidade dele. */
internal fun consumeNextPendingPack(prefs: SharedPreferences): GoalDifficulty? {
    val queue = loadPendingPackQueue(prefs)
    if (queue.isEmpty()) return null
    savePendingPackQueue(prefs, queue.drop(1))
    return queue.first()
}

internal fun loadPendingPacks(prefs: SharedPreferences): Int =
    loadPendingPackQueue(prefs).size

internal fun savePendingPacks(prefs: SharedPreferences, packs: Int) {
    val queue = loadPendingPackQueue(prefs)
    val target = packs.coerceAtLeast(0)
    savePendingPackQueue(
        prefs,
        if (queue.size >= target) queue.take(target)
        else queue + List(target - queue.size) { GoalDifficulty.Media }
    )
}

/*
 * o catálogo de photocards, com foto de verdade de cada card
 * (assets/photocards/<id>.jpg, com o gêmeo .jpg.b64 em texto).
 * são conjuntos completos das três eras — super real me, i'll like
 * you e bomb — e a raridade nasce da origem, igual no mundo real:
 * inclusão de álbum é o card que todo mundo tem; lucky draw, fansign
 * e evento limitado são os que fazem a mão tremer.
 */

internal enum class PhotocardRarity(val label: String, val weight: Int) {
    Comum("comum", 620),
    Especial("especial", 220),
    Raro("raro", 100),
    SuperRaro("super raro", 45),
    Lendario("lendário ✧", 15)
}

internal enum class PhotocardOrigin(val label: String, val rarity: PhotocardRarity) {
    Album("inclusão de álbum", PhotocardRarity.Comum),
    Weverse("weverse", PhotocardRarity.Especial),
    Gllit("gllit", PhotocardRarity.Especial),
    Merch("merch", PhotocardRarity.Especial),
    PobLoja("pob de loja", PhotocardRarity.Raro),
    LuckyDraw("lucky draw", PhotocardRarity.SuperRaro),
    Fansign("fansign", PhotocardRarity.SuperRaro),
    Evento("evento", PhotocardRarity.SuperRaro),
    EventoLimitado("evento limitado", PhotocardRarity.Lendario),
    Aniversario("aniversário", PhotocardRarity.Lendario)
}

/**
 * as meninas. a cor e o motivo desenham o card no app enquanto não tem foto.
 * a wonhee e a moka são as favoritas, então aparecem um pouquinho menos:
 * o peso menor deixa as duas mais difíceis de completar no binder.
 */
internal enum class PhotocardMember(
    val id: String,
    val displayName: String,
    val motif: String,
    val colorHex: Long,
    val accentHex: Long,
    val weight: Int
) {
    Yunah("yunah", "yunah", "🍓", 0xFFF7D774, 0xFFE94F5E, 24),
    Minju("minju", "minju", "🎀", 0xFF8FC7E8, 0xFFF27CA7, 24),
    Moka("moka", "moka", "🌙", 0xFFC9B8E8, 0xFF4A3F7A, 14),
    Wonhee("wonhee", "wonhee", "𖹭", 0xFFF27CA7, 0xFFE94F8A, 14),
    Iroha("iroha", "iroha", "🍒", 0xFF9ADBCB, 0xFFE94F5E, 24)
}

/** a fichinha de um card do catálogo. a raridade vem da origem, sempre. */
internal data class PhotocardCatalogEntry(
    val id: String,
    val member: PhotocardMember,
    val albumEra: String,
    val origin: PhotocardOrigin
) {
    val rarity: PhotocardRarity get() = origin.rarity
    val title: String get() = "${member.displayName} · $albumEra"
    val imageAsset: String get() = "photocards/$id.jpg"

    /** o verso oficial da era, pra carta virada mostrar o fundo de verdade. */
    val backAsset: String
        get() = when (albumEra) {
            "super real me" -> "photocards/backs/super-real-me.jpg"
            "i'll like you" -> "photocards/backs/ill-like-you.jpg"
            else -> "photocards/backs/bomb.jpg"
        }
}

internal val photocardCatalog: List<PhotocardCatalogEntry> = buildList {
    // cada conjunto completo das três eras, com foto de verdade em
    // assets/photocards/<id>.jpg (e o .jpg.b64 gêmeo, pra subir como texto)
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-1-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-1b-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-1c-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-2-${member.id}", member, "i'll like you", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-3-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-3b-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("album-3c-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("weverse-1-${member.id}", member, "super real me", PhotocardOrigin.Weverse))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("weverse-${member.id}", member, "bomb", PhotocardOrigin.Weverse))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("weverse-3b-${member.id}", member, "bomb", PhotocardOrigin.Weverse))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("gllit-${member.id}", member, "bomb", PhotocardOrigin.Gllit))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("merch-${member.id}", member, "bomb", PhotocardOrigin.Merch))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("pob-1-${member.id}", member, "super real me", PhotocardOrigin.PobLoja))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("pob-2-${member.id}", member, "i'll like you", PhotocardOrigin.PobLoja))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("pob-${member.id}", member, "bomb", PhotocardOrigin.PobLoja))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("lucky-2-${member.id}", member, "i'll like you", PhotocardOrigin.LuckyDraw))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("lucky-${member.id}", member, "bomb", PhotocardOrigin.LuckyDraw))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("lucky-3b-${member.id}", member, "bomb", PhotocardOrigin.LuckyDraw))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("fansign-1-${member.id}", member, "super real me", PhotocardOrigin.Fansign))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("fansign-${member.id}", member, "i'll like you", PhotocardOrigin.Fansign))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("evento-${member.id}", member, "super real me", PhotocardOrigin.Evento))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("evento-3-${member.id}", member, "bomb", PhotocardOrigin.Evento))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("limitado-${member.id}", member, "bomb", PhotocardOrigin.EventoLimitado))
    }
    PhotocardMember.entries.forEach { member ->
        add(PhotocardCatalogEntry("aniversario-${member.id}", member, "bomb", PhotocardOrigin.Aniversario))
    }
}

internal data class Photocard(val entry: PhotocardCatalogEntry) {
    val member: PhotocardMember get() = entry.member
    val rarity: PhotocardRarity get() = entry.rarity
}

private fun drawRarity(
    random: Random,
    difficulty: GoalDifficulty,
    atLeastEspecial: Boolean = false
): PhotocardRarity {
    val options = PhotocardRarity.entries.filter {
        !atLeastEspecial || it != PhotocardRarity.Comum
    }
    var roll = random.nextInt(options.sumOf { difficulty.rarityWeights[it.ordinal] })
    return options.first { candidate ->
        roll -= difficulty.rarityWeights[candidate.ordinal]
        roll < 0
    }
}

/*
 * a wishlist dela: os cards marcados saem mais difíceis de propósito,
 * com 40% do peso normal dentro da raridade deles (menos da metade),
 * pra dar gosto quando vierem. é peso relativo: se ela marcar o
 * catálogo inteiro, todo mundo fica igualmente difícil e o sorteio
 * volta a ser o de sempre.
 */
internal const val WISHLIST_WEIGHT_PERCENT = 40

private fun drawEntry(
    random: Random,
    rarity: PhotocardRarity,
    wishlist: Set<String>
): PhotocardCatalogEntry {
    val options = photocardCatalog.filter { it.rarity == rarity }
    fun weightOf(entry: PhotocardCatalogEntry): Int =
        entry.member.weight * if (entry.id in wishlist) WISHLIST_WEIGHT_PERCENT else 100
    var roll = random.nextInt(options.sumOf { weightOf(it) })
    return options.first { candidate ->
        roll -= weightOf(candidate)
        roll < 0
    }
}

/**
 * abre um pacotinho: 5 cards sorteados pela raridade, repetido pode vir
 * (e conta no binder). a dificuldade da meta muda os pesos de raridade
 * e a wishlist deixa os cards marcados mais difíceis dentro da
 * raridade deles. garantia suave: pelo menos um card especial ou
 * melhor em todo pacotinho, para nunca ser só comum atrás de comum.
 */
internal fun drawPhotocardPack(
    difficulty: GoalDifficulty = GoalDifficulty.Media,
    wishlist: Set<String> = emptySet(),
    random: Random = Random.Default
): List<Photocard> {
    val rarities = MutableList(5) { drawRarity(random, difficulty) }
    if (rarities.all { it == PhotocardRarity.Comum }) {
        rarities[rarities.lastIndex] =
            drawRarity(random, difficulty, atLeastEspecial = true)
    }
    return rarities.map { rarity -> Photocard(drawEntry(random, rarity, wishlist)) }
}

/** a wishlist é um conjuntinho de ids do catálogo, guardado local. */
internal fun loadWishlist(prefs: SharedPreferences): Set<String> {
    val json = runCatching { JSONArray(prefs.getString(WISHLIST_KEY, "[]")) }
        .getOrNull() ?: JSONArray()
    val known = photocardCatalog.mapTo(mutableSetOf()) { it.id }
    return (0 until json.length())
        .mapNotNull { json.optString(it).takeIf { id -> id in known } }
        .toSet()
}

internal fun saveWishlist(prefs: SharedPreferences, wishlist: Set<String>) {
    val json = JSONArray()
    wishlist.sorted().forEach { json.put(it) }
    prefs.edit().putString(WISHLIST_KEY, json.toString()).apply()
}

internal fun toggleWishlist(
    prefs: SharedPreferences,
    cardId: String
): Set<String> {
    val current = loadWishlist(prefs)
    val updated = if (cardId in current) current - cardId else current + cardId
    saveWishlist(prefs, updated)
    return updated
}

/** a coleção é um mapinha de "id do card no catálogo" para quantos você tem. */
internal fun loadCollection(prefs: SharedPreferences): Map<String, Int> {
    val json = runCatching { JSONObject(prefs.getString(COLLECTION_KEY, "{}") ?: "{}") }
        .getOrNull() ?: JSONObject()
    return photocardCatalog.associate { entry ->
        entry.id to json.optInt(entry.id, 0).coerceAtLeast(0)
    }
}

internal fun saveCollection(prefs: SharedPreferences, collection: Map<String, Int>) {
    val json = JSONObject()
    collection.forEach { (id, count) -> json.put(id, count.coerceAtLeast(0)) }
    prefs.edit().putString(COLLECTION_KEY, json.toString()).apply()
}
