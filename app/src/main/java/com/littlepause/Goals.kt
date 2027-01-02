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

/** uma etapinha da meta: "cômoda", depois "estante"... */
internal data class GoalStep(
    val title: String,
    val done: Boolean = false
)

internal data class LittleGoal(
    val id: Long,
    val title: String,
    val done: Boolean = false,
    val doneAt: Long = 0L,
    val difficulty: GoalDifficulty = GoalDifficulty.Media,
    /** checklist de etapinhas, na ordem dela; vazio = meta simples. */
    val steps: List<GoalStep> = emptyList()
)

/**
 * a recompensa escala com as etapinhas, regra clarinha pra ela:
 * - até 2 etapinhas: 1 pacotinho da dificuldade da meta
 * - 3 ou 4 etapinhas: o pacotinho sobe um nível
 *   (fácil vira média, média vira difícil, difícil continua)
 * - 5 a 7 etapinhas: sobe um nível + 1 pacotinho simplesinho extra
 * - 8 ou mais: 2 pacotinhos caprichados
 */
internal fun stepReward(
    difficulty: GoalDifficulty,
    stepCount: Int
): List<GoalDifficulty> {
    val upgraded = when (difficulty) {
        GoalDifficulty.Facil -> GoalDifficulty.Media
        GoalDifficulty.Media, GoalDifficulty.Dificil -> GoalDifficulty.Dificil
    }
    return when {
        stepCount <= 2 -> listOf(difficulty)
        stepCount <= 4 -> listOf(upgraded)
        stepCount <= 7 -> listOf(upgraded, GoalDifficulty.Facil)
        else -> listOf(GoalDifficulty.Dificil, GoalDifficulty.Dificil)
    }
}

/** "1 pacotinho caprichado + 1 pacotinho simplesinho" pra mostrar na tela. */
internal fun stepRewardLabel(difficulty: GoalDifficulty, stepCount: Int): String =
    stepReward(difficulty, stepCount)
        .groupingBy { it }.eachCount().entries
        .joinToString(" + ") { (level, count) ->
            "$count " + if (count == 1) level.packLabel else level.packLabelPlural
        }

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
        val stepArray = item.optJSONArray("steps") ?: JSONArray()
        LittleGoal(
            id = item.optLong("id"),
            title = title,
            done = item.optBoolean("done", false),
            doneAt = item.optLong("doneAt", 0L),
            steps = (0 until stepArray.length()).mapNotNull { stepIndex ->
                val step = stepArray.optJSONObject(stepIndex)
                    ?: return@mapNotNull null
                val stepTitle = step.optString("title").trim()
                if (stepTitle.isEmpty()) null
                else GoalStep(stepTitle, step.optBoolean("done", false))
            },
            // metinha de antes da dificuldade nasce média, sem drama
            difficulty = parseGoalDifficulty(item.optString("difficulty"))
                ?: GoalDifficulty.Media
        )
    }
}

