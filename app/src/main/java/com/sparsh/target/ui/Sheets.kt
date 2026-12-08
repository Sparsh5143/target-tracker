package com.sparsh.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparsh.target.data.EntryEntity
import com.sparsh.target.data.EntryType
import com.sparsh.target.data.HeadEntity
import com.sparsh.target.domain.Fmt
import com.sparsh.target.domain.Money
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickEntrySheet(
    heads: List<HeadEntity>,
    target: QuickTarget,
    onSave: (EntryType, Long, Long, String) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val editing: EntryEntity? = target.editing
    val active = heads.filter { !it.archived || it.id == editing?.headId }
    var type by remember { mutableStateOf(editing?.type ?: EntryType.REVENUE) }
    var amount by remember {
        mutableStateOf(
            editing?.let {
                val p = it.amountPaise
                if (p % 100 == 0L) (p / 100).toString() else "${p / 100}.${(p % 100).toString().padStart(2, '0')}"
            } ?: "",
        )
    }
    var headId by remember { mutableStateOf(editing?.headId ?: active.firstOrNull()?.id) }
    var note by remember { mutableStateOf(editing?.note ?: "") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    val paise = runCatching { BigDecimal(amount.ifEmpty { "0" }).movePointRight(2).toLong() }.getOrDefault(0L)
    val isToday = target.day == LocalDate.now().toEpochDay()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardWhite,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (editing != null) "Edit entry · ${Fmt.date(target.day)}" else "Quick log · ${Fmt.date(target.day)}",
                fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (isToday) Ink else Coral,
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> if (Regex("^\\d{0,10}(\\.\\d{0,2})?$").matches(v)) amount = v },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Amount (₹)") },
                prefix = { Text("₹") },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                supportingText = { if (paise > 0) Text(Money.inrExact(paise)) },
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                EntryType.values().forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = { type = t },
                        shape = SegmentedButtonDefaults.itemShape(i, EntryType.values().size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = typeColor(t),
                            activeContentColor = Color.White,
                        ),
                    ) { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) }
                }
            }
            Text("BUSINESS HEAD", fontSize = 11.sp, color = Slate, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                active.forEach { h ->
                    FilterChip(
                        selected = headId == h.id,
                        onClick = { headId = h.id },
                        label = { Text(h.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Ink, selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(120) },
                modifier = Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, singleLine = true,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editing != null && onDelete != null) {
                    Btn("Delete", { onDelete(editing.id) }, Modifier.weight(1f), color = Coral, outlined = true)
                }
                Btn(
                    "Save", { onSave(type, paise, headId!!, note.trim()) }, Modifier.weight(2f),
                    color = typeColor(type), enabled = paise > 0 && headId != null,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayCloseSheet(
    day: Long,
    entries: List<EntryEntity>,
    headNames: Map<Long, String>,
    pendingCount: Int,
    closed: Boolean,
    onAdd: () -> Unit,
    onGoInbox: () -> Unit,
    onZero: () -> Unit,
    onClose: () -> Unit,
    onEdit: (EntryEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardWhite,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(Fmt.dateFull(day), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                if (closed) "Day closed" else "Day NOT closed",
                color = if (closed) Emerald else Coral, fontWeight = FontWeight.SemiBold,
            )
            if (entries.isEmpty()) Text("No entries logged for this day.", color = Slate, fontSize = 13.sp)
            entries.forEach { EntryRow(it, headNames[it.headId] ?: "Unknown") { onEdit(it) } }
            if (pendingCount > 0) {
                Text("$pendingCount unclassified capture(s) block closing.", color = Coral, fontSize = 13.sp)
                Btn("Go to Inbox", onGoInbox, Modifier.fillMaxWidth(), color = Coral, outlined = true)
            }
            Btn("+ Add entry for this day", onAdd, Modifier.fillMaxWidth())
            if (!closed) {
                if (entries.isEmpty()) {
                    Btn("Confirm Zero-Activity Day", onZero, Modifier.fillMaxWidth(), color = Slate, outlined = true, enabled = pendingCount == 0)
                } else {
                    Btn("Close Day", onClose, Modifier.fillMaxWidth(), color = Emerald, enabled = pendingCount == 0)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
