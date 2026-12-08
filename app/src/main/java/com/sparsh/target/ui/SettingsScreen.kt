package com.sparsh.target.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparsh.target.data.SettingsEntity
import com.sparsh.target.domain.Fmt
import com.sparsh.target.domain.Money
import java.time.LocalDate

private fun pickDate(ctx: Context, epoch: Long, onPick: (Long) -> Unit) {
    val d = LocalDate.ofEpochDay(epoch)
    DatePickerDialog(ctx, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

private fun pickTime(ctx: Context, minutes: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> onPick(h * 60 + m) }, minutes / 60, minutes % 60, false).show()
}

@Composable
private fun StatusRow(label: String, ok: Boolean, okText: String, badText: String, actionLabel: String?, action: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Label(label)
            Text(if (ok) okText else badText, color = if (ok) Emerald else Coral, fontSize = 13.sp)
        }
        if (!ok && actionLabel != null) Btn(actionLabel, action, color = Coral)
    }
}

@Composable
fun SettingsScreen(ui: UiState, vm: MainViewModel) {
    val ctx = LocalContext.current
    val s = ui.snap.settings
    var start by remember(s) { mutableLongStateOf(s.startEpoch) }
    var end by remember(s) { mutableLongStateOf(s.endEpoch) }
    var targetText by remember(s) { mutableStateOf((s.targetPaise / 100).toString()) }
    var cutoff by remember(s) { mutableIntStateOf(s.cutoffMinutes) }
    var newHead by remember { mutableStateOf("") }
    val rupees = targetText.toLongOrNull() ?: 0L

    val stamp = LocalDate.now().toString().replace("-", "")
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let(vm::exportJson) }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportCsv) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importBackup) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Panel {
                Label("TARGET WINDOW")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Start ${Fmt.date(start)}", {
                        pickDate(ctx, start) { picked ->
                            if (end == start + 180) end = picked + 180
                            start = picked
                        }
                    }, Modifier.weight(1f), color = Ink, outlined = true)
                    Btn("End ${Fmt.date(end)}", { pickDate(ctx, end) { end = it } }, Modifier.weight(1f), color = Ink, outlined = true)
                }
                Text("${end - start} days · default end = start + 180", color = Slate, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter(Char::isDigit).take(11) },
                    label = { Text("Target amount (₹)") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text(Money.inr(rupees * 100)) },
                )
                Spacer(Modifier.height(4.dp))
                Btn("Daily cutoff ${Fmt.minutes(cutoff)}", { pickTime(ctx, cutoff) { cutoff = it } }, Modifier.fillMaxWidth(), color = Ink, outlined = true)
                Spacer(Modifier.height(8.dp))
                Btn("Save", { vm.saveSettings(SettingsEntity(1, start, end, rupees * 100, cutoff)) }, Modifier.fillMaxWidth(), enabled = rupees > 0)
            }
        }
        item {
            Panel {
                StatusRow(
                    "NOTIFICATION ACCESS (AUTO-CAPTURE)", vm.listenerOn, "Granted", "Not granted — payments are not captured", "Open settings",
                ) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Border)
                StatusRow("POST NOTIFICATIONS", vm.notifOn, "Granted", "Blocked — reminders cannot appear", "Open settings") {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Border)
                StatusRow("EXACT ALARMS", vm.exactOn, "Granted", "Not granted — reminders may be late", "Allow") {
                    if (Build.VERSION.SDK_INT >= 31) {
                        ctx.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")),
                        )
                    }
                }
            }
        }
        item {
            Panel {
                Label("BUSINESS / INCOME HEADS")
                ui.snap.heads.forEach { h ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(h.name, Modifier.weight(1f), color = if (h.archived) Slate else Ink, fontWeight = FontWeight.Medium)
                        TextButton(onClick = { vm.setHeadArchived(h.id, !h.archived) }) {
                            Text(if (h.archived) "Restore" else "Archive", color = Slate, fontSize = 12.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newHead, { newHead = it.take(40) }, Modifier.weight(1f), label = { Text("New head") }, singleLine = true)
                    Btn("Add", { vm.addHead(newHead); newHead = "" }, enabled = newHead.isNotBlank())
                }
            }
        }
        item {
            Panel {
                Label("LOCAL BACKUP (YOUR FILES, NO CLOUD)")
                OutlinedTextField(
                    value = vm.passphrase, onValueChange = { vm.passphrase = it },
                    label = { Text("Passphrase (optional: encrypts export / decrypts import)") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Export JSON", {
                        exportJson.launch(if (vm.passphrase.isBlank()) "target-backup-$stamp.json" else "target-backup-$stamp.ttbak")
                    }, Modifier.weight(1f))
                    Btn("Export CSV", { exportCsv.launch("target-ledger-$stamp.csv") }, Modifier.weight(1f), outlined = true)
                }
                Spacer(Modifier.height(8.dp))
                Btn("Import backup (replaces ALL data)", { import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), color = Coral, outlined = true)
            }
        }
    }
}