internal fun saveGoals(prefs: SharedPreferences, goals: List<LittleGoal>) {
    val json = JSONArray()
    goals.forEach { goal ->
        val stepArray = JSONArray()
        goal.steps.forEach { step ->
            stepArray.put(
                JSONObject().put("title", step.title).put("done", step.done)
            )
        }
        json.put(
            JSONObject()
                .put("id", goal.id)
                .put("title", goal.title)
                .put("done", goal.done)
                .put("doneAt", goal.doneAt)
                .put("difficulty", goal.difficulty.id)
                .put("steps", stepArray)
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
    difficultySpecified: Boolean = false,
    steps: List<String> = emptyList()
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
    val updated = goals + LittleGoal(
        id = nextId, title = clean, difficulty = difficulty,
        steps = steps.map { it.trim() }.filter { it.isNotEmpty() }
            .map { GoalStep(it) }
    )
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
    // o pacotinho guarda a qualidade da meta que rendeu ele; meta
    // com etapinhas rende mais, pela regra do stepReward
    stepReward(difficulty, target.steps.size).forEach { level ->
        enqueuePendingPack(prefs, level)
    }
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
 * são conjuntos das seis eras — super real me, i'll like you,
 * bomb, not cute anymore, mamihlapinatapai e break even — e a
 * raridade nasce da
 * origem, igual no mundo real:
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
 * as meninas do illit e do kiiikiii. a cor e o motivo desenham o card
 * no app enquanto não tem foto. a wonhee e a moka são as favoritas,
 * então aparecem um pouquinho menos: o peso menor deixa as duas mais
 * difíceis de completar no binder. as do kiiikiii têm todas peso 24,
 * sem viés.
 */
internal enum class PhotocardMember(
    val id: String,
    val displayName: String,
    val group: String,
    val motif: String,
    val colorHex: Long,
    val accentHex: Long,
    val weight: Int
) {
    Yunah("yunah", "yunah", "illit", "🍓", 0xFFF7D774, 0xFFE94F5E, 24),
    Minju("minju", "minju", "illit", "🎀", 0xFF8FC7E8, 0xFFF27CA7, 24),
    Moka("moka", "moka", "illit", "🌙", 0xFFC9B8E8, 0xFF4A3F7A, 14),
    Wonhee("wonhee", "wonhee", "illit", "𖹭", 0xFFF27CA7, 0xFFE94F8A, 14),
    Iroha("iroha", "iroha", "illit", "🍒", 0xFF9ADBCB, 0xFFE94F5E, 24),
    Leesol("leesol", "leesol", "kiiikiii", "🌿", 0xFFBFE3B4, 0xFF3E7C4F, 24),
    Sui("sui", "sui", "kiiikiii", "🫧", 0xFFBFE6F2, 0xFF2E7FA8, 24),
    Jiyu("jiyu", "jiyu", "kiiikiii", "💎", 0xFFD6C9F5, 0xFF6B4FA1, 24),
    Haum("haum", "haum", "kiiikiii", "🌼", 0xFFF6E3C5, 0xFFC47B2B, 24),
    Kya("kya", "kya", "kiiikiii", "🐾", 0xFFF7C8D8, 0xFFD14D7E, 24)
}

/*
 * os conjuntos do illit só valem pras cinco do illit: se o catálogo
 * usasse PhotocardMember.entries, as meninas do kiiikiii ganhariam
 * cards falsos de todas as eras do illit (sem foto nos assets).
 */
internal val illitMembers = listOf(
    PhotocardMember.Yunah, PhotocardMember.Minju, PhotocardMember.Moka,
    PhotocardMember.Wonhee, PhotocardMember.Iroha
)

internal val kiiikiiiMembers = listOf(
    PhotocardMember.Leesol, PhotocardMember.Sui, PhotocardMember.Jiyu,
    PhotocardMember.Haum, PhotocardMember.Kya
)

/** a fichinha de um card do catálogo. a raridade vem da origem, sempre. */
internal data class PhotocardCatalogEntry(
    val id: String,
    val member: PhotocardMember,
    val albumEra: String,
    val origin: PhotocardOrigin
) {
    val rarity: PhotocardRarity get() = origin.rarity
    // o título do illit fica como sempre foi; o do kiiikiii leva o
    // grupo no fim pra não confundir de quem é a era
    val title: String
        get() = if (member.group == "illit") "${member.displayName} · $albumEra"
        else "${member.displayName} · $albumEra · ${member.group}"
    val imageAsset: String get() = "photocards/$id.jpg"

    /** o verso oficial da era, pra carta virada mostrar o fundo de verdade. */
    val backAsset: String
        get() = when (albumEra) {
            "super real me" -> "photocards/backs/super-real-me.jpg"
            "i'll like you" -> "photocards/backs/ill-like-you.jpg"
            "not cute anymore" -> "photocards/backs/not-cute-anymore.jpg"
            "mamihlapinatapai" -> "photocards/backs/mamihlapinatapai.jpg"
            "break even" -> "photocards/backs/break-even.jpg"
            "uncut gem" -> "photocards/backs/uncut-gem.jpg"
            "delulu pack" -> "photocards/backs/delulu-pack.jpg"
            else -> "photocards/backs/bomb.jpg"
        }
}

internal val photocardCatalog: List<PhotocardCatalogEntry> = buildList {
    // cada conjunto completo das três eras, com foto de verdade em
    // assets/photocards/<id>.jpg (e o .jpg.b64 gêmeo, pra subir como texto)
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-1-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-1b-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-1c-${member.id}", member, "super real me", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-2-${member.id}", member, "i'll like you", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-3-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-3b-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-3c-${member.id}", member, "bomb", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("weverse-1-${member.id}", member, "super real me", PhotocardOrigin.Weverse))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("weverse-${member.id}", member, "bomb", PhotocardOrigin.Weverse))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("weverse-3b-${member.id}", member, "bomb", PhotocardOrigin.Weverse))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("gllit-${member.id}", member, "bomb", PhotocardOrigin.Gllit))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("merch-${member.id}", member, "bomb", PhotocardOrigin.Merch))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-1-${member.id}", member, "super real me", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-2-${member.id}", member, "i'll like you", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-${member.id}", member, "bomb", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-2-${member.id}", member, "i'll like you", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-${member.id}", member, "bomb", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-3b-${member.id}", member, "bomb", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("fansign-1-${member.id}", member, "super real me", PhotocardOrigin.Fansign))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("fansign-${member.id}", member, "i'll like you", PhotocardOrigin.Fansign))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("evento-${member.id}", member, "super real me", PhotocardOrigin.Evento))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("evento-3-${member.id}", member, "bomb", PhotocardOrigin.Evento))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("limitado-${member.id}", member, "bomb", PhotocardOrigin.EventoLimitado))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("aniversario-${member.id}", member, "bomb", PhotocardOrigin.Aniversario))
    }

    /*
     * not cute anymore (24/11/2025) e mamihlapinatapai
     * (30/04/2026), garimpados no Who's Your Poca: conjuntos
     * completos de álbum, weverse, pob, lucky draw, evento e
     * limitado/broadcast. o weverse do mamihlapinatapai entrou
     * parcial (só wonhee e iroha, o template não tinha o resto)
     * e o limitado dele é o youtube gift. manifesto completo em
     * ~/workspace/little-pause-metas/photocards-novas/MANIFESTO.md
     */
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-4-${member.id}", member, "not cute anymore", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-4b-${member.id}", member, "not cute anymore", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-4c-${member.id}", member, "not cute anymore", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-4d-${member.id}", member, "not cute anymore", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("weverse-4-${member.id}", member, "not cute anymore", PhotocardOrigin.Weverse))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("weverse-4b-${member.id}", member, "not cute anymore", PhotocardOrigin.Weverse))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("merch-4-${member.id}", member, "not cute anymore", PhotocardOrigin.Merch))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-4-${member.id}", member, "not cute anymore", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-4-${member.id}", member, "not cute anymore", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-4b-${member.id}", member, "not cute anymore", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("evento-4-${member.id}", member, "not cute anymore", PhotocardOrigin.Evento))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("limitado-4-${member.id}", member, "not cute anymore", PhotocardOrigin.EventoLimitado))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-5-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-5b-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-5c-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-5d-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.Album))
    }
    add(PhotocardCatalogEntry("weverse-5-iroha", PhotocardMember.Iroha, "mamihlapinatapai", PhotocardOrigin.Weverse))
    add(PhotocardCatalogEntry("weverse-5-wonhee", PhotocardMember.Wonhee, "mamihlapinatapai", PhotocardOrigin.Weverse))
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-5-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-5b-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.PobLoja))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-5-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("lucky-5b-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.LuckyDraw))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("evento-5-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.Evento))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("limitado-5-${member.id}", member, "mamihlapinatapai", PhotocardOrigin.EventoLimitado))
    }

    /*
     * break even (26/10/2026): a moka estava em hiato na era, então
     * quase todo conjunto tem só 4 membros — ela só aparece no
     * gllit. conjuntos completos de álbum (mad/quiet/burning/photo
     * dump A), gllit B e pob hello82; lucky draw e limitado entraram
     * parciais (só os cards com imagem acessível na coleta).
     */
    val breakEvenMembers = listOf(
        PhotocardMember.Yunah, PhotocardMember.Minju,
        PhotocardMember.Wonhee, PhotocardMember.Iroha
    )
    breakEvenMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-6-${member.id}", member, "break even", PhotocardOrigin.Album))
    }
    breakEvenMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-6b-${member.id}", member, "break even", PhotocardOrigin.Album))
    }
    breakEvenMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-6c-${member.id}", member, "break even", PhotocardOrigin.Album))
    }
    breakEvenMembers.forEach { member ->
        add(PhotocardCatalogEntry("album-6d-${member.id}", member, "break even", PhotocardOrigin.Album))
    }
    illitMembers.forEach { member ->
        add(PhotocardCatalogEntry("gllit-6-${member.id}", member, "break even", PhotocardOrigin.Gllit))
    }
    breakEvenMembers.forEach { member ->
        add(PhotocardCatalogEntry("pob-6-${member.id}", member, "break even", PhotocardOrigin.PobLoja))
    }
    add(PhotocardCatalogEntry("lucky-6-minju", PhotocardMember.Minju, "break even", PhotocardOrigin.LuckyDraw))
    add(PhotocardCatalogEntry("limitado-6-wonhee", PhotocardMember.Wonhee, "break even", PhotocardOrigin.EventoLimitado))

    /*
     * kiiikiii: uncut gem (24/03/2025) e delulu pack (26/01/2026),
     * garimpados no Who's Your Poca. ids com prefixo k3- e número da
     * era do grupo (1 = uncut gem, 2 = delulu pack) pra nunca colidir
     * com os do illit. as versões limitadas (groundwork e gem no
     * uncut gem, bubble no delulu pack) entram como Merch pra cair
     * em especial, igual ao little mimi do illit; broadcast é o
     * lendário das duas eras. conjuntos parciais são os que o
     * template não tinha completos (gem só leesol/sui/kya, crystal
     * ball sem a jiyu, kakaotalk sem a kya). manifesto completo em
     * ~/workspace/little-pause-metas/photocards-kiiikiii/MANIFESTO.md
     */
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-album-1-${member.id}", member, "uncut gem", PhotocardOrigin.Album))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-merch-1-${member.id}", member, "uncut gem", PhotocardOrigin.Merch))
    }
    listOf(
        PhotocardMember.Leesol, PhotocardMember.Sui, PhotocardMember.Kya
    ).forEach { member ->
        add(PhotocardCatalogEntry("k3-merch-1b-${member.id}", member, "uncut gem", PhotocardOrigin.Merch))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-pob-1-${member.id}", member, "uncut gem", PhotocardOrigin.PobLoja))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-pob-1b-${member.id}", member, "uncut gem", PhotocardOrigin.PobLoja))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-lucky-1-${member.id}", member, "uncut gem", PhotocardOrigin.LuckyDraw))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-lucky-1b-${member.id}", member, "uncut gem", PhotocardOrigin.LuckyDraw))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-limitado-1-${member.id}", member, "uncut gem", PhotocardOrigin.EventoLimitado))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-album-2-${member.id}", member, "delulu pack", PhotocardOrigin.Album))
    }
    listOf(
        PhotocardMember.Leesol, PhotocardMember.Sui,
        PhotocardMember.Haum, PhotocardMember.Kya
    ).forEach { member ->
        add(PhotocardCatalogEntry("k3-album-2b-${member.id}", member, "delulu pack", PhotocardOrigin.Album))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-merch-2-${member.id}", member, "delulu pack", PhotocardOrigin.Merch))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-pob-2-${member.id}", member, "delulu pack", PhotocardOrigin.PobLoja))
    }
    listOf(
        PhotocardMember.Leesol, PhotocardMember.Sui,
        PhotocardMember.Jiyu, PhotocardMember.Haum
    ).forEach { member ->
        add(PhotocardCatalogEntry("k3-pob-2b-${member.id}", member, "delulu pack", PhotocardOrigin.PobLoja))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-lucky-2-${member.id}", member, "delulu pack", PhotocardOrigin.LuckyDraw))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-evento-2-${member.id}", member, "delulu pack", PhotocardOrigin.Evento))
    }
    kiiikiiiMembers.forEach { member ->
        add(PhotocardCatalogEntry("k3-limitado-2-${member.id}", member, "delulu pack", PhotocardOrigin.EventoLimitado))
    }
}

