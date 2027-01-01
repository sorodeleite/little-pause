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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/*
 * a dietinha 𖹭
 *
 * recriada do zero, inspirada nos appzinhos fofos de dieta:
 * refeições do dia, calorias, peso com gráfico e meta suave.
 * mora dentro da aba metas, atrás de um cartãozinho, pra não
 * bagunçar as 4 abas combinadas.
 *
 * sem cobrança: nada de vermelho gritando, nada de meta cruel.
 * se o imc ficar baixinho, ela só recebe um carinho e um aviso
 * gentil. passos entram na mãozinha porque o sensor pediria
 * permissão nova pesada; a caloria gasta é só uma estimativa.
 *
 * o peso que já estava guardado (weight_current_kg e
 * weight_goal_kg) volta a morar aqui.
 */

private const val MEALS_KEY = "diet_meals_json"
private const val WEIGHT_HISTORY_KEY = "diet_weight_history_json"
private const val STEPS_KEY = "diet_steps_json"
private const val BURNED_KEY = "diet_burned_extra_json"
private const val HEIGHT_KEY = "diet_height_cm"
internal const val WATER_KEY = "diet_water_json"
internal const val WATER_GOAL_KEY = "diet_water_goal"

/** copinhos de água de um dia (0 se ainda não bebeu nenhum). */
internal fun loadWaterOn(prefs: SharedPreferences, date: String): Int =
    loadDayInt(prefs, WATER_KEY, date).coerceAtLeast(0)

internal fun saveWaterOn(prefs: SharedPreferences, date: String, cups: Int) {
    saveDayInt(prefs, WATER_KEY, date, cups.coerceAtLeast(0))
}

/** meta diária de copinhos, editável por ela (padrão 8). */
internal fun loadWaterGoal(prefs: SharedPreferences): Int =
    prefs.getInt(WATER_GOAL_KEY, 8).coerceIn(1, 16)

private data class MealEntry(
    val id: Long,
    val date: String,
    val meal: String,
    val name: String,
    val kcal: Int
)

private data class WeightEntry(val date: String, val kg: Float)

private val mealKinds = listOf(
    "cafe" to "café da manhã",
    "almoco" to "almoço",
    "jantar" to "jantar",
    "doces" to "docinhos"
)

private fun loadMeals(prefs: SharedPreferences): List<MealEntry> {
    val raw = runCatching { JSONArray(prefs.getString(MEALS_KEY, "[]")) }
        .getOrNull() ?: return emptyList()
    return (0 until raw.length()).mapNotNull { i ->
        val item = raw.optJSONObject(i) ?: return@mapNotNull null
        MealEntry(
            id = item.optLong("id"),
            date = item.optString("date"),
            meal = item.optString("meal"),
            name = item.optString("name"),
            kcal = item.optInt("kcal")
        )
    }
}

private fun saveMeals(prefs: SharedPreferences, meals: List<MealEntry>) {
    val json = JSONArray()
    meals.forEach {
        json.put(
            JSONObject()
                .put("id", it.id).put("date", it.date).put("meal", it.meal)
                .put("name", it.name).put("kcal", it.kcal)
        )
    }
    prefs.edit().putString(MEALS_KEY, json.toString()).apply()
}

private fun loadWeightHistory(prefs: SharedPreferences): List<WeightEntry> {
    val raw = runCatching { JSONArray(prefs.getString(WEIGHT_HISTORY_KEY, "[]")) }
        .getOrNull() ?: return emptyList()
    return (0 until raw.length()).mapNotNull { i ->
        val item = raw.optJSONObject(i) ?: return@mapNotNull null
        val kg = item.optDouble("kg", 0.0).toFloat()
        if (kg <= 0f) null else WeightEntry(item.optString("date"), kg)
    }.sortedBy { it.date }
}

