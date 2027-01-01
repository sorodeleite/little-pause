package com.littlepause

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/*
 * a abinha das metas no visual branquinho da referência:
 * fundo branco, cartão das rotininhas do dia com lacinho e
 * anel de coração, e cada metinha num cartão branco. bateu uma meta,
 * ganhou um pacotinho fechado pra abrir e guardar no binder.
 */

internal val DiaryBrown = Color(0xFF242424)
internal val DiaryMuted = Color(0xFF8B8589)
internal val DiaryRose = Color(0xFFC58A9E)
internal val DiaryRoseSoft = Color(0xFFF8E9EE)
internal val DiaryLine = Color(0xFFEEE7EA)

/** fundo branco com pontinhos rosa quase invisíveis. */
internal fun Modifier.diaryArgyle(): Modifier = drawWithContent {
    drawRect(Color.White)
    val step = 28.dp.toPx()
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) {
            drawCircle(DiaryRoseSoft.copy(alpha = 0.65f), 1.4.dp.toPx(), Offset(x, y))
            x += step
        }
        y += step
    }
    drawContent()
}

@Composable
internal fun DiaryCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.fillMaxWidth().shadow(10.dp, shape, clip = false, ambientColor = Color(0xFFD8CBD2), spotColor = Color(0xFFD8CBD2)).clip(shape).background(Color.White, shape)
            .border(1.dp, DiaryLine, shape)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