internal data class Photocard(
    val entry: PhotocardCatalogEntry,
    // retrato da wishlist no momento do sorteio: é ele que faz o
    // selinho "na sua wishlist!" aparecer no cantinho da carta
    val inWishlist: Boolean = false
) {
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
 * com só 25% do peso normal (um quarto da chance de um card igual
 * fora da wishlist), pra dar gosto quando vierem. o desconto é
 * aplicado aqui no drawEntry, DEPOIS que a raridade já foi sorteada,
 * então vale pra qualquer raridade (comum da wishlist também fica
 * difícil) e pra qualquer dificuldade de meta (fácil/média/difícil
 * só mudam os pesos de raridade, todos passam por aqui). é peso
 * relativo dentro da raridade: se ela marcar todos os cards de uma
 * raridade, eles ficam igualmente difíceis entre si.
 */
internal const val WISHLIST_WEIGHT_PERCENT = 25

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
    return rarities.map { rarity ->
        val entry = drawEntry(random, rarity, wishlist)
        Photocard(entry, inWishlist = entry.id in wishlist)
    }
}

/**
 * pacotinho de teste do código "teste_wishlist": o primeiro card é
 * um aleatório da wishlist dela (pra testar o suspense, o tambor e
 * o paraaam sem esperar a sorte), os outros 4 são sorteio normal.
 * é só teste: quem chama NÃO guarda na coleção. wishlist vazia (ou
 * só com id que não existe mais) devolve null.
 */
