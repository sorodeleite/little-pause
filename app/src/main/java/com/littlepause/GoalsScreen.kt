package com.littlepause

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/*
 * a abinha das metas, no jeitinho diary: xadrez rosa clarinho,
 * título em cursiva, cartão de progresso com lacinho e anel de
 * coração, e cada metinha num cartão branco. bateu uma meta,
 * ganhou um pacotinho fechado pra abrir e guardar no binder.
 */

internal val DiaryBrown = Color(0xFF5C4033)
internal val DiaryMuted = Color(0xFF9A7B72)
internal val DiaryRose = Color(0xFFD8A7B8)
internal val DiaryRoseSoft = Color(0xFFF3DDE4)
internal val DiaryLine = Color(0xFFF0E2E6)

/** o xadrez diagonal rosa clarinho do fundo diary. */
private fun Modifier.diaryArgyle(): Modifier = drawWithContent {
    drawRect(Color(0xFFF9EEF2))
    val step = 34.dp.toPx()
    val band = 17.dp.toPx()
    var d = -size.height
    while (d < size.width + size.height) {
        drawLine(Color(0xFFF2DCE4), Offset(d, 0f), Offset(d + size.height, size.height), band)
        drawLine(Color(0xFFF6E6EC), Offset(d + size.height, 0f), Offset(d, size.height), band)
        d += step
    }
    drawContent()
}

