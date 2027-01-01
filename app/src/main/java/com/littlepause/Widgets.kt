package com.littlepause

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate

/*
 * os widgetzinhos da tela inicial 𖹭
 *
 * três, no estilo reminders da referência dela: cartão
 * branco bem arredondado, emoji no topo esquerdo, número
 * grande no topo direito e checklist de círculos.
 * - rotininhas: número = quantas faltam hoje, lista das
 *   próximas com círculo vazio e concluídas riscadas
 * - água: número = copinhos tomados, círculos enchem
 * - sequência: número = dias seguidos, círculos da semana
 *
 * RemoteViews clássico, sem dependência nova. eles se
 * atualizam sozinhos a cada 30 min (o mínimo do Android) e
 * na hora quando ela mexe em água, conclui rotininha ou
 * abre pacotinho dentro do app (updateLittleWidgets).
 * tocar em qualquer um abre o app na aba certa.
 */

internal const val EXTRA_OPEN_TAB = "abrir_aba"
internal const val EXTRA_OPEN_DIET = "abrir_dietinha"

private fun openAppIntent(
    context: Context,
    tab: String,
    diet: Boolean = false
): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_TAB, tab)
        putExtra(EXTRA_OPEN_DIET, diet)
        // data única por destino: sem isso o Android reaproveita
        // o PendingIntent de um widget no outro
        data = android.net.Uri.parse("littlepause://widget/$tab/${if (diet) "dieta" else "app"}")
    }
    return PendingIntent.getActivity(
        context,
        (tab + diet).hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

private fun prefsOf(context: Context) =
    context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)

