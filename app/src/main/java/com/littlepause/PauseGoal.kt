package com.littlepause

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * a metinha automática da pausa 𖹭
 *
 * cada período programado de cada horário ativo (ex.: o X das
 * 22:00 às 11:00) que termina sem ela clicar em "continuar por
 * 1 minutinho" bate uma metinha sozinho e rende 1 pacotinho
 * (dificuldade média). vale pra qualquer horário/app programado
 * em block_schedules_json; limite diário e o bloqueio antigo
 * (blocked_apps) ficam de fora, porque não têm um "período" com
 * começo e fim pra premiar.
 *
 * como a gente sabe, sem duplicar e sem farm retroativo:
 * - o clique de furar marca o(s) período(s) ativo(s) daquele app
 *   naquele momento como "furado" (markPauseGoalEscape, chamado
 *   pelo registerEscape do serviço);
 * - a checagem (checkPauseGoals) roda no polling do serviço e ao
 *   abrir o app, e premia período encerrado que não foi furado;
 * - cada período tem chave própria (horário + data em que ele
 *   começou) guardada nas prefs, então premiar é uma vez só;
 * - "pause_goal_since" guarda quando o recurso estreou (primeira
 *   checagem com a pausa ligada): só período que termina depois
 *   disso pode premiar, nada de pacotinho pelo passado;
 * - a janela de recuperação é de 48 h: celular desligado na hora
 *   em que o período acaba não perde o pacotinho, mas período
 *   mais velho que isso não volta pra cobrar;
 * - horário criado no meio do período não premia aquele período
 *   (o id do horário é o instante em que ele nasceu): nada de
 *   criar uma pausa que "acaba daqui a 1 minuto" pra farmar.
 *
 * e se ela desligar a pausa no meio? se a checagem observar a
 * pausa desligada com um período em andamento, aquele período
 * fica marcado como "desligado" e não premia, mesmo se ela
 * religar depois. período que já acabou só premia se a pausa
 * estiver ligada na checagem ou se ela estava ligada pertinho
 * do fim (tolerância de 5 min, pelo batimento abaixo). o que a
 * gente não enxerga: desligar e religar tudo dentro da mesma
 * sessão do app, sem fechar e reabrir — aí o período premia,
 * porque celular desligado e pausa desligada têm a mesma cara
 * pra quem só olha de fora, e a recuperação de 48 h vale mais.
 *
 * tudo roda na thread principal (polling do serviço, clique do
 * overlay e abertura do app), então não tem corrida entre
 * marcar furado e premiar.
 */

private const val PAUSE_GOAL_SINCE_KEY = "pause_goal_since"
private const val PAUSE_GOAL_PERIODS_KEY = "pause_goal_periods_json"
private const val PAUSE_GOAL_LAST_ON_KEY = "pause_goal_last_on_at"

/** até onde a checagem volta pra recuperar período encerrado. */
private const val PAUSE_GOAL_RECOVERY_MS = 48L * 60 * 60 * 1000

/** registros de período mais velhos que isso são esquecidos. */
private const val PAUSE_GOAL_KEEP_MS = 7L * 24 * 60 * 60 * 1000

/** pausa ligada até 5 min antes do fim ainda conta como ligada no fim. */
private const val PAUSE_GOAL_END_GRACE_MS = 5L * 60 * 1000

/** horário criado até 2 min depois do começo ainda vale praquele período. */
private const val PAUSE_GOAL_CREATED_GRACE_MS = 2L * 60 * 1000

private const val STATUS_ESCAPED = "furado"
private const val STATUS_AWARDED = "premiado"
private const val STATUS_TURNED_OFF = "desligado"

private data class PauseSchedule(
    val id: Long,
    val startMinute: Int,
    val endMinute: Int,
    val days: Set<Int>,
    val packages: Set<String>
) {
    val startLabel: String get() = "%02d:%02d".format(startMinute / 60, startMinute % 60)
    val endLabel: String get() = "%02d:%02d".format(endMinute / 60, endMinute % 60)
}

private data class PausePeriod(
    val schedule: PauseSchedule,
    val key: String,
    val startMillis: Long,
    val endMillis: Long
)