@Composable
internal fun DiaryCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(Color.White, shape)
            .border(1.dp, DiaryLine, shape)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun ProgressRing(percent: Int?, centerLabel: String) {
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = DiaryRoseSoft, startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (percent != null && percent > 0) {
                drawArc(
                    color = DiaryRose, startAngle = -90f,
                    sweepAngle = 360f * percent / 100f, useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("𖹭", color = DiaryRose, fontSize = 30.sp)
            Text(centerLabel, color = DiaryBrown, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun GoalsScreen(prefs: SharedPreferences, refreshToken: Int = 0) {
    var goals by remember { mutableStateOf(loadGoals(prefs)) }
    var packQueue by remember { mutableStateOf(loadPendingPackQueue(prefs)) }
    val packs = packQueue.size
    var collection by remember { mutableStateOf(loadCollection(prefs)) }
    var wishlist by remember { mutableStateOf(loadWishlist(prefs)) }
    var wishlistFilter by remember { mutableStateOf(WishlistFilter.Missing) }
    var wishlistSort by remember { mutableStateOf(loadCardSort(prefs)) }
    var newTitle by remember { mutableStateOf("") }
    var newDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    var opening by remember { mutableStateOf<List<Photocard>?>(null) }
    var openingDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    var dayOffset by remember { mutableIntStateOf(0) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var editingTitle by remember { mutableStateOf("") }
    var editingDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    // o cartão do peso: atual editável (começa nos 53 kg que ela contou),
    // meta opcional que só ela define, sem alvo pré-preenchido
    var weightCurrent by remember { mutableStateOf(prefs.getFloat("weight_current_kg", 53f)) }
    var weightGoal by remember { mutableStateOf(prefs.getFloat("weight_goal_kg", 0f)) }
    var weightStart by remember { mutableStateOf(prefs.getFloat("weight_start_kg", 0f)) }
    var editingWeight by remember { mutableStateOf(false) }
    var weightCurrentText by remember { mutableStateOf("") }
    var weightGoalText by remember { mutableStateOf("") }

    // um link littlepause://meta pode mexer nas metas com o app aberto:
    // quando o token muda, relê tudo do cantinho pra tela acompanhar
    LaunchedEffect(refreshToken) {
        if (refreshToken > 0) {
            goals = loadGoals(prefs)
            packQueue = loadPendingPackQueue(prefs)
            collection = loadCollection(prefs)
            wishlist = loadWishlist(prefs)
            dayOffset = 0
        }
    }

    fun persistGoals(updated: List<LittleGoal>) {
        goals = updated
        saveGoals(prefs, updated)
    }

    val pack = opening
    if (pack != null) {
        PackOpening(cards = pack, difficulty = openingDifficulty, onClose = { opening = null })
        return
    }

    val day = remember(dayOffset) {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
    }
    fun sameDay(millis: Long): Boolean {
        if (millis <= 0L) return dayOffset == 0
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return c.get(Calendar.YEAR) == day.get(Calendar.YEAR) &&
            c.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)
    }
    // hoje mostra tudo que está em aberto ou foi batido hoje;
    // nos outros dias, o que nasceu ou foi batido naquele dia
    val visible = goals.filter { goal ->
        if (dayOffset == 0) !goal.done || sameDay(goal.doneAt)
        else sameDay(goal.id) || (goal.done && sameDay(goal.doneAt))
    }
    val doneCount = visible.count { it.done }
    val percent = if (visible.isEmpty()) 0 else doneCount * 100 / visible.size
    val remaining = visible.size - doneCount
    val dateLabel = SimpleDateFormat("d 'de' MMMM", Locale("pt", "BR")).format(day.time)
    val weekday = SimpleDateFormat("EEEE", Locale("pt", "BR")).format(day.time)

    LazyColumn(
        modifier = Modifier.fillMaxSize().diaryArgyle().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 26.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "metinhas do dia",
                    color = DiaryBrown, fontSize = 40.sp,
                    fontFamily = FontFamily.Cursive, textAlign = TextAlign.Center
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DiaryArrow("‹") { dayOffset -= 1 }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dateLabel, color = DiaryBrown, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                            Text("  $weekday", color = DiaryMuted, fontSize = 13.sp)
                        }
                        Text(
                            if (dayOffset == 0) "hoje 𖹭" else "toca na setinha pra voltar",
                            color = DiaryRose, fontSize = 11.sp
                        )
                    }
                    DiaryArrow("›") { if (dayOffset < 0) dayOffset += 1 }
                }
            }
        }

        item {
            Box {
                DiaryCard {
                    val weightPercent = if (weightGoal > 0f && weightStart > weightGoal) {
                        (((weightStart - weightCurrent) / (weightStart - weightGoal)) * 100)
                            .toInt().coerceIn(0, 100)
                    } else null
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(
                            percent = weightPercent,
                            centerLabel = formatKg(weightCurrent)
                        )
                        Column(
                            Modifier.weight(1f).padding(start = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "meu peso 𖹭",
                                color = DiaryBrown, fontSize = 23.sp, fontWeight = FontWeight.Medium
                            )
                            Text(
                                when {
                                    weightGoal <= 0f ->
                                        "sem meta fechada, do seu jeitinho. se um dia quiser uma, é você quem escolhe"
                                    weightCurrent <= weightGoal ->
                                        "chegou onde você queria, no seu ritmo 𖹭"
                                    else ->
                                        "rumo aos ${formatKg(weightGoal)}, sem pressa e sem cobrança"
                                },
                                color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                            )
                            if (weightPercent != null) {
                                Text(
                                    "$weightPercent% do caminho",
                                    color = DiaryRose, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (editingWeight) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = weightCurrentText,
                                onValueChange = { weightCurrentText = it },
                                label = { Text("peso atual (kg)", color = DiaryMuted, fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = diaryFieldColors()
                            )
                            OutlinedTextField(
                                value = weightGoalText,
                                onValueChange = { weightGoalText = it },
                                label = { Text("meta (opcional)", color = DiaryMuted, fontSize = 11.sp) },
                                placeholder = { Text("se quiser", color = DiaryRose) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = diaryFieldColors()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                val current = weightCurrentText.replace(",", ".").toFloatOrNull()
                                val goal = weightGoalText.replace(",", ".").toFloatOrNull() ?: 0f
                                if (current != null && current > 0f) {
                                    weightCurrent = current
                                    prefs.edit().putFloat("weight_current_kg", current).apply()
                                }
                                weightGoal = if (goal > 0f) goal else 0f
                                prefs.edit().putFloat("weight_goal_kg", weightGoal).apply()
                                if (weightGoal > 0f && (weightStart <= weightGoal || weightStart == 0f)) {
                                    weightStart = weightCurrent
                                    prefs.edit().putFloat("weight_start_kg", weightStart).apply()
                                }
                                editingWeight = false
                            }) { Text("guardar 𖹭", color = DiaryRose, fontSize = 13.sp) }
                            TextButton(onClick = { editingWeight = false }) {
                                Text("deixa quieto", color = DiaryMuted, fontSize = 13.sp)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(DiaryLine))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (packs == 0) "pacotinho até a próxima meta batida"
                            else "$packs " +
                                (if (packs == 1) packQueue.first().packLabel
                                else packQueue.first().packLabelPlural) +
                                " te esperando 𖹭",
                            color = DiaryBrown, fontSize = 13.sp, modifier = Modifier.weight(1f)
                        )
                        if (!editingWeight) {
                            Text(
                                "editar peso",
                                color = DiaryMuted, fontSize = 12.sp,
                                modifier = Modifier.clip(CircleShape).clickable {
                                    weightCurrentText = formatKgNumber(weightCurrent)
                                    weightGoalText = if (weightGoal > 0f) formatKgNumber(weightGoal) else ""
                                    editingWeight = true
                                }.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        if (packs > 0) {
                            Text(
                                "abrir 𖹭",
                                color = DiaryRose, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(CircleShape)
                                    .background(DiaryRoseSoft, CircleShape)
                                    .clickable {
                                        // o sorteio já entra na coleção na hora de abrir:
                                        // se o app fechar no meio da virada, nada se perde
                                        // o próximo da fila abre primeiro, com a
                                        // qualidade da meta que rendeu ele; os da
                                        // wishlist vêm mais difíceis de propósito
                                        val difficulty = consumeNextPendingPack(prefs)
                                            ?: GoalDifficulty.Media
                                        packQueue = loadPendingPackQueue(prefs)
                                        val drawn = drawPhotocardPack(difficulty, wishlist)
                                        val updated = collection.toMutableMap()
                                        drawn.forEach { card ->
                                            updated[card.entry.id] = (updated[card.entry.id] ?: 0) + 1
                                        }
                                        collection = updated
                                        saveCollection(prefs, updated)
                                        openingDifficulty = difficulty
                                        opening = drawn
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
                Text(
                    "୨୧", color = DiaryRose, fontSize = 26.sp,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = (-16).dp)
                )
            }
        }

        item {
            DiaryCard {
                Text("adicionar uma metinha", color = DiaryMuted, fontSize = 12.sp)
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    placeholder = { Text("ex.: 30 min sem twitter", color = DiaryRose) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DiaryRose,
                        unfocusedBorderColor = DiaryLine,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedTextColor = DiaryBrown,
                        unfocusedTextColor = DiaryBrown,
                        cursorColor = DiaryRose
                    )
                )
                Text(
                    "qual o nível dela? meta difícil rende pacotinho caprichado 𖹭",
                    color = DiaryMuted, fontSize = 11.sp
                )
                DifficultyChips(selected = newDifficulty) { newDifficulty = it }
                val canAdd = newTitle.isNotBlank() && dayOffset == 0
                Box(
                    Modifier.fillMaxWidth().clip(CircleShape)
                        .background(if (canAdd) DiaryBrown else DiaryRoseSoft, CircleShape)
                        .then(if (canAdd) Modifier.clickable {
                            goals = addGoal(
                                prefs, newTitle.trim(), difficulty = newDifficulty
                            ).first
                            newTitle = ""
                        } else Modifier)
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (dayOffset == 0) "+ adicionar" else "volta pra hoje pra adicionar",
                        color = if (canAdd) Color.White else DiaryMuted,
                        fontSize = 15.sp, fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            visible.isEmpty() -> "metinhas de hoje"
                            remaining == 0 -> "tudo batido hoje 𖹭"
                            remaining == 1 -> "falta 1 metinha hoje"
                            else -> "faltam $remaining metinhas hoje"
                        },
                        color = DiaryBrown, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (visible.isNotEmpty()) {
                        Text("$doneCount de ${visible.size} · $percent%", color = DiaryMuted, fontSize = 12.sp)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
                        .background(DiaryRoseSoft, CircleShape)
                ) {
                    if (percent > 0) {
                        Box(
                            Modifier.fillMaxWidth(percent / 100f).height(10.dp)
                                .clip(CircleShape).background(DiaryRose, CircleShape)
                        )
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            item {
                DiaryCard {
                    Text("nada por aqui ainda ✿", color = DiaryBrown, fontSize = 14.sp)
                    Text(
                        "escreve uma metinha aqui em cima e, quando bater, o pacotinho aparece sozinho",
                        color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
            }
        }

        visible.forEach { goal ->
            item(key = goal.id) {
                DiaryCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape)
                                .background(if (goal.done) DiaryRoseSoft else Color.White, CircleShape)
                                .border(1.5.dp, if (goal.done) DiaryRose else DiaryLine, CircleShape)
                                .then(if (!goal.done) Modifier.clickable {
                                    goals = completeGoal(prefs, goal.id).first
                                    packQueue = loadPendingPackQueue(prefs)
                                } else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            if (goal.done) Text("𖹭", color = DiaryRose, fontSize = 17.sp)
                        }
                        Text(
                            if (goal.done && goal.doneAt > 0L)
                                SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(goal.doneAt)
                            else "metinha",
                            color = DiaryRose, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 12.dp)
                                .background(DiaryRoseSoft, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        DifficultyPill(goal.difficulty)
                        if (editingId == goal.id) {
                            OutlinedTextField(
                                value = editingTitle,
                                onValueChange = { editingTitle = it },
                                singleLine = true,
                                modifier = Modifier.weight(1f).padding(start = 10.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = DiaryRose,
                                    unfocusedBorderColor = DiaryLine,
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedTextColor = DiaryBrown,
                                    unfocusedTextColor = DiaryBrown,
                                    cursorColor = DiaryRose
                                )
                            )
                        } else {
                            Text(
                                goal.title,
                                color = DiaryBrown, fontSize = 15.sp,
                                textDecoration = if (goal.done) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f).padding(start = 12.dp)
                            )
                        }
                    }
                    if (editingId == goal.id) {
                        Row(Modifier.padding(start = 46.dp)) {
                            DifficultyChips(selected = editingDifficulty) {
                                editingDifficulty = it
                            }
                        }
                    }
                    Row(
                        Modifier.padding(start = 46.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (editingId == goal.id) {
                            TextButton(onClick = {
                                val title = editingTitle.trim()
                                if (title.isNotEmpty()) {
                                    persistGoals(goals.map {
                                        if (it.id == goal.id) {
                                            it.copy(
                                                title = title,
                                                difficulty = editingDifficulty
                                            )
                                        } else it
                                    })
                                }
                                editingId = null
                            }) { Text("guardar", color = DiaryRose, fontSize = 12.sp) }
                            TextButton(onClick = { editingId = null }) {
                                Text("deixa quieto", color = DiaryMuted, fontSize = 12.sp)
                            }
                        } else {
                            if (!goal.done) {
                                TextButton(onClick = {
                                    goals = completeGoal(prefs, goal.id).first
                                    packQueue = loadPendingPackQueue(prefs)
                                }) { Text("bati 𖹭", color = DiaryRose, fontSize = 12.sp) }
                            } else {
                                Text(
                                    "batida, rendeu pacotinho",
                                    color = DiaryMuted, fontSize = 12.sp,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                            TextButton(onClick = {
                                editingId = goal.id
                                editingTitle = goal.title
                                editingDifficulty = goal.difficulty
                            }) { Text("editar", color = DiaryMuted, fontSize = 12.sp) }
                            TextButton(onClick = {
                                persistGoals(goals.filterNot { it.id == goal.id })
                            }) { Text("apagar", color = DiaryMuted, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        item { DecorativeBinder(prefs = prefs, collection = collection) }

        item {
            Binder(
                prefs = prefs,
                collection = collection,
                wishlist = wishlist,
                onToggleWishlist = { cardId ->
                    wishlist = toggleWishlist(prefs, cardId)
                }
            )
        }

        wishlistSection(
            collection = collection,
            wishlist = wishlist,
            filter = wishlistFilter,
            onFilterChange = { wishlistFilter = it },
            sort = wishlistSort,
            onSortChange = { chosen ->
                wishlistSort = chosen
                saveCardSort(prefs, chosen)
            },
            onToggleWishlist = { cardId ->
                wishlist = toggleWishlist(prefs, cardId)
            }
        )
    }
}

@Composable
internal fun DiaryArrow(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(Color.White, CircleShape)
            .border(1.dp, DiaryLine, CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = DiaryRose, fontSize = 22.sp)
    }
}


/** a coleção: uma folhinha de binder para cada membro, repetidos contados. */
@Composable
private fun Binder(
    prefs: android.content.SharedPreferences,
    collection: Map<String, Int>,
    wishlist: Set<String> = emptySet(),
    onToggleWishlist: (String) -> Unit = {}
) {
    var sort by remember { mutableStateOf(loadCardSort(prefs)) }
    val totalCards = collection.values.sum()
    val distinctCards = collection.values.count { it > 0 }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SectionHeader(
            title = "sua coleção 𖹭",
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
        val owned = sortedPhotocards(
            photocardCatalog.filter { (collection[it.id] ?: 0) > 0 },
            collection,
            sort
        )
        if (owned.isNotEmpty()) {
            CardSortChips(sort = sort) { chosen ->
                sort = chosen
                saveCardSort(prefs, chosen)
            }
            SoftCard {
                Text("fichinhas que você já tem", color = Ink, fontSize = 13.sp)
                owned.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val thumb = rememberPhotocardPhoto(entry)
                        if (thumb != null) {
                            androidx.compose.foundation.Image(
                                bitmap = thumb,
                                contentDescription = entry.title,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .height(44.dp)
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        } else {
                            EmojiText(entry.member.motif, fontSize = 12.sp)
                        }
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
                        WishlistHeart(
                            active = entry.id in wishlist,
                            onClick = { onToggleWishlist(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * a face do card: a foto de verdade ocupando o card inteiro, com
 * selinho de raridade e contagem por cima. se a foto faltar nos
 * assets, cai no desenho de cor e motivo da membro.
 */
@Composable
internal fun PhotocardFace(
    entry: PhotocardCatalogEntry,
    count: Int? = null,
    footer: String? = null,
    dimmed: Boolean = false
) {
    val member = entry.member
    val shape = RoundedCornerShape(16.dp)
    val faceColor = Color(member.colorHex)
    val accentColor = Color(member.accentHex)
    val photo = rememberPhotocardPhoto(entry)
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape)
            .background(if (dimmed) Lilac else faceColor, shape)
            .border(2.dp, Paper, shape)
    ) {
        if (photo != null && !dimmed) {
            androidx.compose.foundation.Image(
                bitmap = photo,
                contentDescription = entry.title,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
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
            if (photo == null || dimmed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmojiText(member.motif, fontSize = 34.sp, color = accentColor)
                    Text(
                        member.displayName,
                        color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text("illit 𖹭", color = Ink.copy(alpha = 0.65f), fontSize = 9.sp)
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = if (photo != null && !dimmed) {
                    Modifier.background(Ink.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                } else Modifier
            ) {
                Text(
                    if (photo != null && !dimmed) entry.title else entry.albumEra,
                    color = if (photo != null && !dimmed) Paper else Ink,
                    fontSize = 9.sp, textAlign = TextAlign.Center
                )
                Text(
                    footer ?: entry.origin.label,
                    color = if (photo != null && !dimmed) Paper.copy(alpha = 0.85f)
                    else Ink.copy(alpha = 0.65f),
                    fontSize = 8.sp, textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun formatKgNumber(kg: Float): String =
    if (kg == kg.toInt().toFloat()) kg.toInt().toString()
    else String.format(Locale("pt", "BR"), "%.1f", kg)

private fun formatKg(kg: Float): String = "${formatKgNumber(kg)} kg"

@Composable
private fun diaryFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DiaryRose,
    unfocusedBorderColor = DiaryLine,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedTextColor = DiaryBrown,
    unfocusedTextColor = DiaryBrown,
    cursorColor = DiaryRose
)

/*
 * o nível da metinha em pillzinha fofa, e os botõezinhos pra
 * escolher: fácil rende pacotinho simplesinho, difícil rende
 * pacotinho caprichado, com mais chance de card bom.
 */
@Composable
private fun DifficultyPill(difficulty: GoalDifficulty) {
    val (background, foreground) = when (difficulty) {
        GoalDifficulty.Facil -> Color(0xFFE4F0E2) to Color(0xFF5F8A66)
        GoalDifficulty.Media -> DiaryRoseSoft to DiaryRose
        GoalDifficulty.Dificil -> Color(0xFFE9DEF6) to Color(0xFF7A5FA8)
    }
    Text(
        when (difficulty) {
            GoalDifficulty.Facil -> "fácil ✿"
            GoalDifficulty.Media -> "média 𖹭"
            GoalDifficulty.Dificil -> "difícil ✧"
        },
        color = foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp)
            .background(background, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun DifficultyChips(
    selected: GoalDifficulty,
    onChange: (GoalDifficulty) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GoalDifficulty.entries.forEach { candidate ->
            val active = candidate == selected
            Text(
                when (candidate) {
                    GoalDifficulty.Facil -> "fácil ✿"
                    GoalDifficulty.Media -> "média 𖹭"
                    GoalDifficulty.Dificil -> "difícil ✧"
                },
                color = if (active) Color.White else DiaryMuted,
                fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(CircleShape)
                    .background(if (active) DiaryRose else Color.White, CircleShape)
                    .border(1.dp, if (active) DiaryRose else DiaryLine, CircleShape)
                    .clickable { onChange(candidate) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            )
        }
    }
}

/** o coraçãozinho da wishlist: cheio de rosa quando o card tá nela. */
@Composable
private fun WishlistHeart(active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .background(if (active) DiaryRose else Color.White, CircleShape)
            .border(1.dp, if (active) DiaryRose else DiaryLine, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "𖹭",
            color = if (active) Color.White else DiaryRose.copy(alpha = 0.55f),
            fontSize = 15.sp
        )
    }
}

internal enum class WishlistFilter(val label: String) {
    Missing("ainda não tenho"),
    All("catálogo inteiro"),
    OnlyWishlist("só wishlist")
}

/*
 * a wishlist 𖹭 o catálogo inteiro pra ela marcar os cards que
 * quer caçar — e o truque honesto: os marcados saem mais difíceis
 * no sorteio, pra dar gosto quando vierem. as fileiras entram como
 * itens da lista principal, pra foto só carregar quando aparece.
 */
private fun LazyListScope.wishlistSection(
    collection: Map<String, Int>,
    wishlist: Set<String>,
    filter: WishlistFilter,
    onFilterChange: (WishlistFilter) -> Unit,
    sort: CardSort,
    onSortChange: (CardSort) -> Unit,
    onToggleWishlist: (String) -> Unit
) {
    val visible = sortedPhotocards(
        photocardCatalog.filter { entry ->
            when (filter) {
                WishlistFilter.Missing -> (collection[entry.id] ?: 0) == 0
                WishlistFilter.All -> true
                WishlistFilter.OnlyWishlist -> entry.id in wishlist
            }
        },
        collection,
        sort
    )
    item(key = "wishlist-header") {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            SectionHeader(
                title = "wishlist 𖹭",
                detail = if (wishlist.isEmpty()) {
                    "toca no coraçãozinho dos cards que você quer caçar"
                } else {
                    "${wishlist.size} card${if (wishlist.size == 1) "" else "s"} na wishlist"
                }
            )
            DiaryCard {
                Text(
                    "os da wishlist são mais difíceis de sair, pra dar gosto " +
                        "quando vierem 𖹭 eles têm menos da metade da chance " +
                        "dos outros dentro da raridade deles",
                    color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WishlistFilter.entries.forEach { candidate ->
                        val active = candidate == filter
                        Text(
                            candidate.label,
                            color = if (active) Color.White else DiaryMuted,
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(CircleShape)
                                .background(
                                    if (active) DiaryRose else Color.White, CircleShape
                                )
                                .border(
                                    1.dp,
                                    if (active) DiaryRose else DiaryLine,
                                    CircleShape
                                )
                                .clickable { onFilterChange(candidate) }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
                CardSortChips(sort = sort, onChange = onSortChange)
            }
            if (visible.isEmpty()) {
                DiaryCard {
                    Text(
                        when (filter) {
                            WishlistFilter.Missing ->
                                "você já tem o catálogo inteiro, mestra 𖹭"
                            WishlistFilter.OnlyWishlist ->
                                "nenhum card na wishlist ainda ✿ toca num coraçãozinho pra marcar"
                            WishlistFilter.All -> "nada por aqui ainda ✿"
                        },
                        color = DiaryBrown, fontSize = 13.sp, lineHeight = 18.sp
                    )
                }
            }
        }
    }
    visible.chunked(3).forEachIndexed { rowIndex, rowEntries ->
        item(key = "wishlist-row-$rowIndex-${rowEntries.first().id}") {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowEntries.forEach { entry ->
                    val count = collection[entry.id] ?: 0
                    val inWishlist = entry.id in wishlist
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box {
                            PhotocardFace(entry = entry, count = count)
                            Box(
                                Modifier.align(Alignment.BottomEnd)
                                    .padding(end = 6.dp, bottom = 26.dp)
                            ) {
                                WishlistHeart(active = inWishlist) {
                                    onToggleWishlist(entry.id)
                                }
                            }
                        }
                        Text(
                            when {
                                inWishlist && count == 0 -> "na wishlist, caçando 𖹭"
                                inWishlist -> "na wishlist · você já tem ×$count"
                                count == 0 -> "ainda não tenho"
                                else -> "você já tem ×$count"
                            },
                            color = if (inWishlist) DiaryRose else DiaryMuted,
                            fontSize = 9.5.sp,
                            fontWeight = if (inWishlist) {
                                FontWeight.SemiBold
                            } else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                repeat(3 - rowEntries.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
