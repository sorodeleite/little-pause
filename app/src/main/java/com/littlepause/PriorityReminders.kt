package com.littlepause

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * lembrete prioridade máxima ⏰
 *
 * diferente do recadinho comum: no horário, ele abre uma tela
 * cheia por cima de tudo, com sonzinho de despertador e
 * vibração, e só sai quando ela confirma que tomou/fez (ou pede
 * uma soneca curtinha de 5 minutos). nasceu pro "ac" das 19:30,
 * mas serve pra qualquer lembrete que não pode passar batido.
 *
 * o alarme usa setAlarmClock (o despertador de verdade do
 * Android: exato, acorda o aparelho e não precisa da permissão
 * de alarme exato). a tela cheia vem por notificação de tela
 * cheia + abertura direta quando o app pode sobrepor.
 */

internal data class PriorityReminder(
    val id: Long,
    val title: String,
    /** horário do dia, "HH:mm". */
    val time: String,
    /** dias da semana, 1 = segunda ... 7 = domingo. */
    val days: Set<Int> = (1..7).toSet(),
    val enabled: Boolean = true,
    val createdAt: Long = 0L
)

private const val PRIORITY_KEY = "priority_reminders_json"
private const val PRIORITY_DONE_KEY = "priority_done_json"
private const val PRIORITY_SEEDED_KEY = "priority_ac_seeded"
private const val PRIORITY_DONE_KEEP_MS = 400L * 24 * 60 * 60 * 1000

/** soneca curtinha, em minutos. */
internal const val PRIORITY_SNOOZE_MINUTES = 5

internal fun loadPriorityReminders(
    prefs: android.content.SharedPreferences
): List<PriorityReminder> {
    val json = runCatching { JSONArray(prefs.getString(PRIORITY_KEY, "[]")) }
        .getOrNull() ?: JSONArray()
    return (0 until json.length()).mapNotNull { index ->
        val item = json.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("title").trim()
        val time = item.optString("time").trim()
        if (title.isEmpty() || !routineWindowValid("00:00", time) && time != "00:00") {
            return@mapNotNull null
        }
        val dayArray = item.optJSONArray("days") ?: JSONArray()
        val days = (0 until dayArray.length())
            .mapNotNull { dayArray.optString(it).toIntOrNull() }
            .filter { it in 1..7 }.toSet()
        PriorityReminder(
            id = item.optLong("id"),
            title = title,
            time = time,
            days = if (days.isEmpty()) (1..7).toSet() else days,
            enabled = item.optBoolean("enabled", true),
            createdAt = item.optLong("createdAt", 0L)
        )
    }
}

internal fun savePriorityReminders(
    prefs: android.content.SharedPreferences,
    reminders: List<PriorityReminder>
) {
    val json = JSONArray()
    reminders.forEach { reminder ->
        val dayArray = JSONArray()
        reminder.days.sorted().forEach { dayArray.put(it.toString()) }
        json.put(
            JSONObject()
                .put("id", reminder.id)
                .put("title", reminder.title)
                .put("time", reminder.time)
                .put("days", dayArray)
                .put("enabled", reminder.enabled)
                .put("createdAt", reminder.createdAt)
        )
    }
    prefs.edit().putString(PRIORITY_KEY, json.toString()).apply()
}

/**
 * o "ac" das 19:30 já nasce prontinho na primeira vez que ela abre
 * a seção (editável e pausável como qualquer outro). se ela apagar,
 * não volta sozinho: a sementinha só planta uma vez.
 */
internal fun seedAcReminder(prefs: android.content.SharedPreferences) {
    if (prefs.getBoolean(PRIORITY_SEEDED_KEY, false)) return
    prefs.edit().putBoolean(PRIORITY_SEEDED_KEY, true).apply()
    if (loadPriorityReminders(prefs).isNotEmpty()) return
    val now = System.currentTimeMillis()
    savePriorityReminders(
        prefs,
        listOf(
            PriorityReminder(
                id = now, title = "tomar o ac", time = "19:30",
                createdAt = now
            )
        )
    )
}