internal fun drawWishlistTestPack(
    wishlist: Set<String>,
    random: Random = Random.Default
): List<Photocard>? {
    val wished = photocardCatalog.filter { it.id in wishlist }
    if (wished.isEmpty()) return null
    val star = wished[random.nextInt(wished.size)]
    val rest = drawPhotocardPack(GoalDifficulty.Media, wishlist, random).take(4)
    return listOf(Photocard(star, inWishlist = true)) + rest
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

/*
 * as rotinas de todo dia 𖹭
 *
 * uma rotina é uma metinha que nasce de novo em cada dia marcado
 * (ex.: "lavar o cabelo" seg/qua/sex até às 20:00, "estudar
 * chinês" todo dia até às 19:00). marcar concluído bate a meta
 * daquele dia: entra na lista de metinhas já batida e rende
 * pacotinho na dificuldade da rotina, uma vez por dia.
 *
 * se passar do horário limite sem concluir, os apps escolhidos
 * (o X/Twitter por padrão, editável) ficam bloqueados pela
 * telinha da pausa até ela concluir — só naquele dia: à
 * meia-noite o dia que passou expira sem cobrança e a rotina
 * nasce de novo no próximo dia marcado. rotina com janela
 * (ex.: estudar chinês das 08:00 às 09:00) pode bloquear os
 * apps durante a janela inteira, com timer mostrando quanto
 * falta, até ela concluir — e, se a janela acabar sem
 * concluir, o bloqueio de atrasada continua valendo. rotina
 * criada depois do
 * horário limite de hoje só começa a bloquear amanhã, pra não
 * travar ela no ato de criar. sem app escolhido, a rotina não
 * bloqueia nada, só rende pacotinho. o bloqueio em si mora no
 * AppBlockingService e só acontece com a pausa ligada
 * (blocking_enabled): o interruptor geral continua sendo a
 * chave que destrava tudo, e o little pause nunca se bloqueia.
 */

private const val ROUTINES_KEY = "routine_goals_json"
private const val ROUTINE_DONE_KEY = "routine_done_json"

/** registros de rotina concluída mais velhos que isso são esquecidos. */
private const val ROUTINE_DONE_KEEP_MS = 400L * 24 * 60 * 60 * 1000

/** o app que a rotina bloqueia por padrão, até ela trocar na edição. */
internal val DEFAULT_ROUTINE_BLOCK_PACKAGES: Set<String> = setOf("com.twitter.android")

internal data class RoutineGoal(
    val id: Long,
    val title: String,
    /** dias da semana, 1 = segunda ... 7 = domingo, igual aos horários. */
    val days: Set<Int>,
    /** horário limite do dia, "HH:mm" (o fim da janela, se houver). */
    val deadline: String,
    /** começo da janela de estudo, "HH:mm", ou vazio sem janela. */
    val startTime: String = "",
    /** bloquear os apps durante a janela inteira, com timer. */
    val blockDuringWindow: Boolean = false,
    val difficulty: GoalDifficulty = GoalDifficulty.Media,
    val blockPackages: Set<String> = DEFAULT_ROUTINE_BLOCK_PACKAGES,
    val enabled: Boolean = true,
    val createdAt: Long = 0L
)

internal fun loadRoutines(prefs: SharedPreferences): List<RoutineGoal> {
    val json = runCatching { JSONArray(prefs.getString(ROUTINES_KEY, "[]")) }
        .getOrNull() ?: JSONArray()
    return (0 until json.length()).mapNotNull { index ->
        val item = json.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("title").trim()
        val deadline = item.optString("deadline").trim()
        if (title.isEmpty() || routineDeadlineMinute(deadline) == null) {
            return@mapNotNull null
        }
        val dayArray = item.optJSONArray("days") ?: JSONArray()
        val days = (0 until dayArray.length())
            .mapNotNull { dayArray.optString(it).toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
        if (days.isEmpty()) return@mapNotNull null
        val packageArray = item.optJSONArray("packages") ?: JSONArray()
        RoutineGoal(
            id = item.optLong("id"),
            title = title,
            days = days,
            deadline = deadline,
            startTime = item.optString("startTime").trim(),
            blockDuringWindow = item.optBoolean("blockDuringWindow", false),
            difficulty = parseGoalDifficulty(item.optString("difficulty"))
                ?: GoalDifficulty.Media,
            blockPackages = (0 until packageArray.length())
                .map { packageArray.optString(it) }
                .filter { it.isNotBlank() }
                .toSet(),
            enabled = item.optBoolean("enabled", true),
            createdAt = item.optLong("createdAt", 0L)
        )
    }
}

internal fun saveRoutines(prefs: SharedPreferences, routines: List<RoutineGoal>) {
    val json = JSONArray()
    routines.forEach { routine ->
        val dayArray = JSONArray()
        routine.days.sorted().forEach { dayArray.put(it.toString()) }
        val packageArray = JSONArray()
        routine.blockPackages.sorted().forEach(packageArray::put)
        json.put(
            JSONObject()
                .put("id", routine.id)
                .put("title", routine.title)
                .put("days", dayArray)
                .put("deadline", routine.deadline)
                .put("startTime", routine.startTime)
                .put("blockDuringWindow", routine.blockDuringWindow)
                .put("difficulty", routine.difficulty.id)
                .put("packages", packageArray)
                .put("enabled", routine.enabled)
                .put("createdAt", routine.createdAt)
        )
    }
    prefs.edit().putString(ROUTINES_KEY, json.toString()).apply()
}

/** cria uma rotina nova; devolve ela, ou null se faltar alguma coisinha. */
internal fun addRoutine(
    prefs: SharedPreferences,
    title: String,
    days: Set<Int>,
    deadline: String,
    startTime: String = "",
    blockDuringWindow: Boolean = false,
    difficulty: GoalDifficulty = GoalDifficulty.Media,
    blockPackages: Set<String> = DEFAULT_ROUTINE_BLOCK_PACKAGES,
    nowMillis: Long = System.currentTimeMillis()
): RoutineGoal? {
    val clean = title.trim()
    val cleanDays = days.filter { it in 1..7 }.toSet()
    val cleanStart = startTime.trim()
    val startMinute = routineDeadlineMinute(cleanStart)
    val deadlineMinute = routineDeadlineMinute(deadline.trim())
    if (clean.isEmpty() || cleanDays.isEmpty() || deadlineMinute == null ||
        (blockDuringWindow && (startMinute == null || startMinute >= deadlineMinute))
    ) return null
    val routines = loadRoutines(prefs)
    val nextId = maxOf(nowMillis, (routines.maxOfOrNull { it.id } ?: 0L) + 1)
    val routine = RoutineGoal(
        id = nextId,
        title = clean,
        days = cleanDays,
        deadline = deadline.trim(),
        startTime = cleanStart,
        blockDuringWindow = blockDuringWindow,
        difficulty = difficulty,
        blockPackages = blockPackages.filter { it.isNotBlank() }.toSet(),
        createdAt = nowMillis
    )
    saveRoutines(prefs, routines + routine)
    return routine
}

private fun routineDeadlineMinute(deadline: String): Int? {
    val parts = deadline.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

/** o instante do horário limite da rotina num dia. */
internal fun routineDeadlineMillis(
    routine: RoutineGoal,
    date: java.time.LocalDate,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
): Long {
    val minute = routineDeadlineMinute(routine.deadline) ?: 0
    return date.atTime(minute / 60, minute % 60)
        .atZone(zone).toInstant().toEpochMilli()
}

/*
 * o livrinho das rotinas concluídas: "id@data" -> quando concluiu.
 * é ele que garante pacotinho uma vez por dia e destrava os apps.
 */
internal fun loadRoutineDone(prefs: SharedPreferences): Map<String, Long> {
    val json = runCatching { JSONObject(prefs.getString(ROUTINE_DONE_KEY, "{}") ?: "{}") }
        .getOrNull() ?: JSONObject()
    return json.keys().asSequence()
        .associateWith { key -> json.optLong(key, 0L) }
        .filterValues { it > 0L }
}

private fun saveRoutineDone(prefs: SharedPreferences, done: Map<String, Long>) {
    val json = JSONObject()
    done.forEach { (key, doneAt) -> json.put(key, doneAt) }
    prefs.edit().putString(ROUTINE_DONE_KEY, json.toString()).apply()
}

internal fun routineDoneKey(routineId: Long, date: java.time.LocalDate): String =
    "$routineId@$date"

internal fun isRoutineDoneOn(
    prefs: SharedPreferences,
    routine: RoutineGoal,
    date: java.time.LocalDate
): Boolean = routineDoneKey(routine.id, date) in loadRoutineDone(prefs)

/**
 * marca a rotina de hoje como concluída: bate a meta do dia na
 * lista de metinhas e rende o pacotinho da dificuldade dela.
 * devolve false (sem pacotinho) se hoje não é dia dela, se ela
 * está pausada ou se já foi concluída hoje.
 */
internal fun completeRoutineToday(
    prefs: SharedPreferences,
    routineId: Long,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    val routine = loadRoutines(prefs).firstOrNull { it.id == routineId } ?: return false
    if (!routine.enabled) return false
    val today = java.time.Instant.ofEpochMilli(nowMillis)
        .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    if (today.dayOfWeek.value !in routine.days) return false
    val done = loadRoutineDone(prefs).toMutableMap()
    val key = routineDoneKey(routine.id, today)
    if (key in done) return false
    // primeiro o livrinho, depois a metinha e o pacotinho: se algo
    // morrer no meio, perde um pacotinho, mas nunca duplica
    done[key] = nowMillis
    saveRoutineDone(
        prefs,
        done.filterValues { it >= nowMillis - ROUTINE_DONE_KEEP_MS }
    )
    val goals = loadGoals(prefs)
    val nextId = maxOf(nowMillis, (goals.maxOfOrNull { it.id } ?: 0L) + 1)
    saveGoals(
        prefs,
        goals + LittleGoal(
            id = nextId,
            title = routine.title,
            done = true,
            doneAt = nowMillis,
            difficulty = routine.difficulty
        )
    )
    enqueuePendingPack(prefs, routine.difficulty)
    return true
}

/**
 * as rotinas de hoje que já passaram do horário limite sem
 * concluir: são elas que bloqueiam os apps escolhidos, só até
 * a meia-noite de hoje ou até ela concluir, o que vier primeiro.
 */
internal fun overdueRoutines(
    prefs: SharedPreferences,
    nowMillis: Long = System.currentTimeMillis()
): List<RoutineGoal> {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val done = loadRoutineDone(prefs)
    return loadRoutines(prefs).filter { routine ->
        if (!routine.enabled) return@filter false
        if (today.dayOfWeek.value !in routine.days) return@filter false
        if (routineDoneKey(routine.id, today) in done) return@filter false
        val deadline = routineDeadlineMillis(routine, today, zone)
        // criada depois do horário de hoje: começa a valer amanhã
        nowMillis >= deadline && routine.createdAt <= deadline
    }
}

/** as rotinas atrasadas que bloqueiam esse app agora. */
internal fun overdueRoutinesForPackage(
    prefs: SharedPreferences,
    appPackage: String,
    nowMillis: Long = System.currentTimeMillis()
): List<RoutineGoal> =
    overdueRoutines(prefs, nowMillis).filter { appPackage in it.blockPackages }

/** a janela da rotina é válida? começo antes do fim, os dois "HH:mm". */
internal fun routineWindowValid(startTime: String, deadline: String): Boolean {
    val start = routineDeadlineMinute(startTime.trim()) ?: return false
    val end = routineDeadlineMinute(deadline.trim()) ?: return false
    return start < end
}

/** o instante em que a janela da rotina começa num dia. */
internal fun routineStartMillis(
    routine: RoutineGoal,
    date: java.time.LocalDate,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
): Long {
    val minute = routineDeadlineMinute(routine.startTime) ?: 0
    return date.atTime(minute / 60, minute % 60)
        .atZone(zone).toInstant().toEpochMilli()
}

/** em que pé a rotina tá bloqueando: dentro da janela ou atrasada. */
internal enum class RoutinePhase { Window, Overdue }

internal data class RoutineBlock(
    val routine: RoutineGoal,
    val phase: RoutinePhase,
    /** quando a janela termina (o horário limite de hoje). */
    val windowEndsAt: Long
)

/**
 * as rotinas de hoje bloqueando agora: dentro da janela com timer
 * (começo <= agora < fim, sem concluir) ou atrasadas (passou do
 * horário sem concluir). concluir destrava na hora, nos dois casos.
 */
internal fun blockingRoutines(
    prefs: SharedPreferences,
    nowMillis: Long = System.currentTimeMillis()
): List<RoutineBlock> {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val done = loadRoutineDone(prefs)
    return loadRoutines(prefs).mapNotNull { routine ->
        if (!routine.enabled) return@mapNotNull null
        if (today.dayOfWeek.value !in routine.days) return@mapNotNull null
        if (routineDoneKey(routine.id, today) in done) return@mapNotNull null
        val deadline = routineDeadlineMillis(routine, today, zone)
        // criada depois do horário de hoje: começa a valer amanhã
        if (routine.createdAt > deadline) return@mapNotNull null
        when {
            nowMillis >= deadline ->
                RoutineBlock(routine, RoutinePhase.Overdue, deadline)
            routine.blockDuringWindow &&
                routineWindowValid(routine.startTime, routine.deadline) &&
                nowMillis >= routineStartMillis(routine, today, zone) ->
                RoutineBlock(routine, RoutinePhase.Window, deadline)
            else -> null
        }
    }
}

/** as rotinas bloqueando esse app agora, na janela ou atrasadas. */
internal fun blockingRoutinesForPackage(
    prefs: SharedPreferences,
    appPackage: String,
    nowMillis: Long = System.currentTimeMillis()
): List<RoutineBlock> =
    blockingRoutines(prefs, nowMillis).filter { appPackage in it.routine.blockPackages }

/** "42:10" ou "1:02:03" pro timer da janela. */
internal fun formatCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/*
 * a sequência de dias 𖹭
 *
 * conta os dias seguidos em que todas as rotininhas daquele
 * dia foram concluídas. dia sem rotininha marcada não quebra
 * a sequência (só é pulado), e hoje ainda em aberto também
 * não quebra: a conta vale até ontem e hoje é chance de
 * continuar. quebrou, começa de novo sem cobrança nenhuma.
 */
internal data class RoutineStreak(
    /** dias seguidos já fechados (inclui hoje se já fechou). */
    val days: Int,
    /** true se hoje já fechou todas as rotininhas dele. */
    val todayDone: Boolean,
    /** true se hoje tem rotininha esperando. */
    val todayPending: Boolean
)

internal fun routineStreak(
    prefs: SharedPreferences,
    today: java.time.LocalDate = java.time.LocalDate.now()
): RoutineStreak {
    val routines = loadRoutines(prefs).filter { it.enabled }
    if (routines.isEmpty()) return RoutineStreak(0, false, false)
    val done = loadRoutineDone(prefs)
    fun scheduledOn(date: java.time.LocalDate) = routines.filter { routine ->
        date.dayOfWeek.value in routine.days &&
            (routine.createdAt <= 0L ||
                java.time.Instant.ofEpochMilli(routine.createdAt)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate() <= date)
    }
    fun closedOn(date: java.time.LocalDate): Boolean? {
        val scheduled = scheduledOn(date)
        if (scheduled.isEmpty()) return null
        return scheduled.all { routineDoneKey(it.id, date) in done }
    }
    val todayClosed = closedOn(today)
    var days = 0
    var date = if (todayClosed == true) today else today.minusDays(1)
    // teto de segurança: um ano e pouquinho de volta no tempo
    repeat(400) {
        when (closedOn(date)) {
            true -> days++
            false -> return RoutineStreak(days, todayClosed == true, todayClosed == false)
            null -> Unit // dia sem rotininha não quebra
        }
        date = date.minusDays(1)
    }
    return RoutineStreak(days, todayClosed == true, todayClosed == false)
}
