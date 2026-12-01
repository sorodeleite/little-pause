package com.littlepause

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class DailyUsageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences("little_pause", Context.MODE_PRIVATE)
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (prefs.getBoolean("daily_usage_report_enabled", true)) scheduleNext(context)
            return
        }
        if (intent?.action != ACTION_REPORT || !prefs.getBoolean("daily_usage_report_enabled", true)) return

        scheduleNext(context)
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val start = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val usageAllowed = hasUsageAccess(context)
        val totalMillis = if (usageAllowed) {
            val usageManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            calculateUniqueForegroundTime(usageManager, start, now)
        } else 0L

        if (usageAllowed) saveDailyTotal(prefs, today, totalMillis)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "little_pause_daily_summary"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(channelId, "Resumo diário", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        val isSunday = today.dayOfWeek == DayOfWeek.SUNDAY
        val title = if (isSunday) "little pause  ♡  seu resumo da semana" else "little pause  ♡  seu dia em números"
        val message = if (!usageAllowed) {
            "Ative o acesso ao uso nas configurações do Android para receber seu resumo de tempo de tela ♡"
        } else {
            val encouragement = dailyEncouragement(prefs, today, totalMillis)
            if (isSunday) {
                "$encouragement\n\n\${weeklySummary(prefs, today, totalMillis)}"
            } else {
                "Hoje você passou \${formatDuration(totalMillis)} no celular. $encouragement \${movieComparison(totalMillis)}"
            }
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notificationManager.notify(if (isSunday) 2201 else 2200, notification)
    }

    private fun saveDailyTotal(prefs: android.content.SharedPreferences, date: LocalDate, millis: Long) {
        val history = readHistory(prefs)
        history.put(date.toString(), millis.coerceAtLeast(0L))
        prefs.edit().putString("daily_screen_time_history", history.toString()).apply()
    }

    private fun readHistory(prefs: android.content.SharedPreferences): JSONObject =
        runCatching {
            JSONObject(prefs.getString("daily_screen_time_history", "{}") ?: "{}")
        }.getOrElse { JSONObject() }

    private fun dailyEncouragement(prefs: android.content.SharedPreferences, today: LocalDate, totalMillis: Long): String {
        val previous = readHistory(prefs).optLong(today.minusDays(1).toString(), -1L)
        if (previous >= 0L) {
            val difference = previous - totalMillis
            return when {
                difference >= 30 * 60_000L ->
                    "Você ficou \${formatDuration(difference)} a menos que ontem. Muito bem, cada pequeno passo conta! ♡"
                difference <= -30 * 60_000L ->
                    "Hoje acabou sendo um dia mais conectado que ontem. Tudo bem — amanhã é uma nova oportunidade, sem culpa. ☁"
                else -> "Seu tempo ficou bem parecido com o de ontem. Obrigada por cuidar um pouquinho de você hoje. ♡"
            }
        }
        return when {
            totalMillis < 2 * 60 * 60_000L -> "Você foi muito bem hoje! Um dia com bastante espaço para viver fora da tela. ♡"
            totalMillis < 4 * 60 * 60_000L -> "Muito bem! Você também reservou um bom tempinho para as coisas fora do celular. ✧"
            totalMillis < 6 * 60 * 60_000L -> "Um dia equilibrado também é feito de pequenas escolhas. Continue com carinho. ♡"
            totalMillis < 8 * 60 * 60_000L -> "Hoje teve bastante tempo de tela. Amanhã podemos tentar abrir um espacinho para outras coisas. ☁"
            else -> "Hoje o celular ocupou bastante espaço. Não precisa se cobrar — amanhã é uma nova chance de encontrar seu ritmo. ♡"
        }
    }

    private fun weeklySummary(prefs: android.content.SharedPreferences, today: LocalDate, todayMillis: Long): String {
        val history = readHistory(prefs)
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val lastMonday = thisMonday.minusWeeks(1)
        var thisWeek = 0L
        var lastWeek = 0L
        var previousDaysRecorded = 0

        for (offset in 0L..6L) {
            val date = lastMonday.plusDays(offset)
            val value = history.optLong(date.toString(), -1L)
            if (value >= 0L) {
                lastWeek += value
                previousDaysRecorded++
            }
        }
        for (offset in 0L..6L) {
            val date = thisMonday.plusDays(offset)
            thisWeek += if (date == today) todayMillis else history.optLong(date.toString(), 0L).coerceAtLeast(0L)
        }

        val heading = "Nesta semana, você passou \${formatDuration(thisWeek)} no celular."
        if (previousDaysRecorded < 7) {
            return "$heading Ainda estamos formando seu histórico — no próximo domingo a comparação com a semana anterior ficará completa. ♡"
        }

        val difference = thisWeek - lastWeek
        val percent = if (lastWeek > 0L) (kotlin.math.abs(difference) * 100 / lastWeek).toInt() else 0
        return when {
            difference < -5 * 60_000L ->
                "$heading São \${formatDuration(-difference)} a menos que na semana passada — uma redução de $percent%. Você está encontrando seu ritmo, parabéns! ♡"
            difference > 5 * 60_000L ->
                "$heading Foram \${formatDuration(difference)} a mais que na semana passada (+$percent%). Sem culpa: observe o que mudou e escolha um pequeno ajuste para a próxima semana. ☁"
            else ->
                "$heading Seu tempo ficou praticamente estável em relação à semana passada. Consistência também é progresso. ♡"
        }
    }

    private fun calculateUniqueForegroundTime(usageManager: UsageStatsManager, start: Long, end: Long): Long {
        val events = usageManager.queryEvents(start, end)
        val activeActivities = mutableSetOf<String>()
        var activeSince: Long? = null
        var total = 0L
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val packageName = event.packageName ?: continue
            val activityKey = "$packageName/\${event.className.orEmpty()}"
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val wasInactive = activeActivities.isEmpty()
                    activeActivities.add(activityKey)
                    if (wasInactive && activeActivities.isNotEmpty()) activeSince = event.timeStamp.coerceIn(start, end)
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    activeActivities.remove(activityKey)
                    if (activeActivities.isEmpty()) {
                        activeSince?.let { since ->
                            total += (event.timeStamp.coerceIn(start, end) - since).coerceAtLeast(0L)
                        }
                        activeSince = null
                    }
                }
            }
        }
        if (activeActivities.isNotEmpty()) activeSince?.let { total += (end - it).coerceAtLeast(0L) }
        return total.coerceAtMost(end - start)
    }

    private fun scheduleNext(context: Context) {
        val intent = Intent(context, DailyUsageReceiver::class.java).setAction(ACTION_REPORT)
        val pending = PendingIntent.getBroadcast(context, 2200, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val now = java.time.ZonedDateTime.now()
        var next = now.toLocalDate().atTime(22, 0).atZone(now.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }

    private fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        return appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName) == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun formatDuration(millis: Long): String {
        val minutes = (millis / 60_000L).toInt()
        val hours = minutes / 60
        val remainder = minutes % 60
        return when {
            hours > 0 && remainder > 0 -> "\${hours}h\${remainder.toString().padStart(2, '0')}"
            hours > 0 -> "\${hours}h"
            else -> "$minutes min"
        }
    }

    private fun movieComparison(millis: Long): String {
        val minutes = (millis / 60_000L).toInt()
        val movies = minutes / 100
        val remainder = minutes % 100
        return when {
            movies > 0 && remainder > 0 -> "Nesse tempo, você podia ter assistido a $movies \${if (movies == 1) "filme" else "filmes"} de 1h40 e ainda sobrariam $remainder min de outro!"
            movies > 0 -> "Nesse tempo, você podia ter assistido a $movies \${if (movies == 1) "filme" else "filmes"} de aproximadamente 1h40!"
            minutes >= 10 -> "Isso daria para assistir a $minutes min de um filme — quase \${(minutes * 100 / 100)}% de um filme de 1h40!"
            else -> "Foi menos de 10 min de tela hoje. Que tal continuar nesse ritmo gentil? ♡"
        }
    }

    companion object {
        const val ACTION_REPORT = "com.littlepause.DAILY_USAGE_REPORT"
    }
}
