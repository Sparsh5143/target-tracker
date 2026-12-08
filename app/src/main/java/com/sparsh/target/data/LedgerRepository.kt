package com.sparsh.target.data

import androidx.room.withTransaction
import com.sparsh.target.domain.BackupData
import com.sparsh.target.domain.CloseResult
import com.sparsh.target.domain.LedgerSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import java.time.LocalDate

/**
 * The only door into storage. UI, workers, widget and notification receivers talk to this
 * interface; swapping Room for (or adding) a local API/webhook source later changes nothing above it.
 */
interface LedgerRepository {
    fun observeSettings(): Flow<SettingsEntity>
    fun observeEntries(): Flow<List<EntryEntity>>
    fun observeHeads(): Flow<List<HeadEntity>>
    fun observePending(): Flow<List<PendingCaptureEntity>>
    fun observeClosedDays(): Flow<List<DayStatusEntity>>

    suspend fun getSettings(): SettingsEntity
    suspend fun saveSettings(s: SettingsEntity)
    suspend fun snapshot(): LedgerSnapshot

    suspend fun addEntry(e: EntryEntity): Long
    suspend fun updateEntry(e: EntryEntity)
    suspend fun deleteEntry(id: Long)

    suspend fun addHead(name: String): Boolean
    suspend fun setHeadArchived(id: Long, archived: Boolean)

    /** Returns the new row id, or -1 when it was a duplicate of a recent capture. */
    suspend fun insertCapture(c: PendingCaptureEntity): Long
    suspend fun resolveCapture(id: Long, type: EntryType, headId: Long?): Boolean
    suspend fun ignoreCapture(id: Long)

    suspend fun closeDay(day: Long, zeroActivity: Boolean): CloseResult
    suspend fun reopenDay(day: Long)

    suspend fun exportBackup(): BackupData
    suspend fun importBackup(data: BackupData)
}