/** os horários ativos de block_schedules_json, do jeitinho que o serviço lê. */
private fun readPauseSchedules(prefs: SharedPreferences): List<PauseSchedule> {
    val raw = runCatching { JSONArray(prefs.getString("block_schedules_json", "[]")) }
        .getOrNull() ?: return emptyList()
    return (0 until raw.length()).mapNotNull { index ->
        val item = raw.optJSONObject(index) ?: return@mapNotNull null
        if (!item.optBoolean("enabled", true)) return@mapNotNull null
        val id = item.optLong("id", 0L)
        if (id <= 0L) return@mapNotNull null
        val startMinute = parseMinuteOfDay(item.optString("start")) ?: return@mapNotNull null
        val endMinute = parseMinuteOfDay(item.optString("end")) ?: return@mapNotNull null
        // começo igual ao fim é "o dia todo" pro bloqueio, mas não tem
        // período com fim pra premiar (o editor nem deixa salvar assim)
        if (startMinute == endMinute) return@mapNotNull null
        val dayArray = item.optJSONArray("days") ?: return@mapNotNull null
        val days = (0 until dayArray.length())
            .mapNotNull { dayArray.optString(it).toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
        if (days.isEmpty()) return@mapNotNull null
        val packageArray = item.optJSONArray("packages") ?: return@mapNotNull null
        val packages = (0 until packageArray.length())
            .map { packageArray.optString(it) }
            .filter { it.isNotBlank() }
            .toSet()
        if (packages.isEmpty()) return@mapNotNull null
        PauseSchedule(id, startMinute, endMinute, days, packages)
    }
}

private fun parseMinuteOfDay(raw: String?): Int? {
    val parts = raw?.trim()?.split(":") ?: return null
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

/*
 * os períodos recentes de um horário: um por dia escolhido, com o
 * dia sendo o dia em que ele COMEÇA (o rabo depois da meia-noite
 * pertence à véspera, igualzinho ao isScheduledForPackage).
 * três dias pra trás cobrem a janela de recuperação de 48 h.
 */
private fun recentPeriods(schedule: PauseSchedule, nowMillis: Long): List<PausePeriod> {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return (3 downTo 0).mapNotNull { daysAgo ->
        val startDate: LocalDate = today.minusDays(daysAgo.toLong())
        if (startDate.dayOfWeek.value !in schedule.days) return@mapNotNull null
        val start = startDate.atTime(schedule.startMinute / 60, schedule.startMinute % 60)
        val endDate = if (schedule.endMinute > schedule.startMinute) startDate
        else startDate.plusDays(1)
        val end = endDate.atTime(schedule.endMinute / 60, schedule.endMinute % 60)
        PausePeriod(
            schedule = schedule,
            key = "s${schedule.id}@$startDate",
            startMillis = start.atZone(zone).toInstant().toEpochMilli(),
            endMillis = end.atZone(zone).toInstant().toEpochMilli()
        )
    }
}

/** o livrinho dos períodos: chave -> {s: situação, e: quando terminou}. */
private fun loadPausePeriodRecords(prefs: SharedPreferences): JSONObject =
    runCatching { JSONObject(prefs.getString(PAUSE_GOAL_PERIODS_KEY, "{}") ?: "{}") }
        .getOrNull() ?: JSONObject()

private fun putPausePeriodRecord(records: JSONObject, period: PausePeriod, status: String) {
    records.put(period.key, JSONObject().put("s", status).put("e", period.endMillis))
}

/** esquece registro velho pra o livrinho não crescer pra sempre. */
private fun prunePausePeriodRecords(records: JSONObject, nowMillis: Long): Boolean {
    val cutoff = nowMillis - PAUSE_GOAL_KEEP_MS
    val stale = records.keys().asSequence()
        .filter { key -> (records.optJSONObject(key)?.optLong("e", 0L) ?: 0L) < cutoff }
        .toList()
    stale.forEach { records.remove(it) }
    return stale.isNotEmpty()
}

/**
 * ela clicou em "continuar por 1 minutinho": marca como furado
 * todo período ativo daquele app agora. se a telinha apareceu só
 * por limite diário (sem período ativo), nada é marcado — o
 * limite diário não entra nessa metinha.
 */
internal fun markPauseGoalEscape(
    prefs: SharedPreferences,
    appPackage: String?,
    nowMillis: Long = System.currentTimeMillis()
) {
    if (appPackage.isNullOrBlank()) return
    val records = loadPausePeriodRecords(prefs)
    var changed = prunePausePeriodRecords(records, nowMillis)
    readPauseSchedules(prefs)
        .filter { appPackage in it.packages }
        .flatMap { recentPeriods(it, nowMillis) }
        .filter { nowMillis >= it.startMillis && nowMillis < it.endMillis }
        .forEach { period ->
            if (records.optJSONObject(period.key)?.optString("s") != STATUS_ESCAPED) {
                putPausePeriodRecord(records, period, STATUS_ESCAPED)
                changed = true
            }
        }
    if (!changed && prefs.getLong(PAUSE_GOAL_SINCE_KEY, 0L) > 0L) return
    val editor = prefs.edit()
    // furar só acontece com a pausa ligada: se o recurso ainda não
    // tinha estreado, ele estreia aqui, e esse período já nasce furado
    if (prefs.getLong(PAUSE_GOAL_SINCE_KEY, 0L) == 0L) {
        editor.putLong(PAUSE_GOAL_SINCE_KEY, nowMillis)
    }
    if (changed) editor.putString(PAUSE_GOAL_PERIODS_KEY, records.toString())
    editor.apply()
}

/**
 * confere os períodos encerrados e bate a metinha dos que ela
 * atravessou sem furar, com 1 pacotinho médio pra cada um.
 * devolve quantos pacotinhos nasceram nessa checagem.
 */
internal fun checkPauseGoals(
    prefs: SharedPreferences,
    nowMillis: Long = System.currentTimeMillis()
): Int {
    val blockingOn = prefs.getBoolean("blocking_enabled", false)
    var since = prefs.getLong(PAUSE_GOAL_SINCE_KEY, 0L)
    if (since == 0L) {
        // o recurso estreia na primeira checagem com a pausa ligada;
        // com ela desligada, nem estreia nem marca nada
        if (!blockingOn) return 0
        since = nowMillis
        prefs.edit()
            .putLong(PAUSE_GOAL_SINCE_KEY, since)
            .putLong(PAUSE_GOAL_LAST_ON_KEY, nowMillis)
            .apply()
        return 0
    }

    // batimento: última vez que a checagem viu a pausa ligada.
    // é ele que conta, depois, se ela estava ligada no fim do período
    val lastOn = prefs.getLong(PAUSE_GOAL_LAST_ON_KEY, 0L)
    val heartbeatDue = blockingOn && nowMillis - lastOn >= 60_000L

    val records = loadPausePeriodRecords(prefs)
    var recordsChanged = prunePausePeriodRecords(records, nowMillis)
    val awarded = mutableListOf<PausePeriod>()

    readPauseSchedules(prefs).forEach { schedule ->
        recentPeriods(schedule, nowMillis).forEach { period ->
            // horário criado no meio do período não premia esse período
            if (period.startMillis < schedule.id - PAUSE_GOAL_CREATED_GRACE_MS) return@forEach
            // só período que termina depois que o recurso estreou
            if (period.endMillis <= since) return@forEach
            // já resolvido (furado, premiado ou desligado): nunca de novo
            if (records.has(period.key)) return@forEach
            when {
                period.endMillis <= nowMillis -> {
                    // encerrado há mais de 48 h: passou, sem pacotinho
                    if (period.endMillis < nowMillis - PAUSE_GOAL_RECOVERY_MS) return@forEach
                    if (blockingOn || lastOn >= period.endMillis - PAUSE_GOAL_END_GRACE_MS) {
                        putPausePeriodRecord(records, period, STATUS_AWARDED)
                        awarded += period
                    } else {
                        // acabou com a pausa desligada (e desligada desde
                        // antes do fim): sem prêmio, e fica resolvido
                        putPausePeriodRecord(records, period, STATUS_TURNED_OFF)
                    }
                    recordsChanged = true
                }
                period.startMillis <= nowMillis && !blockingOn -> {
                    // desligou a pausa no meio do período: esse não premia,
                    // mesmo se religar antes do fim
                    putPausePeriodRecord(records, period, STATUS_TURNED_OFF)
                    recordsChanged = true
                }
                // em andamento com a pausa ligada, ou ainda no futuro:
                // nada a fazer, a próxima checagem resolve
            }
        }
    }

    if (recordsChanged || heartbeatDue) {
        val editor = prefs.edit()
        if (recordsChanged) editor.putString(PAUSE_GOAL_PERIODS_KEY, records.toString())
        if (heartbeatDue) editor.putLong(PAUSE_GOAL_LAST_ON_KEY, nowMillis)
        editor.apply()
    }

    if (awarded.isEmpty()) return 0

    // primeiro o livrinho (acima), depois a metinha e o pacotinho:
    // se algo morrer no meio, perde um pacotinho, mas nunca duplica
    val goals = loadGoals(prefs).toMutableList()
    var nextId = maxOf(nowMillis, (goals.maxOfOrNull { it.id } ?: 0L) + 1)
    awarded.sortedBy { it.endMillis }.forEach { period ->
        goals += LittleGoal(
            id = nextId++,
            title = "pausa das ${period.schedule.startLabel} " +
                "às ${period.schedule.endLabel} sem furar 𖹭",
            done = true,
            // doneAt é a hora da checagem (no serviço, até 1 min depois
            // do fim): assim a metinha aparece no dia em que ela abre
            // o app, mesmo quando o pacotinho foi recuperado depois
            doneAt = nowMillis,
            difficulty = GoalDifficulty.Media
        )
    }
    saveGoals(prefs, goals)
    awarded.forEach { enqueuePendingPack(prefs, GoalDifficulty.Media) }
    return awarded.size
}