private fun struck(text: String): CharSequence =
    SpannableString(text).apply {
        setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(
            ForegroundColorSpan(Color.parseColor("#B8A6AE")),
            0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }

private fun routineWidgetViews(context: Context): RemoteViews {
    val prefs = prefsOf(context)
    val today = LocalDate.now()
    val done = loadRoutineDone(prefs)
    val todays = loadRoutines(prefs)
        .filter { it.enabled && today.dayOfWeek.value in it.days }
        .sortedBy { it.deadline }
    val pending = todays.filter { routineDoneKey(it.id, today) !in done }
    val finished = todays.filter { routineDoneKey(it.id, today) in done }
    val packs = loadPendingPacks(prefs)
    val views = RemoteViews(context.packageName, R.layout.widget_rotininhas)
    views.setTextViewText(R.id.widget_number, pending.size.toString())
    // pendentes primeiro, concluídas riscadas embaixo, 3 fileiras
    val rows = listOf(
        Triple(R.id.widget_row1, R.id.widget_row1_circle, R.id.widget_row1_text),
        Triple(R.id.widget_row2, R.id.widget_row2_circle, R.id.widget_row2_text),
        Triple(R.id.widget_row3, R.id.widget_row3_circle, R.id.widget_row3_text)
    )
    val items = (pending.map { it to false } + finished.map { it to true })
        .take(rows.size)
    rows.forEachIndexed { index, (rowId, circleId, textId) ->
        val item = items.getOrNull(index)
        if (item == null && todays.isNotEmpty()) {
            views.setViewVisibility(rowId, View.GONE)
        } else {
            views.setViewVisibility(rowId, View.VISIBLE)
            val (routine, isDone) = item ?: (null to false)
            views.setImageViewResource(
                circleId,
                if (isDone) R.drawable.widget_circulo_feito
                else R.drawable.widget_circulo_vazio
            )
            views.setTextViewText(
                textId,
                when {
                    routine == null -> "nenhuma rotininha hoje 𖹭"
                    isDone -> struck(routine.title)
                    else -> routine.title
                }
            )
        }
    }
    val extras = pending.size - items.count { !it.second }
    views.setTextViewText(
        R.id.widget_detail,
        buildString {
            if (extras > 0) append("+ $extras pra depois · ")
            append(
                when (packs) {
                    0 -> if (pending.isEmpty() && todays.isNotEmpty())
                        "tudo concluído 𖹭" else "sem pacotinho esperando"
                    1 -> "1 pacotinho esperando 𖹭"
                    else -> "$packs pacotinhos esperando 𖹭"
                }
            )
        }
    )
    views.setOnClickPendingIntent(
        R.id.widget_root, openAppIntent(context, "metas")
    )
    return views
}

private fun waterWidgetViews(context: Context): RemoteViews {
    val prefs = prefsOf(context)
    val cups = loadWaterOn(prefs, LocalDate.now().toString())
    val goal = loadWaterGoal(prefs)
    val views = RemoteViews(context.packageName, R.layout.widget_agua)
    views.setTextViewText(R.id.widget_number, cups.toString())
    val cupIds = listOf(
        R.id.widget_cup1, R.id.widget_cup2, R.id.widget_cup3, R.id.widget_cup4,
        R.id.widget_cup5, R.id.widget_cup6, R.id.widget_cup7, R.id.widget_cup8,
        R.id.widget_cup9, R.id.widget_cup10, R.id.widget_cup11, R.id.widget_cup12,
        R.id.widget_cup13, R.id.widget_cup14, R.id.widget_cup15, R.id.widget_cup16
    )
    cupIds.forEachIndexed { index, id ->
        views.setViewVisibility(id, if (index < goal) View.VISIBLE else View.GONE)
        views.setImageViewResource(
            id,
            if (index < cups) R.drawable.widget_circulo_agua
            else R.drawable.widget_circulo_vazio
        )
    }
    views.setTextViewText(
        R.id.widget_detail,
        when {
            cups >= goal -> "meta batida 𖹭"
            goal - cups == 1 -> "falta só 1 de $goal"
            else -> "faltam ${goal - cups} de $goal"
        }
    )
    views.setOnClickPendingIntent(
        R.id.widget_root, openAppIntent(context, "metas", diet = true)
    )
    return views
}

private fun streakWidgetViews(context: Context): RemoteViews {
    val prefs = prefsOf(context)
    val streak = routineStreak(prefs)
    val views = RemoteViews(context.packageName, R.layout.widget_sequencia)
    views.setTextViewText(R.id.widget_number, streak.days.toString())
    views.setTextViewText(
        R.id.widget_title,
        if (streak.days == 1) "dia seguido" else "dias seguidos"
    )
    // círculos dos últimos 7 dias, hoje por último
    val today = LocalDate.now()
    val routines = loadRoutines(prefs).filter { it.enabled }
    val done = loadRoutineDone(prefs)
    val dayIds = listOf(
        R.id.widget_day1, R.id.widget_day2, R.id.widget_day3, R.id.widget_day4,
        R.id.widget_day5, R.id.widget_day6, R.id.widget_day7
    )
    dayIds.forEachIndexed { index, id ->
        val date = today.minusDays((6 - index).toLong())
        val scheduled = routines.filter { routine ->
            date.dayOfWeek.value in routine.days &&
                (routine.createdAt <= 0L ||
                    java.time.Instant.ofEpochMilli(routine.createdAt)
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate() <= date)
        }
        val closed = scheduled.isNotEmpty() &&
            scheduled.all { routineDoneKey(it.id, date) in done }
        views.setImageViewResource(
            id,
            when {
                closed -> R.drawable.widget_circulo_dia
                date == today && scheduled.isNotEmpty() ->
                    R.drawable.widget_circulo_hoje
                else -> R.drawable.widget_circulo_vazio
            }
        )
    }
    views.setTextViewText(
        R.id.widget_detail,
        when {
            streak.todayDone -> "hoje já foi 𖹭"
            streak.todayPending && streak.days > 0 -> "hoje ainda dá 𖹭"
            streak.todayPending -> "hoje pode ser o dia 1"
            else -> "sem cobrança, no seu ritmo"
        }
    )
    views.setOnClickPendingIntent(
        R.id.widget_root, openAppIntent(context, "metas")
    )
    return views
}

class RotininhasWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        ids.forEach { manager.updateAppWidget(it, routineWidgetViews(context)) }
    }
}

class AguaWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        ids.forEach { manager.updateAppWidget(it, waterWidgetViews(context)) }
    }
}

class SequenciaWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        ids.forEach { manager.updateAppWidget(it, streakWidgetViews(context)) }
    }
}

/** chama quando algo muda dentro do app, pra tela inicial acompanhar. */
internal fun updateLittleWidgets(context: Context) {
    runCatching {
        val manager = AppWidgetManager.getInstance(context)
        listOf(
            RotininhasWidget::class.java to ::routineWidgetViews,
            AguaWidget::class.java to ::waterWidgetViews,
            SequenciaWidget::class.java to ::streakWidgetViews
        ).forEach { (provider, views) ->
            manager.getAppWidgetIds(ComponentName(context, provider))
                .forEach { manager.updateAppWidget(it, views(context)) }
        }
    }
}