private fun saveWeightHistory(prefs: SharedPreferences, history: List<WeightEntry>) {
    val json = JSONArray()
    history.forEach { json.put(JSONObject().put("date", it.date).put("kg", it.kg.toDouble())) }
    prefs.edit().putString(WEIGHT_HISTORY_KEY, json.toString()).apply()
}

private fun loadDayInt(prefs: SharedPreferences, key: String, date: String): Int =
    runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}").optInt(date, 0) }.getOrDefault(0)

private fun saveDayInt(prefs: SharedPreferences, key: String, date: String, value: Int) {
    val json = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }
        .getOrDefault(JSONObject())
    json.put(date, value)
    prefs.edit().putString(key, json.toString()).apply()
}

private fun parseDecimal(raw: String): Float? =
    raw.trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f }

private fun formatKg(kg: Float): String =
    if (kg % 1f == 0f) "${kg.toInt()} kg"
    else "%.1f kg".format(kg).replace('.', ',')

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DietScreen(prefs: SharedPreferences, onBack: () -> Unit) {
    val today = remember { LocalDate.now().toString() }
    var meals by remember { mutableStateOf(loadMeals(prefs)) }
    var history by remember { mutableStateOf(loadWeightHistory(prefs)) }
    var currentKg by remember {
        mutableStateOf(
            history.lastOrNull()?.kg
                ?: prefs.getFloat("weight_current_kg", 53f)
        )
    }
    var goalKg by remember {
        mutableStateOf(prefs.getFloat("weight_goal_kg", 0f).takeIf { it > 0f })
    }
    var heightCm by remember {
        mutableStateOf(prefs.getFloat(HEIGHT_KEY, 0f).takeIf { it > 0f })
    }
    var steps by remember { mutableStateOf(loadDayInt(prefs, STEPS_KEY, today)) }
    var burnedExtra by remember { mutableStateOf(loadDayInt(prefs, BURNED_KEY, today)) }
    var waterCups by remember { mutableStateOf(loadWaterOn(prefs, today)) }
    var waterGoal by remember { mutableStateOf(loadWaterGoal(prefs)) }
    val context = LocalContext.current

    var selectedMeal by remember { mutableStateOf("almoco") }
    var mealName by remember { mutableStateOf("") }
    var mealKcal by remember { mutableStateOf("") }
    var weightInput by remember { mutableStateOf("") }
    var goalInput by remember { mutableStateOf("") }
    var heightInput by remember { mutableStateOf("") }
    var stepsInput by remember { mutableStateOf("") }
    var burnedInput by remember { mutableStateOf("") }

    val todayMeals = meals.filter { it.date == today }
    val eaten = todayMeals.sumOf { it.kcal }
    // estimativa bem de leve: ~0,5 kcal por kg a cada 1000 passos
    val stepsKcal = (steps * currentKg * 0.0005f).toInt()
    val burned = stepsKcal + burnedExtra
    val bmi = heightCm?.let { h ->
        val m = h / 100f
        if (m > 0f) currentKg / (m * m) else null
    }
    val goalBmi = if (goalKg != null && heightCm != null) {
        val m = heightCm!! / 100f
        goalKg!! / (m * m)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize().gridPaper().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 34.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("dietinha 𖹭", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Medium)
                    Text("sem pressa e sem cobrança", color = Muted, fontSize = 11.sp)
                }
                TextButton(onClick = onBack) {
                    Text("‹ voltar", color = RoseDeep, fontSize = 13.sp)
                }
            }
        }

        item {
            SoftCard {
                SectionHeader(
                    title = "hoje 𖹭",
                    detail = "ingeridas $eaten kcal · gastas ~$burned kcal"
                )
                if (steps > 0) {
                    Text(
                        "$steps passinhos · ~$stepsKcal kcal deles",
                        color = Muted, fontSize = 12.sp
                    )
                }
                mealKinds.forEach { (kind, label) ->
                    val entries = todayMeals.filter { it.meal == kind }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            "${entries.sumOf { it.kcal }} kcal",
                            color = RoseDeep, fontSize = 12.sp
                        )
                    }
                    entries.forEach { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            Text(
                                entry.name.ifBlank { "comidinha" },
                                color = Muted, fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${entry.kcal}", color = Muted, fontSize = 12.sp)
                            TextButton(onClick = {
                                meals = meals.filterNot { it.id == entry.id }
                                saveMeals(prefs, meals)
                            }) { Text("tirar", color = RoseDeep, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }


        item {
            SoftCard {
                SectionHeader(
                    title = "copinhos de água 𖹭",
                    detail = "$waterCups de $waterGoal hoje" +
                        if (waterCups >= waterGoal) " · meta batida, que orgulho" else ""
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(waterGoal) { index ->
                        val filled = index < waterCups
                        Box(
                            modifier = Modifier.size(44.dp)
                                .background(
                                    if (filled) Sky else Sand,
                                    RoundedCornerShape(14.dp)
                                )
                                .border(
                                    1.dp,
                                    if (filled) Sky else Line,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    // tocar num vazio enche até ele; tocar num
                                    // cheio esvazia ele e os depois dele
                                    waterCups = if (filled) index else index + 1
                                    saveWaterOn(prefs, today, waterCups)
                                    updateLittleWidgets(context)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (filled) "💧" else "○",
                                fontSize = if (filled) 18.sp else 14.sp,
                                color = Muted
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("meta do dia:", color = Muted, fontSize = 12.sp)
                    TextButton(onClick = {
                        waterGoal = (waterGoal - 1).coerceAtLeast(1)
                        prefs.edit().putInt(WATER_GOAL_KEY, waterGoal).apply()
                        updateLittleWidgets(context)
                    }) { Text("−", color = RoseDeep, fontSize = 16.sp) }
                    Text("$waterGoal copinhos", color = Ink, fontSize = 12.sp)
                    TextButton(onClick = {
                        waterGoal = (waterGoal + 1).coerceAtMost(16)
                        prefs.edit().putInt(WATER_GOAL_KEY, waterGoal).apply()
                        updateLittleWidgets(context)
                    }) { Text("+", color = RoseDeep, fontSize = 16.sp) }
                }
            }
        }

        item {
            SoftCard {
                SectionHeader(title = "anotar comidinha", detail = "nome é opcional, caloria aproximada tá ótimo")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mealKinds.forEach { (kind, label) ->
                        Pill(
                            text = label.substringBefore(' '),
                            active = selectedMeal == kind,
                            onClick = { selectedMeal = kind }
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = mealName,
                        onValueChange = { mealName = it },
                        label = { Text("o que foi?", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mealKcal,
                        onValueChange = { mealKcal = it.filter { c -> c.isDigit() } },
                        label = { Text("kcal", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp)
                    )
                }
                CushionButton(
                    text = "anotar 𖹭",
                    container = Blush,
                    enabled = mealKcal.toIntOrNull() != null,
                    onClick = {
                        val kcal = mealKcal.toIntOrNull() ?: return@CushionButton
                        meals = meals + MealEntry(
                            id = System.currentTimeMillis(),
                            date = today,
                            meal = selectedMeal,
                            name = mealName.trim(),
                            kcal = kcal
                        )
                        saveMeals(prefs, meals)
                        mealName = ""
                        mealKcal = ""
                    }
                )
            }
        }

        item {
            SoftCard {
                SectionHeader(
                    title = "passinhos e gasto",
                    detail = "na mãozinha, sem permissão nova"
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = stepsInput,
                        onValueChange = { stepsInput = it.filter { c -> c.isDigit() } },
                        label = { Text("passos de hoje", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val value = stepsInput.toIntOrNull() ?: return@TextButton
                        steps = value
                        saveDayInt(prefs, STEPS_KEY, today, value)
                        stepsInput = ""
                    }) { Text("guardar", color = RoseDeep, fontSize = 12.sp) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = burnedInput,
                        onValueChange = { burnedInput = it.filter { c -> c.isDigit() } },
                        label = { Text("kcal gastas a mais", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val value = burnedInput.toIntOrNull() ?: return@TextButton
                        burnedExtra = value
                        saveDayInt(prefs, BURNED_KEY, today, value)
                        burnedInput = ""
                    }) { Text("guardar", color = RoseDeep, fontSize = 12.sp) }
                }
            }
        }

        item {
            SoftCard {
                SectionHeader(
                    title = "peso 𖹭",
                    detail = "agora: ${formatKg(currentKg)}" +
                        (goalKg?.let { " · rumo a ${formatKg(it)}, sem pressa" } ?: "")
                )
                if (history.size >= 2) {
                    WeightChart(history.takeLast(30))
                } else {
                    Text(
                        "anota o peso de vez em quando e o gráfico nasce aqui",
                        color = Muted, fontSize = 12.sp
                    )
                }
                if (bmi != null && bmi < 18.5f) {
                    Text(
                        "seu imc tá baixinho, cuida de você 𖹭 comer bem vem primeiro",
                        color = RoseDeep, fontSize = 12.sp
                    )
                }
                if (goalBmi != null && goalBmi < 18.5f) {
                    Text(
                        "essa meta deixaria o imc baixinho demais, que tal uma mais gentil?",
                        color = RoseDeep, fontSize = 12.sp
                    )
                }
                val diff = goalKg?.let { currentKg - it }
                if (diff != null && diff > 0.05f) {
                    val weeks = (diff / 0.35f).toInt().coerceAtLeast(1)
                    Text(
                        "ritmo suavecito: umas $weeks semaninhas, sem correria",
                        color = Muted, fontSize = 12.sp
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = weightInput,
                        onValueChange = { weightInput = it },
                        label = { Text("peso de hoje (kg)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val kg = parseDecimal(weightInput) ?: return@TextButton
                        currentKg = kg
                        prefs.edit().putFloat("weight_current_kg", kg).apply()
                        history = history.filterNot { it.date == today } +
                            WeightEntry(today, kg)
                        saveWeightHistory(prefs, history)
                        weightInput = ""
                    }) { Text("anotar", color = RoseDeep, fontSize = 12.sp) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        label = { Text("meta de peso (kg)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val kg = parseDecimal(goalInput) ?: return@TextButton
                        goalKg = kg
                        prefs.edit().putFloat("weight_goal_kg", kg).apply()
                        goalInput = ""
                    }) { Text("guardar", color = RoseDeep, fontSize = 12.sp) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = heightInput,
                        onValueChange = { heightInput = it },
                        label = { Text("altura (cm)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val cm = parseDecimal(heightInput) ?: return@TextButton
                        heightCm = cm
                        prefs.edit().putFloat(HEIGHT_KEY, cm).apply()
                        heightInput = ""
                    }) { Text("guardar", color = RoseDeep, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun WeightChart(entries: List<WeightEntry>) {
    val min = entries.minOf { it.kg }
    val max = entries.maxOf { it.kg }
    val range = (max - min).takeIf { it > 0.1f } ?: 1f
    Box(
        Modifier.fillMaxWidth().height(110.dp)
            .background(Blush.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .border(1.dp, Line, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stepX = if (entries.size > 1) size.width / (entries.size - 1) else size.width
            val points = entries.mapIndexed { i, entry ->
                Offset(
                    x = i * stepX,
                    y = size.height - ((entry.kg - min) / range) * size.height
                )
            }
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, RoseDeep, style = Stroke(width = 3f, cap = StrokeCap.Round))
            points.forEach { drawCircle(RoseDeep, radius = 4f, center = it) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatKg(entries.first().kg), color = Muted, fontSize = 11.sp)
        Text(formatKg(entries.last().kg), color = Muted, fontSize = 11.sp)
    }
}
