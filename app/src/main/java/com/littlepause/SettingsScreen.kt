package com.littlepause

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/*
 * as configurações, atrás da engrenagem ⚙ no topo: o que o app
 * precisa pra funcionar (licenças e bateria) e baixar a última
 * versão. nada de textão, só o necessário.
 */
@Composable
internal fun SettingsScreen(prefs: SharedPreferences, onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var confirmingErase by remember { mutableStateOf(false) }
    var erased by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh += 1 }

    val usageAllowed = remember(refresh) { hasUsageAccess(context) }
    val overlayAllowed = remember(refresh) { Settings.canDrawOverlays(context) }
    val batteryFree = remember(refresh) { KeepAlive.isIgnoringBatteryOptimizations(context) }
    val notificationsAllowed = remember(refresh) { canNotify(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().gridPaper().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 34.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    PixelText("configurações ⚙", color = Ink, size = 26)
                    Text("só o necessário, sem bagunça", color = Muted, fontSize = 11.sp)
                }
                TextButton(onClick = onBack) {
                    Text("‹ voltar", color = RoseDeep, fontSize = 13.sp)
                }
            }
        }

        item {
            SoftCard {
                SectionHeader(
                    title = "para o app funcionar",
                    detail = "o Android pede algumas licenças; nada além do necessário",
                    action = {
                        TextButton(onClick = { refresh += 1 }) {
                            Text("verificar", color = RoseDeep, fontSize = 11.sp)
                        }
                    }
                )
                PermissionRow(
                    title = "acesso ao uso dos apps",
                    detail = "para saber qual app está na sua frente",
                    ok = usageAllowed,
                    onOpen = { openUsageSettings(context) }
                )
                PermissionRow(
                    title = "sobrepor outros apps",
                    detail = "para mostrar a telinha da pausa",
                    ok = overlayAllowed,
                    onOpen = { openOverlaySettings(context) }
                )
                PermissionRow(
                    title = "notificações",
                    detail = "para os recadinhos e o aviso de pausa ativa",
                    ok = notificationsAllowed,
                    onOpen = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            refresh += 1
                        }
                    }
                )
                PermissionRow(
                    title = "bateria liberada",
                    detail = if (batteryFree) {
                        "o little pause pode ficar acordado 𖹭"
                    } else {
                        "pra economia de bateria não fechar a pausa"
                    },
                    ok = batteryFree,
                    onOpen = { KeepAlive.openBatterySettings(context); refresh += 1 }
                )
                if (!batteryFree) {
                    Button(
                        onClick = { KeepAlive.openBatterySettings(context); refresh += 1 },
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Blush, contentColor = Ink
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) { Text("liberar a bateria", fontSize = 12.sp) }
                }
                TextButton(onClick = { KeepAlive.start(context) }) {
                    Text("reacender a pausa agora", color = RoseDeep, fontSize = 11.sp)
                }
            }
        }

        item { UpdateSection() }

        item {
            SoftCard {
                SectionHeader(
                    title = "apagar dados",
                    detail = "zera metas, rotinas, coleção, pacotinhos, wishlist e binder"
                )
                when {
                    erased -> Text(
                        "prontinho, progresso zerado 𖹭",
                        color = RoseDeep,
                        fontSize = 12.sp
                    )

                    confirmingErase -> {
                        Text(
                            "apaga só o progresso. pausas, permissões, casinha e peso ficam. " +
                                "não tem como desfazer.",
                            color = Muted,
                            fontSize = 12.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { confirmingErase = false }) {
                                Text("cancelar", color = Muted, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    eraseProgressData(context, prefs)
                                    confirmingErase = false
                                    erased = true
                                },
                                modifier = Modifier.height(44.dp),
                                shape = RoundedCornerShape(22.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoseDeep,
                                    contentColor = Paper
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = 16.dp,
                                    vertical = 10.dp
                                )
                            ) { Text("apagar mesmo", fontSize = 12.sp) }
                        }
                    }

                    else -> Button(
                        onClick = { confirmingErase = true },
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Blush,
                            contentColor = Ink
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text("apagar dados", fontSize = 12.sp) }
                }
            }
        }
    }
}

/*
 * zera só o progresso dos testes: metas, rotinas e conclusões,
 * coleção, pacotinhos pendentes, wishlist e o binder decorável
 * (inclusive fotos/adesivos importados pra dentro dele).
 *
 * ficam de propósito: pausas/horários/limites, permissões,
 * recadinhos, casinha, peso e o registro da metinha automática
 * da pausa — esse último pra noite já premiada não render
 * pacotinho de novo depois de zerar.
 */
private fun eraseProgressData(context: Context, prefs: SharedPreferences) {
    prefs.edit()
        .remove("little_goals_json")
        .remove("routine_goals_json")
        .remove("routine_done_json")
        .remove("photocard_collection_json")
        .remove("photocard_packs_pending")
        .remove("photocard_packs_queue_json")
        .remove("photocard_wishlist_json")
        .remove("photocard_binder_decoravel_json")
        .remove("diet_meals_json")
        .remove("diet_weight_history_json")
        .remove("diet_steps_json")
        .remove("diet_burned_extra_json")
        .remove("diet_water_json")
        .apply()
    runCatching { File(context.filesDir, "binder-importados").deleteRecursively() }
}
