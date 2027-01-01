package com.littlepause

import android.content.SharedPreferences
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * a abinha das metas: bateu uma meta, ganhou um pacotinho fechado.
 * abrir o pacotinho vira 5 photocards, um por um, e eles moram
 * na coleção (o binder) aqui embaixo, com os repetidos contados.
 */

@Composable
internal fun GoalsScreen(prefs: SharedPreferences) {
    var goals by remember { mutableStateOf(loadGoals(prefs)) }
    var packs by remember { mutableIntStateOf(loadPendingPacks(prefs)) }
    var collection by remember { mutableStateOf(loadCollection(prefs)) }
    var newTitle by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf<List<Photocard>?>(null) }

    fun persistGoals(updated: List<LittleGoal>) {
        goals = updated
        saveGoals(prefs, updated)
    }

    val pack = opening
    if (pack != null) {
        PackOpening(
            cards = pack,
            onClose = { opening = null }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 22.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("as metas ✿", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Normal)
                Text("meta batida vira pacotinho de photocard, simples assim", color = Muted, fontSize = 11.sp)
            }
        }

        item {
            // o céu índigo da casinha, com o pacotinho esperando
            val shape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier.fillMaxWidth().clip(shape).indigoHearts()
                    .border(1.2.dp, Rose.copy(alpha = 0.6f), shape)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("pacotinhos fechados", color = Blush, fontSize = 11.sp)
                            Text(
                                if (packs == 0) "nenhum por enquanto"
                                else "$packs pacotinho${if (packs == 1) "" else "s"} te esperando ♡",
                                color = Paper, fontSize = 17.sp, fontWeight = FontWeight.Medium
                            )
                            Text(
                                "cada um vem com 5 photocards, e pelo menos um especial ou melhor",
                                color = Lilac, fontSize = 10.sp
                            )
                        }
                        Text("୨୧", color = Rose, fontSize = 30.sp)
                    }
                    CushionButton(
                        text = if (packs > 0) "abrir um pacotinho ♡" else "bate uma meta pra ganhar o primeiro",
                        onClick = {
                            // o sorteio já entra na coleção na hora de abrir:
                            // se o app fechar no meio da virada, nada se perde
                            val drawn = drawPhotocardPack()
                            val updated = collection.toMutableMap()
                            drawn.forEach { card ->
                                updated[card.entry.id] = (updated[card.entry.id] ?: 0) + 1
                            }
                            collection = updated
                            saveCollection(prefs, updated)
                            packs -= 1
                            savePendingPacks(prefs, packs)
                            opening = drawn
                        },
                        enabled = packs > 0
                    )
                }
            }
        }

        item {
            SoftCard {
                SectionHeader(
                    title = "uma meta nova ♡",
                    detail = "pequenininha também vale, viu?"
                )
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    placeholder = { Text("ex.: caminhar depois do almoço", color = Lavender) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Rose,
                        unfocusedBorderColor = Line,
                        focusedContainerColor = Paper,
                        unfocusedContainerColor = Paper,
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        cursorColor = RoseDeep
                    )
                )
                CushionButton(
                    text = "guardar a meta",
                    onClick = {
                        val title = newTitle.trim()
                        if (title.isNotEmpty()) {
                            persistGoals(
                                goals + LittleGoal(id = System.currentTimeMillis(), title = title)
                            )
                            newTitle = ""
                        }
                    },
                    container = Mint,
                    shadow = MintDeep,
                    contentColor = Ink,
                    enabled = newTitle.isNotBlank()
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeader(
                    title = "suas metinhas",
                    detail = if (goals.isEmpty()) "nenhuma ainda" else "${goals.count { it.done }} de ${goals.size} batidas"
                )
                if (goals.isEmpty()) {
                    SoftCard {
                        Text("nada por aqui ainda ✿", color = Ink, fontSize = 13.sp)
                        Text(
                            "escreve uma metinha aqui em cima e, quando bater, o pacotinho aparece sozinho",
                            color = Muted, fontSize = 11.sp
                        )
                    }
                } else {
                    goals.forEach { goal ->
                        SoftCard(container = if (goal.done) Blush else Paper) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (goal.done) "♡" else "○",
                                    color = if (goal.done) RoseDeep else Lavender,
                                    fontSize = 16.sp
                                )
                                Text(
                                    goal.title,
                                    color = Ink,
                                    fontSize = 14.sp,
                                    textDecoration = if (goal.done) TextDecoration.LineThrough else null,
                                    modifier = Modifier.weight(1f).padding(horizontal = 9.dp)
                                )
                                TextButton(onClick = {
                                    persistGoals(goals.filterNot { it.id == goal.id })
                                }) { Text("apagar", color = Muted, fontSize = 10.sp) }
                            }
                            if (goal.done) {
                                Text("batida ♡ rendeu um pacotinho", color = RoseDeep, fontSize = 10.sp)
                            } else {
                                CushionButton(
                                    text = "bati essa meta ♡",
                                    onClick = {
                                        persistGoals(
                                            goals.map {
                                                if (it.id == goal.id) {
                                                    it.copy(done = true, doneAt = System.currentTimeMillis())
                                                } else it
                                            }
                                        )
                                        packs += 1
                                        savePendingPacks(prefs, packs)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Binder(collection = collection)
        }
    }
}

/** a coleção: uma folhinha de binder para cada membro, repetidos contados. */
@Composable
private fun Binder(collection: Map<String, Int>) {
    val totalCards = collection.values.sum()
    val distinctCards = collection.values.count { it > 0 }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SectionHeader(
            title = "seu binder ♡",
            detail = if (totalCards == 0) "ainda vazio, esperando o primeiro pacotinho"
            else "$totalCards cards · $distinctCards diferentes de ${photocardCatalog.size} do catálogo"
        )
        PhotocardMember.entries.chunked(3).forEach { rowMembers ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowMembers.forEach { member ->
                    val memberEntries = photocardCatalog.filter { it.member == member }
                    val memberTotal = memberEntries.sumOf { collection[it.id] ?: 0 }
                    val memberDistinct = memberEntries.count { (collection[it.id] ?: 0) > 0 }
                    Box(Modifier.weight(1f)) {
                        PhotocardFace(
                            entry = memberEntries.first(),
                            count = memberTotal,
                            footer = "$memberDistinct de ${memberEntries.size} fichinhas",
                            dimmed = memberTotal == 0
                        )
                    }
                }
                repeat(3 - rowMembers.size) { Box(Modifier.weight(1f)) }
            }
        }
        val owned = photocardCatalog.filter { (collection[it.id] ?: 0) > 0 }
        if (owned.isNotEmpty()) {
            SoftCard {
                Text("fichinhas que você já tem", color = Ink, fontSize = 13.sp)
                owned.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.member.motif, fontSize = 12.sp)
                        Column(
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(entry.title, color = Ink, fontSize = 11.sp)
                            Text(
                                "${entry.origin.label} · ${entry.rarity.label}",
                                color = Muted, fontSize = 9.sp
                            )
                        }
                        Text("×${collection[entry.id]}", color = RoseDeep, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/**
 * o card desenhado: cor e motivo da membro, nome, era, origem e raridade.
 * quando tiver foto, ela entra aqui no lugar do desenho.
 */
@Composable
private fun PhotocardFace(
    entry: PhotocardCatalogEntry,
    count: Int? = null,
    footer: String? = null,
    dimmed: Boolean = false
) {
    val member = entry.member
    val shape = RoundedCornerShape(16.dp)
    val faceColor = Color(member.colorHex)
    val accentColor = Color(member.accentHex)
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape)
            .background(if (dimmed) Lilac else faceColor, shape)
            .border(2.dp, Paper, shape)
            .stitchedBorder(color = Paper.copy(alpha = 0.8f), corner = 16.dp, inset = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    entry.rarity.label,
                    color = Paper, fontSize = 8.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(accentColor, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                if (count != null && count > 0) {
                    Text(
                        "×$count",
                        color = Ink, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(Paper, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(member.motif, fontSize = 34.sp, color = accentColor)
                Text(
                    member.displayName,
                    color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Text("illit ♡", color = Ink.copy(alpha = 0.65f), fontSize = 9.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    entry.albumEra,
                    color = Ink, fontSize = 9.sp, textAlign = TextAlign.Center
                )
                Text(
                    footer ?: entry.origin.label,
                    color = Ink.copy(alpha = 0.65f), fontSize = 8.sp, textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PhotocardBack() {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape)
            .gingham(cell = 10.dp)
            .border(2.dp, Paper, shape)
            .stitchedBorder(color = Rose.copy(alpha = 0.7f), corner = 16.dp, inset = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("୨୧", color = RoseDeep, fontSize = 26.sp)
            Text("little pause", color = RoseDeep, fontSize = 9.sp)
        }
    }
}

/** o card virando: costas xadrez de um lado, a menina do outro. */
@Composable
private fun FlippingPhotocard(card: Photocard, revealed: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "virada do card"
    )
    Box(
        modifier = Modifier.clickable(enabled = !revealed) { onClick() }
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 12f * density
            }
    ) {
        if (rotation < 90f) {
            PhotocardBack()
        } else {
            Box(Modifier.graphicsLayer { rotationY = 180f }) {
                PhotocardFace(entry = card.entry)
            }
        }
    }
}

/** a abertura do pacotinho, no céu índigo, virando um card por vez. */
@Composable
private fun PackOpening(cards: List<Photocard>, onClose: () -> Unit) {
    var revealed by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().indigoHearts()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("seu pacotinho ♡", color = Paper, fontSize = 24.sp)
                Text(
                    if (revealed < cards.size) "toca no próximo card pra virar, um por um"
                    else "prontinho! já estão guardados no seu binder",
                    color = Lilac, fontSize = 11.sp
                )
            }
            cards.chunked(3).forEachIndexed { rowIndex, rowCards ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowCards.forEachIndexed { columnIndex, card ->
                        val index = rowIndex * 3 + columnIndex
                        Box(
                            Modifier.weight(1f)
                                .rotate(if (index % 2 == 0) -1.5f else 1.5f)
                        ) {
                            FlippingPhotocard(
                                card = card,
                                revealed = index < revealed,
                                onClick = { if (index == revealed) revealed += 1 }
                            )
                        }
                    }
                    repeat(3 - rowCards.size) { Box(Modifier.weight(1f)) }
                }
            }
            if (revealed < cards.size) {
                CushionButton(
                    text = "virar o próximo (${revealed + 1} de ${cards.size})",
                    onClick = { revealed += 1 }
                )
            } else {
                val best = cards.maxByOrNull { it.rarity.ordinal }
                if (best != null) {
                    Text(
                        "o mais raro do pacotinho: ${best.entry.title} · ${best.rarity.label} ♡",
                        color = Butter, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                CushionButton(text = "guardar no binder ♡", onClick = onClose)
            }
            Box(Modifier.height(4.dp))
        }
    }
}