internal fun addPriorityReminder(
    prefs: android.content.SharedPreferences,
    title: String,
    time: String,
    days: Set<Int>,
    nowMillis: Long = System.currentTimeMillis()
): PriorityReminder? {
    val clean = title.trim()
    val cleanDays = days.filter { it in 1..7 }.toSet()
    if (clean.isEmpty() || cleanDays.isEmpty()) return null
    if (!Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$").matches(time.trim())) return null
    val reminders = loadPriorityReminders(prefs)
    val nextId = maxOf(nowMillis, (reminders.maxOfOrNull { it.id } ?: 0L) + 1)
    val reminder = PriorityReminder(
        id = nextId, title = clean, time = time.trim(),
        days = cleanDays, createdAt = nowMillis
    )
    savePriorityReminders(prefs, reminders + reminder)
    return reminder
}

/* o livrinho dos confirmados: "id@data" -> quando confirmou */
internal fun loadPriorityDone(
    prefs: android.content.SharedPreferences
): Map<String, Long> {
    val json = runCatching {
        JSONObject(prefs.getString(PRIORITY_DONE_KEY, "{}") ?: "{}")
    }.getOrNull() ?: JSONObject()
    return json.keys().asSequence()
        .associateWith { key -> json.optLong(key, 0L) }
        .filterValues { it > 0L }
}

internal fun priorityDoneKey(id: Long, date: LocalDate): String = "$id@$date"

internal fun confirmPriorityReminder(
    prefs: android.content.SharedPreferences,
    id: Long,
    nowMillis: Long = System.currentTimeMillis()
) {
    val today = Instant.ofEpochMilli(nowMillis)
        .atZone(ZoneId.systemDefault()).toLocalDate()
    val done = loadPriorityDone(prefs).toMutableMap()
    done[priorityDoneKey(id, today)] = nowMillis
    val json = JSONObject()
    done.filterValues { it >= nowMillis - PRIORITY_DONE_KEEP_MS }
        .forEach { (key, doneAt) -> json.put(key, doneAt) }
    prefs.edit().putString(PRIORITY_DONE_KEY, json.toString()).apply()
}

private fun priorityTimeMillis(
    reminder: PriorityReminder,
    date: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): Long {
    val parts = reminder.time.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
}

/**
 * quando o despertador toca de novo: hoje se ainda não passou e
 * não confirmou; se passou há pouco (até 3h) sem confirmar — o
 * celular tava desligado, por exemplo — toca daqui a pouquinho
 * em vez de esperar amanhã; senão, o próximo dia marcado.
 */
internal fun nextPriorityTrigger(
    prefs: android.content.SharedPreferences,
    reminder: PriorityReminder,
    nowMillis: Long = System.currentTimeMillis()
): Long? {
    if (!reminder.enabled) return null
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val done = loadPriorityDone(prefs)
    for (offset in 0..7) {
        val date = today.plusDays(offset.toLong())
        if (date.dayOfWeek.value !in reminder.days) continue
        if (priorityDoneKey(reminder.id, date) in done) continue
        val at = priorityTimeMillis(reminder, date, zone)
        if (at > nowMillis) return at
        if (offset == 0 && nowMillis - at <= 3 * 60 * 60 * 1000L &&
            reminder.createdAt <= at
        ) {
            return nowMillis + 5_000L
        }
    }
    return null
}

private fun priorityIntent(context: Context, reminder: PriorityReminder): PendingIntent {
    val intent = Intent(context, PriorityReminderReceiver::class.java)
        .setAction("com.littlepause.PRIORITY_REMINDER")
        .putExtra("priority_id", reminder.id)
    return PendingIntent.getBroadcast(
        context,
        ("priority-${reminder.id}").hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** agenda (ou cancela) o despertador de um lembrete prioridade máxima. */
internal fun schedulePriorityReminder(context: Context, reminder: PriorityReminder) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        ?: return
    val pending = priorityIntent(context, reminder)
    val prefs = context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
    val trigger = nextPriorityTrigger(prefs, reminder)
    if (trigger == null) {
        alarm.cancel(pending)
        return
    }
    val showIntent = PendingIntent.getActivity(
        context,
        ("priority-show-${reminder.id}").hashCode(),
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    runCatching {
        alarm.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, showIntent), pending)
    }.onFailure {
        runCatching {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        }
    }
}

/** reagenda todos (boot, atualização do app, abertura da tela). */
internal fun scheduleAllPriorityReminders(context: Context) {
    val prefs = context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
    seedAcReminder(prefs)
    loadPriorityReminders(prefs).forEach { schedulePriorityReminder(context, it) }
}

/** a soneca: toca de novo daqui a pouquinho, sem confirmar nada. */
internal fun snoozePriorityReminder(context: Context, reminder: PriorityReminder) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        ?: return
    val trigger = System.currentTimeMillis() + PRIORITY_SNOOZE_MINUTES * 60_000L
    runCatching {
        alarm.setAlarmClock(
            AlarmManager.AlarmClockInfo(trigger, null),
            priorityIntent(context, reminder)
        )
    }.onFailure {
        runCatching {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, priorityIntent(context, reminder))
        }
    }
}

class PriorityReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("priority_id", 0L)
        val prefs = context.getSharedPreferences(KeepAlive.PREFS, Context.MODE_PRIVATE)
        val reminder = loadPriorityReminders(prefs).firstOrNull { it.id == id }
            ?: return
        if (!reminder.enabled) return
        // já confirmou hoje (soneca atrasada, alarme duplicado): quieto
        val today = LocalDate.now()
        if (priorityDoneKey(id, today) in loadPriorityDone(prefs)) {
            schedulePriorityReminder(context, reminder)
            return
        }

        val alarmIntent = Intent(context, PriorityAlarmActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            .putExtra("priority_id", id)
        val fullScreen = PendingIntent.getActivity(
            context,
            ("priority-full-$id").hashCode(),
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        val channelId = "priority_reminders"
        manager.createNotificationChannel(
            NotificationChannel(
                channelId, "Prioridade máxima",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "despertador que só sai quando você confirma"
                setBypassDnd(true)
            }
        )
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_heart_notification)
            .setContentTitle("prioridade máxima ⏰")
            .setContentText(reminder.title)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .setOngoing(true)
            .build()
        runCatching { manager.notify(("priority-notif-$id").hashCode(), notification) }

        // com permissão de sobrepor, abre a tela direto também: a
        // notificação de tela cheia sozinha pode virar só um banner
        // se o Android tiver restringido a permissão
        if (Settings.canDrawOverlays(context)) {
            runCatching { context.startActivity(alarmIntent) }
        }
    }
}

/**
 * a telona do despertador: por cima de tudo, com som e vibração,
 * até ela confirmar que tomou/fez ou pedir soneca.
 */
class PriorityAlarmActivity : Activity() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var reminderId: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reminderId = intent.getLongExtra("priority_id", 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences(KeepAlive.PREFS, MODE_PRIVATE)
        val reminder = loadPriorityReminders(prefs).firstOrNull { it.id == reminderId }
        if (reminder == null) {
            finish()
            return
        }

        val rose = AndroidColor.rgb(233, 185, 201)
        val roseDeep = AndroidColor.rgb(190, 126, 150)
        val ink = AndroidColor.rgb(36, 36, 36)
        val muted = AndroidColor.rgb(139, 133, 137)

        fun text(value: String, size: Float, color: Int, top: Int = 0) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                setLineSpacing(0f, 1.25f)
                if (top > 0) setPadding(0, dp(top), 0, 0)
            }

        fun button(label: String, filled: Boolean, onClick: () -> Unit) =
            TextView(this).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT
                setTextColor(if (filled) ink else muted)
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    if (filled) setColor(rose)
                    else {
                        setColor(AndroidColor.WHITE)
                        setStroke(dp(1), AndroidColor.rgb(238, 231, 234))
                    }
                }
                setPadding(dp(26), dp(15), dp(26), dp(15))
                isClickable = true
                setOnClickListener { onClick() }
            }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(34), dp(28), dp(34), dp(28))
        }
        column.addView(text("★", 22f, roseDeep))
        column.addView(text("prioridade máxima ⏰", 15f, roseDeep, top = 8))
        column.addView(text(reminder.title, 32f, ink, top = 14))
        column.addView(
            text(
                "era às ${reminder.time} · confirma aqui pra eu parar de tocar 𖹭",
                13f, muted, top = 10
            )
        )
        column.addView(text("𖹭", 40f, rose, top = 22))

        val confirm = button("tomei / fiz 𖹭", filled = true) {
            confirmPriorityReminder(prefs, reminderId)
            schedulePriorityReminder(this, reminder)
            stopAlarm()
            finish()
        }
        column.addView(confirm, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(26)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        val snooze = button("soneca de $PRIORITY_SNOOZE_MINUTES min", filled = false) {
            snoozePriorityReminder(this, reminder)
            stopAlarm()
            finish()
        }
        column.addView(snooze, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(10)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        setContentView(FrameLayout(this).apply {
            setBackgroundColor(AndroidColor.WHITE)
            addView(
                column,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            )
        })

        startAlarm()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    @Deprecated("o voltar não dispensa o despertador")
    override fun onBackPressed() {
        // sem confirmar nem soneca, ele continua tocando: é o ponto
    }

    private fun startAlarm() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            play()
        }
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        val pattern = longArrayOf(0, 500, 300, 500, 300, 800, 600)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, 0),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM).build()
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopAlarm() {
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        manager.cancel(("priority-notif-$reminderId").hashCode())
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
