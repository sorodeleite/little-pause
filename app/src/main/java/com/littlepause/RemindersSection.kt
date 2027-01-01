package com.littlepause

import android.Manifest
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** os little reminders, morando na aba pausas desde a reorganização. */
@Composable
internal fun RemindersSection(prefs: SharedPreferences) {
    val context = LocalContext.current
    var reminders by remember { mutableStateOf(loadReminders(prefs)) }
    var showEditor by remember { mutableStateOf(false) }
    var reminderTitle by remember { mutableStateOf("") }
    var reminderTime by remember { mutableStateOf("21:00") }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SectionHeader(
            title = "little reminders  𖹭",
            detail = "recadinhos para acompanhar seu dia",
            action = {
                TextButton(onClick = { showEditor = true }) {
                    Text("+ novo", color = RoseDeep, fontSize = 12.sp)
                }
            }
        )
        if (reminders.isEmpty()) {
            SoftCard {
                Text("nenhum recadinho ainda", color = Ink, fontSize = 13.sp)
                Text("adicione uma mensagem e um horário 𖹭", color = Muted, fontSize = 11.sp)
            }
        } else {
            reminders.forEach { reminder ->
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            reminder.title, color = Ink, fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = reminder.enabled,
                            onCheckedChange = { enabled ->
                                val updated = reminder.copy(enabled = enabled)
                                reminders = reminders.map {
                                    if (it.id == reminder.id) updated else it
                                }
                                saveReminders(prefs, reminders)
                                scheduleReminder(context, updated)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Paper, checkedTrackColor = Rose
                            )
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            reminder.time, color = Ink, fontSize = 30.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(prettyReminderDate(reminder.date), color = Muted, fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (reminder.enabled) "lembrete ativado 𖹭" else "pausado",
                            color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            cancelReminder(context, reminder.id)
                            reminders = reminders.filterNot { it.id == reminder.id }
                            saveReminders(prefs, reminders)
                        }) { Text("remover", color = Muted, fontSize = 10.sp) }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = Paper,
            shape = RoundedCornerShape(24.dp),
            title = { Text("um recadinho para você 𖹭", color = Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        placeholder = { Text("ex.: hora de se arrumar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reminderTime,
                        onValueChange = {
                            reminderTime = it.filter { c -> c.isDigit() || c == ':' }.take(5)
                        },
                        label = { Text("horário (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("hoje: ${todayLabel()}", color = Muted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = reminderTitle.trim()
                    val valid = reminderTime.matches(Regex("([01]?[0-9]|2[0-3]):[0-5][0-9]"))
                    if (title.isNotEmpty() && valid) {
                        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        val item = PauseReminder(
                            id = System.currentTimeMillis(),
                            title = title,
                            date = java.time.LocalDate.now().toString(),
                            time = reminderTime.padStart(5, '0'),
                            enabled = true
                        )
                        reminders = reminders + item
                        saveReminders(prefs, reminders)
                        scheduleReminder(context, item)
                        reminderTitle = ""
                        reminderTime = "21:00"
                        showEditor = false
                    }
                }) { Text("salvar", color = RoseDeep) }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) {
                    Text("cancelar", color = Muted)
                }
            }
        )
    }
}

private fun prettyReminderDate(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso).format(
        java.time.format.DateTimeFormatter.ofPattern(
            "EEE, dd MMM", java.util.Locale("pt", "BR")
        )
    )
}.getOrDefault(iso)