internal fun GoalsScreen(
    prefs: SharedPreferences,
    refreshToken: Int = 0,
    openDietToken: Int = 0
) {
    var goals by remember { mutableStateOf(loadGoals(prefs)) }
    var packQueue by remember { mutableStateOf(loadPendingPackQueue(prefs)) }
    val packs = packQueue.size
    var collection by remember { mutableStateOf(loadCollection(prefs)) }
    var wishlist by remember { mutableStateOf(loadWishlist(prefs)) }
    var newTitle by remember { mutableStateOf("") }
    var newDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    var showDiet by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf<List<Photocard>?>(null) }
    var openingDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    var dayOffset by remember { mutableIntStateOf(0) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var editingTitle by remember { mutableStateOf("") }
    var editingDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    // as rotinas de todo dia: nascem de novo em cada dia marcado e,
    // se passar do horário sem concluir, bloqueiam os apps escolhidos
    val context = LocalContext.current
    var routines by remember { mutableStateOf(loadRoutines(prefs)) }
    var routineDone by remember { mutableStateOf(loadRoutineDone(prefs)) }
    val routineApps = remember(context) { routineAppOptions(context) }
    var showRoutineEditor by remember { mutableStateOf(false) }
    var editingRoutineId by remember { mutableStateOf<Long?>(null) }
    var routineTitle by remember { mutableStateOf("") }
    var routineDays by remember { mutableStateOf((1..7).toSet()) }
    var routineDeadline by remember { mutableStateOf("20:00") }
    var routineDifficulty by remember { mutableStateOf(GoalDifficulty.Media) }
    var routinePackages by remember {
        mutableStateOf(DEFAULT_ROUTINE_BLOCK_PACKAGES)
    }
    var routineSearch by remember { mutableStateOf("") }

    fun openRoutineEditor(routine: RoutineGoal?) {
        editingRoutineId = routine?.id
        routineTitle = routine?.title ?: ""
        routineDays = routine?.days ?: (1..7).toSet()
        routineDeadline = routine?.deadline ?: "20:00"
        routineDifficulty = routine?.difficulty ?: GoalDifficulty.Media
        routinePackages = routine?.blockPackages ?: DEFAULT_ROUTINE_BLOCK_PACKAGES
        routineSearch = ""
        showRoutineEditor = true
    }
    // o peso saiu do topo a pedido dela: os dados já guardados
    // (weight_current_kg e companhia) ficam quietinhos nas prefs,
    // sem apagar nada, pra morarem numa futura parte de dieta

    // um link littlepause://meta pode mexer nas metas com o app aberto:
    // quando o token muda, relê tudo do cantinho pra tela acompanhar
    // widget de água tocado: abre direto na dietinha
    LaunchedEffect(openDietToken) {
        if (openDietToken > 0) showDiet = true
    }

    LaunchedEffect(refreshToken) {
        if (refreshToken > 0) {
            goals = loadGoals(prefs)
            routines = loadRoutines(prefs)
            routineDone = loadRoutineDone(prefs)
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

    if (showDiet) {
        DietScreen(prefs = prefs, onBack = { showDiet = false })
        return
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
        modifier = Modifier.fillMaxSize().diaryArgyle().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 34.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "metinhas do dia",
                    color = DiaryBrown, fontSize = 29.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center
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
            DiaryCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { showDiet = true }
                        .padding(vertical = 2.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("dietinha 𖹭", color = DiaryBrown, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("comidinhas, peso e passinhos, sem cobrança", color = DiaryMuted, fontSize = 11.sp)
                    }
                    Text("›", color = DiaryRose, fontSize = 22.sp)
                }
            }
        }

        item {
            Box {
                DiaryCard {
                    // o cartão do topo é o resumo das rotininhas do dia:
                    // quantas já foram, o que falta e a próxima da fila
                    val selectedDate = java.time.LocalDate.of(
                        day.get(Calendar.YEAR),
                        day.get(Calendar.MONTH) + 1,
                        day.get(Calendar.DAY_OF_MONTH)
                    )
                    val routinesForDay = routines.filter {
                        it.enabled && selectedDate.dayOfWeek.value in it.days
                    }
                    val routinesDoneCount = routinesForDay.count {
                        routineDoneKey(it.id, selectedDate) in routineDone
                    }
                    val routinesPending = routinesForDay
                        .filter { routineDoneKey(it.id, selectedDate) !in routineDone }
                        .sortedBy { it.deadline }
                    val overdueIds = if (dayOffset == 0) {
                        overdueRoutines(prefs).map { it.id }.toSet()
                    } else emptySet()
                    val nextRoutine = routinesPending.firstOrNull()
                    val routinePercent = if (routinesForDay.isEmpty()) null
                    else routinesDoneCount * 100 / routinesForDay.size
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(
                            percent = routinePercent,
                            centerLabel = "$routinesDoneCount de ${routinesForDay.size}"
                        )
                        Column(
                            Modifier.weight(1f).padding(start = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                if (dayOffset == 0) "rotininhas de hoje 𖹭"
                                else "rotininhas desse dia 𖹭",
                                color = DiaryBrown, fontSize = 23.sp, fontWeight = FontWeight.Medium
                            )
                            Text(
                                when {
                                    routinesForDay.isEmpty() ->
                                        "nenhuma rotininha marcada pra esse dia"
                                    routinesPending.isEmpty() ->
                                        "tudo concluído, pode respirar 𖹭"
                                    routinesPending.size == 1 ->
                                        "falta 1 rotininha"
                                    else ->
                                        "faltam ${routinesPending.size} rotininhas"
                                },
                                color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                            )
                            if (nextRoutine != null) {
                                Text(
                                    if (nextRoutine.id in overdueIds) {
                                        "atrasada: ${nextRoutine.title} · " +
                                            "era até às ${nextRoutine.deadline}"
                                    } else {
                                        "próxima: ${nextRoutine.title} · " +
                                            "até às ${nextRoutine.deadline}"
                                    },
                                    color = DiaryRose, fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold, lineHeight = 17.sp
                                )
                            } else if (routinesForDay.isEmpty() && dayOffset == 0) {
                                Text(
                                    "cria uma aqui embaixo que ela aparece aqui",
                                    color = DiaryRose, fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold, lineHeight = 17.sp
                                )
                            }
                            if (dayOffset == 0) {
                                val streak = routineStreak(prefs)
                                if (streak.days > 0 || streak.todayPending) {
                                    Text(
                                        when {
                                            streak.days == 0 ->
                                                "🔥 hoje pode ser o dia 1 da sequência"
                                            streak.todayDone ->
                                                "🔥 ${streak.days} " +
                                                    (if (streak.days == 1) "dia" else "dias") +
                                                    " seguidos de rotininhas 𖹭"
                                            else ->
                                                "🔥 ${streak.days} " +
                                                    (if (streak.days == 1) "dia" else "dias") +
                                                    " seguidos · hoje ainda dá"
                                        },
                                        color = DiaryRose, fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (dayOffset == 0 && remaining > 0) {
                                Text(
                                    if (remaining == 1) {
                                        "na lista, falta 1 metinha"
                                    } else {
                                        "na lista, faltam $remaining metinhas"
                                    },
                                    color = DiaryMuted, fontSize = 11.sp
                                )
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
                                        updateLittleWidgets(context)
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

        if (dayOffset == 0) {
            item {
                DiaryCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "rotinas de todo dia 𖹭",
                                color = DiaryBrown, fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "nascem de novo em cada dia marcado. passou do " +
                                    "horário sem concluir, os apps escolhidos ficam " +
                                    "quietinhos até você concluir",
                                color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                            )
                        }
                        TextButton(onClick = { openRoutineEditor(null) }) {
                            Text("+ rotina", color = DiaryRose, fontSize = 13.sp)
                        }
                    }
                    if (routines.isEmpty()) {
                        Text(
                            "nenhuma rotininha ainda ✿ ex.: lavar o cabelo, " +
                                "estudar chinês...",
                            color = DiaryMuted, fontSize = 12.sp
                        )
                    } else {
                        if (!prefs.getBoolean("blocking_enabled", false)) {
                            Text(
                                "a pausa tá desligada: sem ela, a rotina rende " +
                                    "pacotinho, mas não bloqueia os apps",
                                color = DiaryRose, fontSize = 11.sp, lineHeight = 15.sp
                            )
                        }
                        val today = java.time.LocalDate.now()
                        val overdueIds = overdueRoutines(prefs).map { it.id }.toSet()
                        routines.forEach { routine ->
                            val doneToday =
                                routineDoneKey(routine.id, today) in routineDone
                            val isToday = today.dayOfWeek.value in routine.days
                            Column(
                                Modifier.fillMaxWidth()
                                    .border(1.dp, DiaryLine, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        routine.title,
                                        color = DiaryBrown, fontSize = 15.sp,
                                        textDecoration = if (doneToday) {
                                            TextDecoration.LineThrough
                                        } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DifficultyPill(routine.difficulty)
                                }
                                Text(
                                    "${routineDaysLabel(routine.days)} · " +
                                        "até às ${routine.deadline}",
                                    color = DiaryMuted, fontSize = 11.sp
                                )
                                Text(
                                    if (routine.blockPackages.isEmpty()) {
                                        "sem bloqueio, só pacotinho"
                                    } else {
                                        "bloqueia: " + routine.blockPackages
                                            .joinToString(" · ") { pkg ->
                                                routineAppLabel(routineApps, pkg)
                                            }
                                    },
                                    color = DiaryMuted, fontSize = 11.sp
                                )
                                Text(
                                    when {
                                        !routine.enabled -> "pausada, sem cobrança"
                                        doneToday -> "concluída hoje 𖹭"
                                        !isToday -> "hoje não é dia dela"
                                        routine.id in overdueIds ->
                                            "atrasada: os apps ficam quietinhos " +
                                                "até você concluir"
                                        else -> "pra hoje, até às ${routine.deadline}"
                                    },
                                    color = if (routine.id in overdueIds &&
                                        routine.enabled && !doneToday
                                    ) DiaryRose else DiaryMuted,
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (routine.enabled && isToday && !doneToday) {
                                        TextButton(onClick = {
                                            if (completeRoutineToday(prefs, routine.id)) {
                                                goals = loadGoals(prefs)
                                                packQueue = loadPendingPackQueue(prefs)
                                                routineDone = loadRoutineDone(prefs)
                                                updateLittleWidgets(context)
                                            }
                                        }) {
                                            Text(
                                                "concluí 𖹭", color = DiaryRose,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    TextButton(onClick = { openRoutineEditor(routine) }) {
                                        Text("editar", color = DiaryMuted, fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        saveRoutines(
                                            prefs,
                                            routines.map {
                                                if (it.id == routine.id) {
                                                    it.copy(enabled = !it.enabled)
                                                } else it
                                            }
                                        )
                                        routines = loadRoutines(prefs)
                                    }) {
                                        Text(
                                            if (routine.enabled) "pausar" else "retomar",
                                            color = DiaryMuted, fontSize = 12.sp
                                        )
                                    }
                                    TextButton(onClick = {
                                        saveRoutines(
                                            prefs,
                                            routines.filterNot { it.id == routine.id }
                                        )
                                        routines = loadRoutines(prefs)
                                    }) {
                                        Text("apagar", color = DiaryMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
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

        item {
            DiaryCard {
                Text("seus cards moram no binder 𖹭", color = DiaryBrown, fontSize = 14.sp)
                Text(
                    "coleção, wishlist e o binder decorável ficam na abinha binder, aqui embaixo",
                    color = DiaryMuted, fontSize = 12.sp, lineHeight = 17.sp
                )
            }
        }
    }

    if (showRoutineEditor) {
        val validDeadline = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
            .matches(routineDeadline)
        val canSave = routineTitle.isNotBlank() && routineDays.isNotEmpty() &&
            validDeadline
        AlertDialog(
            onDismissRequest = { showRoutineEditor = false },
            title = {
                Text(
                    if (editingRoutineId == null) "nova rotininha 𖹭"
                    else "editar rotininha 𖹭",
                    color = DiaryBrown
                )
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = routineTitle,
                        onValueChange = { routineTitle = it },
                        label = { Text("rotina", color = DiaryMuted, fontSize = 11.sp) },
                        placeholder = { Text("ex.: lavar o cabelo", color = DiaryRose) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = diaryFieldColors()
                    )
                    Text("dias da semana", color = DiaryBrown, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ROUTINE_DAY_CHIPS.forEach { (day, label) ->
                            val active = day in routineDays
                            Box(
                                Modifier.weight(1f).clip(CircleShape)
                                    .background(
                                        if (active) DiaryRoseSoft else Color.White,
                                        CircleShape
                                    )
                                    .border(1.dp, DiaryLine, CircleShape)
                                    .clickable {
                                        routineDays = if (active) {
                                            routineDays - day
                                        } else routineDays + day
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    color = if (active) DiaryRose else DiaryMuted,
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = routineDeadline,
                            onValueChange = {
                                routineDeadline = it
                                    .filter { c -> c.isDigit() || c == ':' }.take(5)
                            },
                            label = {
                                Text("concluir até às", color = DiaryMuted, fontSize = 11.sp)
                            },
                            placeholder = { Text("20:00", color = DiaryRose) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            ),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = diaryFieldColors()
                        )
                        DifficultyChips(selected = routineDifficulty) {
                            routineDifficulty = it
                        }
                    }
                    Text(
                        "se passar do horário sem concluir, esses apps ficam " +
                            "quietinhos até você concluir (dá pra concluir na " +
                            "própria telinha da pausa). nenhum app = sem bloqueio",
                        color = DiaryMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    Text(
                        "bloqueia: " + if (routinePackages.isEmpty()) {
                            "nenhum app"
                        } else {
                            routinePackages.joinToString(" · ") { pkg ->
                                routineAppLabel(routineApps, pkg)
                            }
                        },
                        color = DiaryRose, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = routineSearch,
                        onValueChange = { routineSearch = it },
                        placeholder = {
                            Text("pesquisar aplicativo...", color = DiaryRose)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = diaryFieldColors()
                    )
                    val filteredApps = routineApps.filter { app ->
                        app.label.contains(routineSearch.trim(), ignoreCase = true) ||
                            app.packageName.contains(
                                routineSearch.trim(), ignoreCase = true
                            )
                    }
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    routinePackages =
                                        if (app.packageName in routinePackages) {
                                            routinePackages - app.packageName
                                        } else routinePackages + app.packageName
                                }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = app.packageName in routinePackages,
                                    onCheckedChange = { checked ->
                                        routinePackages = if (checked) {
                                            routinePackages + app.packageName
                                        } else routinePackages - app.packageName
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = DiaryRose
                                    )
                                )
                                Text(app.label, color = DiaryBrown, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        val editingId = editingRoutineId
                        if (editingId != null) {
                            saveRoutines(
                                prefs,
                                routines.map { routine ->
                                    if (routine.id == editingId) {
                                        routine.copy(
                                            title = routineTitle.trim(),
                                            days = routineDays,
                                            deadline = routineDeadline,
                                            difficulty = routineDifficulty,
                                            blockPackages = routinePackages
                                        )
                                    } else routine
                                }
                            )
                        } else {
                            addRoutine(
                                prefs,
                                title = routineTitle,
                                days = routineDays,
                                deadline = routineDeadline,
                                difficulty = routineDifficulty,
                                blockPackages = routinePackages
                            )
                        }
                        routines = loadRoutines(prefs)
                        showRoutineEditor = false
                    }
                ) { Text("guardar rotina 𖹭", color = DiaryRose) }
            },
            dismissButton = {
                TextButton(onClick = { showRoutineEditor = false }) {
                    Text("deixa quieto", color = DiaryMuted)
                }
            },
            containerColor = Color.White
        )
    }
}

/** os diazinhos da rotina, de domingo a sábado (1 = segunda ... 7 = domingo). */
private val ROUTINE_DAY_CHIPS = listOf(
    7 to "D", 1 to "S", 2 to "T", 3 to "Q", 4 to "Q", 5 to "S", 6 to "S"
)

private fun routineDaysLabel(days: Set<Int>): String {
    if (days.size == 7) return "todo dia"
    val names = mapOf(
        1 to "seg", 2 to "ter", 3 to "qua", 4 to "qui",
        5 to "sex", 6 to "sáb", 7 to "dom"
    )
    return days.sorted().joinToString(" · ") { names[it] ?: it.toString() }
}

private data class RoutineAppOption(val packageName: String, val label: String)

/** os apps que dá pra escolher pra rotina bloquear (nunca o little pause). */
private fun routineAppOptions(context: Context): List<RoutineAppOption> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, 0).mapNotNull { info ->
        val pkg = info.activityInfo.packageName
        if (pkg == context.packageName) null
        else RoutineAppOption(pkg, info.loadLabel(context.packageManager).toString())
    }.distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale("pt", "BR")) }
}

private fun routineAppLabel(apps: List<RoutineAppOption>, packageName: String): String =
    apps.firstOrNull { it.packageName == packageName }?.label
        ?: if (packageName == "com.twitter.android") "X (twitter)" else packageName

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
internal fun Binder(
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
        GoalDifficulty.Facil -> Color(0xFFEAF2EC) to Color(0xFF718A78)
        GoalDifficulty.Media -> DiaryRoseSoft to DiaryRose
        GoalDifficulty.Dificil -> Color(0xFFF0EBF5) to Color(0xFF8A7A9E)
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
internal fun WishlistHeart(active: Boolean, onClick: () -> Unit) {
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
internal fun LazyListScope.wishlistSection(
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