class RoomLedgerRepository(
    private val db: AppDatabase,
    private val onChanged: () -> Unit = {},
) : LedgerRepository {

    private fun defaultSettings(): SettingsEntity {
        val today = LocalDate.now().toEpochDay()
        return SettingsEntity(
            id = 1,
            startEpoch = today,
            endEpoch = today + 180,
            targetPaise = 3_000_000_000L, // ₹3,00,00,000
            cutoffMinutes = 21 * 60 + 30,
        )
    }

    override suspend fun getSettings(): SettingsEntity =
        db.settings().get() ?: defaultSettings().also { db.settings().upsert(it) }

    override fun observeSettings(): Flow<SettingsEntity> =
        db.settings().observe().onStart { getSettings() }.filterNotNull()

    override fun observeEntries() = db.entries().observeAll()
    override fun observeHeads() = db.heads().observeAll()
    override fun observePending() = db.captures().observeAll()
    override fun observeClosedDays() = db.days().observeAll()

    override suspend fun saveSettings(s: SettingsEntity) {
        require(s.targetPaise > 0) { "Target must be above zero" }
        require(s.endEpoch > s.startEpoch) { "End date must be after start date" }
        require(s.cutoffMinutes in 0..1439) { "Cutoff must be within a day" }
        db.settings().upsert(s.copy(id = 1))
        onChanged()
    }

    override suspend fun snapshot(): LedgerSnapshot = LedgerSnapshot(
        settings = getSettings(),
        heads = db.heads().getAll(),
        entries = db.entries().getAll(),
        closedDays = db.days().getAll().map { it.dayEpoch }.toSet(),
        pending = db.captures().getAll(),
        today = LocalDate.now().toEpochDay(),
    )

    override suspend fun addEntry(e: EntryEntity): Long {
        val id = db.entries().insert(e.copy(id = 0))
        onChanged()
        return id
    }

    override suspend fun updateEntry(e: EntryEntity) {
        db.entries().update(e)
        onChanged()
    }

    override suspend fun deleteEntry(id: Long) {
        db.entries().deleteById(id)
        onChanged()
    }

    override suspend fun addHead(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || db.heads().byName(clean) != null) return false
        db.heads().insert(HeadEntity(name = clean, sortOrder = db.heads().maxSort() + 1))
        onChanged()
        return true
    }

    override suspend fun setHeadArchived(id: Long, archived: Boolean) {
        val h = db.heads().getAll().firstOrNull { it.id == id } ?: return
        db.heads().update(h.copy(archived = archived))
        onChanged()
    }

    override suspend fun insertCapture(c: PendingCaptureEntity): Long {
        val id = db.withTransaction {
            // Bank SMS + UPI app often announce the same transaction: skip near-identical ones.
            val dup = db.captures().countNear(
                c.amountPaise, c.direction, c.capturedAt - 3 * 60_000L, c.capturedAt + 3 * 60_000L,
            )
            if (dup > 0) -1L else db.captures().insert(c.copy(id = 0))
        }
        if (id > 0) onChanged()
        return id
    }

    private suspend fun fallbackHeadId(): Long {
        val misc = db.heads().byName("Misc")
        if (misc != null && !misc.archived) return misc.id
        val firstActive = db.heads().getAll().firstOrNull { !it.archived }
        if (firstActive != null) return firstActive.id
        db.heads().insert(HeadEntity(name = "Misc", sortOrder = db.heads().maxSort() + 1))
        return db.heads().byName("Misc")!!.id
    }

    override suspend fun resolveCapture(id: Long, type: EntryType, headId: Long?): Boolean {
        val done = db.withTransaction {
            val c = db.captures().getById(id) ?: return@withTransaction false
            val active = db.heads().getAll().filter { !it.archived }.map { it.id }.toSet()
            val head = headId?.takeIf { it in active }
                ?: db.entries().lastHeadForMerchant(c.merchant)?.takeIf { it in active }
                ?: fallbackHeadId()
            db.entries().insert(
                EntryEntity(
                    dayEpoch = c.dayEpoch,
                    type = type,
                    amountPaise = c.amountPaise,
                    headId = head,
                    note = "",
                    merchant = c.merchant,
                    source = EntrySource.NOTIFICATION,
                    createdAt = c.capturedAt,
                ),
            )
            db.captures().deleteById(id)
            true
        }
        if (done) onChanged()
        return done
    }

    override suspend fun ignoreCapture(id: Long) {
        db.captures().deleteById(id)
        onChanged()
    }

    override suspend fun closeDay(day: Long, zeroActivity: Boolean): CloseResult {
        val result = db.withTransaction {
            if (day > LocalDate.now().toEpochDay()) return@withTransaction CloseResult.FUTURE
            if (db.captures().countForDay(day) > 0) return@withTransaction CloseResult.PENDING_CAPTURES
            val n = db.entries().countForDay(day)
            if (zeroActivity && n > 0) return@withTransaction CloseResult.HAS_ENTRIES
            if (!zeroActivity && n == 0) return@withTransaction CloseResult.NO_ENTRIES
            db.days().upsert(DayStatusEntity(day, zeroActivity, System.currentTimeMillis()))
            CloseResult.OK
        }
        if (result == CloseResult.OK) onChanged()
        return result
    }

    override suspend fun reopenDay(day: Long) {
        db.days().delete(day)
        onChanged()
    }

    override suspend fun exportBackup(): BackupData = BackupData(
        settings = getSettings(),
        heads = db.heads().getAll(),
        entries = db.entries().getAll(),
        days = db.days().getAll(),
        pending = db.captures().getAll(),
    )

    override suspend fun importBackup(data: BackupData) {
        db.withTransaction {
            db.entries().deleteAll()
            db.heads().deleteAll()
            db.captures().deleteAll()
            db.days().deleteAll()
            db.heads().insertAll(data.heads)
            db.entries().insertAll(data.entries)
            db.captures().insertAll(data.pending)
            db.days().insertAll(data.days)
            db.settings().upsert(data.settings.copy(id = 1))
        }
        onChanged()
    }
}
