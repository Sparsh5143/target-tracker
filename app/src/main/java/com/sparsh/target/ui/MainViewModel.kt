package com.sparsh.target.ui

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sparsh.target.TargetApp
import com.sparsh.target.data.BackupCodec
import com.sparsh.target.data.BackupCrypto
import com.sparsh.target.data.EntryEntity
import com.sparsh.target.data.EntryType
import com.sparsh.target.data.SettingsEntity
import com.sparsh.target.domain.Analytics
import com.sparsh.target.domain.CloseResult
import com.sparsh.target.domain.Dashboard
import com.sparsh.target.domain.LedgerSnapshot
import com.sparsh.target.domain.Metrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class Tab(val label: String) { TODAY("Today"), LEDGER("Ledger"), INBOX("Inbox"), LEAKS("Leaks"), SETTINGS("Settings") }

data class QuickTarget(val day: Long, val editing: EntryEntity? = null)

data class UiState(val snap: LedgerSnapshot, val dash: Dashboard, val analytics: Analytics)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as TargetApp).repo
    private val resolver = app.contentResolver

    var tab by mutableStateOf(Tab.TODAY)
    var quickLog by mutableStateOf<QuickTarget?>(null)
    var closingDay by mutableStateOf<Long?>(null)
    var message by mutableStateOf<String?>(null)
    var passphrase by mutableStateOf("")

    var listenerOn by mutableStateOf(false)
    var notifOn by mutableStateOf(false)
    var exactOn by mutableStateOf(false)

    private val todayFlow = flow {
        while (true) {
            emit(LocalDate.now().toEpochDay())
            delay(30_000)
        }
    }.distinctUntilChanged()

    private val core = combine(
        repo.observeSettings(), repo.observeEntries(), repo.observeHeads(),
        repo.observePending(), repo.observeClosedDays(),
    ) { s, e, h, p, c ->
        LedgerSnapshot(s, h, e, c.map { it.dayEpoch }.toSet(), p, 0L)
    }

    val ui: StateFlow<UiState?> = combine(core, todayFlow) { snap, today ->
        val sn = snap.copy(today = today)
        UiState(sn, Metrics.dashboard(sn), Metrics.analytics(sn))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun refreshPermissions(ctx: Context) {
        listenerOn = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        notifOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        exactOn = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    fun saveEntry(target: QuickTarget, type: EntryType, amountPaise: Long, headId: Long, note: String) {
        viewModelScope.launch {
            val old = target.editing
            if (old != null) {
                repo.updateEntry(old.copy(type = type, amountPaise = amountPaise, headId = headId, note = note))
            } else {
                repo.addEntry(
                    EntryEntity(dayEpoch = target.day, type = type, amountPaise = amountPaise, headId = headId, note = note),
                )
            }
            quickLog = null
        }
    }

    fun deleteEntry(id: Long) = viewModelScope.launch { repo.deleteEntry(id); quickLog = null }

    fun resolveCapture(id: Long, type: EntryType, headId: Long?) =
        viewModelScope.launch { repo.resolveCapture(id, type, headId) }

    fun ignoreCapture(id: Long) = viewModelScope.launch { repo.ignoreCapture(id) }

    fun closeDay(day: Long, zero: Boolean) {
        viewModelScope.launch {
            message = when (repo.closeDay(day, zero)) {
                CloseResult.OK -> { closingDay = null; if (zero) "Zero-Activity Day confirmed" else "Day closed" }
                CloseResult.PENDING_CAPTURES -> "Classify or ignore this day's captures first"
                CloseResult.HAS_ENTRIES -> "Entries exist: use Close Day"
                CloseResult.NO_ENTRIES -> "Nothing logged: use Zero-Activity Day"
                CloseResult.FUTURE -> "Cannot close a future day"
            }
        }
    }

    fun reopenDay(day: Long) = viewModelScope.launch { repo.reopenDay(day) }

    fun saveSettings(s: SettingsEntity) {
        viewModelScope.launch {
            message = try {
                repo.saveSettings(s); "Settings saved"
            } catch (e: IllegalArgumentException) {
                e.message
            }
        }
    }

    fun addHead(name: String) {
        viewModelScope.launch { message = if (repo.addHead(name)) "Head added" else "Name empty or already exists" }
    }

    fun setHeadArchived(id: Long, archived: Boolean) = viewModelScope.launch { repo.setHeadArchived(id, archived) }

    fun exportJson(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = BackupCodec.toJson(repo.exportBackup()).toByteArray()
            val bytes = if (passphrase.isBlank()) json else BackupCrypto.encrypt(json, passphrase)
            write(uri, bytes, if (passphrase.isBlank()) "Backup saved" else "Encrypted backup saved")
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            write(uri, BackupCodec.toCsv(repo.exportBackup()).toByteArray(), "CSV saved")
        }
    }

    private suspend fun write(uri: Uri, bytes: ByteArray, ok: String) {
        val res = runCatching { resolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) } }
        withContext(Dispatchers.Main) { message = if (res.isSuccess) ok else "Write failed" }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = try {
                var bytes = resolver.openInputStream(uri)!!.use { it.readBytes() }
                if (BackupCrypto.isEncrypted(bytes)) {
                    if (passphrase.isBlank()) throw IllegalArgumentException("Enter the passphrase first")
                    bytes = BackupCrypto.decrypt(bytes, passphrase)
                }
                repo.importBackup(BackupCodec.fromJson(String(bytes)))
                "Backup restored"
            } catch (e: IllegalArgumentException) {
                e.message ?: "Invalid backup"
            } catch (e: Exception) {
                "Import failed: wrong passphrase or bad file"
            }
            withContext(Dispatchers.Main) { message = msg }
        }
    }
}
