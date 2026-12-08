package com.sparsh.target.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class EntryType { REVENUE, EXPENSE, LOSS }

/** API_FUTURE is reserved for a later local webhook/API sync; nothing writes it today. */
enum class EntrySource { MANUAL, NOTIFICATION, API_FUTURE }

@Entity(tableName = "heads", indices = [Index(value = ["name"], unique = true)])
data class HeadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
)

/** One ledger line. Amounts are stored in paise to avoid floating point error. */
@Entity(tableName = "entries", indices = [Index("dayEpoch"), Index("headId"), Index("merchant")])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayEpoch: Long,
    val type: EntryType,
    val amountPaise: Long,
    val headId: Long,
    val note: String = "",
    val merchant: String = "",
    val source: EntrySource = EntrySource.MANUAL,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Staging queue: intercepted notifications wait here until classified. */
@Entity(tableName = "pending_captures", indices = [Index("dayEpoch")])
data class PendingCaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    /** REVENUE or EXPENSE, as guessed by the parser. */
    val direction: EntryType,
    val merchant: String,
    val sourcePackage: String,
    val rawText: String,
    val capturedAt: Long,
    val dayEpoch: Long,
)

/** Presence of a row = that day is explicitly closed. */
@Entity(tableName = "day_status")
data class DayStatusEntity(
    @PrimaryKey val dayEpoch: Long,
    val zeroActivity: Boolean,
    val closedAt: Long,
)

/** Single-row settings table (id is always 1). */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val startEpoch: Long,
    val endEpoch: Long,
    val targetPaise: Long,
    /** Minutes after local midnight, e.g. 21:30 = 1290. */
    val cutoffMinutes: Int,
)
