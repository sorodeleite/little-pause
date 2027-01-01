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

data class LittleGoal(
    val id: Long,
    val title: String,
    val done: Boolean = false,
    val doneAt: Long = 0L
)

private const val GOALS_KEY = "little_goals_json"
private const val PACKS_KEY = "photocard_packs_pending"
private const val COLLECTION_KEY = "photocard_collection_json"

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
            doneAt = item.optLong("doneAt", 0L)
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
        )
    }
    prefs.edit().putString(GOALS_KEY, json.toString()).apply()
}

internal fun loadPendingPacks(prefs: SharedPreferences): Int =
    prefs.getInt(PACKS_KEY, 0).coerceAtLeast(0)

internal fun savePendingPacks(prefs: SharedPreferences, packs: Int) {
    prefs.edit().putInt(PACKS_KEY, packs.coerceAtLeast(0)).apply()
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
    Wonhee("wonhee", "wonhee", "♡", 0xFFF27CA7, 0xFFE94F8A, 14),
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

private fun drawRarity(random: Random, atLeastEspecial: Boolean = false): PhotocardRarity {
    val options = PhotocardRarity.entries.filter {
        !atLeastEspecial || it != PhotocardRarity.Comum
    }
    var roll = random.nextInt(options.sumOf { it.weight })
    return options.first { candidate ->
        roll -= candidate.weight
        roll < 0
    }
}

private fun drawEntry(random: Random, rarity: PhotocardRarity): PhotocardCatalogEntry {
    val options = photocardCatalog.filter { it.rarity == rarity }
    var roll = random.nextInt(options.sumOf { it.member.weight })
    return options.first { candidate ->
        roll -= candidate.member.weight
        roll < 0
    }
}

/**
 * abre um pacotinho: 5 cards sorteados pela raridade, repetido pode vir
 * (e conta no binder). garantia suave: pelo menos um card especial ou
 * melhor em todo pacotinho, para nunca ser só comum atrás de comum.
 */
internal fun drawPhotocardPack(random: Random = Random.Default): List<Photocard> {
    val rarities = MutableList(5) { drawRarity(random) }
    if (rarities.all { it == PhotocardRarity.Comum }) {
        rarities[rarities.lastIndex] = drawRarity(random, atLeastEspecial = true)
    }
    return rarities.map { rarity -> Photocard(drawEntry(random, rarity)) }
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
