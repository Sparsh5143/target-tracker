package com.sparsh.target.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Insert
    suspend fun insert(e: EntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<EntryEntity>)

    @Update
    suspend fun update(e: EntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM entries")
    suspend fun deleteAll()

    @Query("SELECT * FROM entries ORDER BY dayEpoch DESC, createdAt DESC")
    fun observeAll(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries ORDER BY id")
    suspend fun getAll(): List<EntryEntity>

    @Query("SELECT COUNT(*) FROM entries WHERE dayEpoch = :day")
    suspend fun countForDay(day: Long): Int

    @Query(
        "SELECT headId FROM entries WHERE merchant != '' AND merchant = :merchant COLLATE NOCASE " +
            "ORDER BY createdAt DESC LIMIT 1"
    )
    suspend fun lastHeadForMerchant(merchant: String): Long?
}

@Dao
interface HeadDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(h: HeadEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<HeadEntity>)

    @Update
    suspend fun update(h: HeadEntity)

    @Query("SELECT * FROM heads ORDER BY archived, sortOrder, id")
    fun observeAll(): Flow<List<HeadEntity>>

    @Query("SELECT * FROM heads ORDER BY id")
    suspend fun getAll(): List<HeadEntity>

    @Query("SELECT * FROM heads WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): HeadEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM heads")
    suspend fun maxSort(): Int

    @Query("DELETE FROM heads")
    suspend fun deleteAll()
}

@Dao
interface CaptureDao {
    @Insert
    suspend fun insert(c: PendingCaptureEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<PendingCaptureEntity>)

    @Query("SELECT * FROM pending_captures WHERE id = :id")
    suspend fun getById(id: Long): PendingCaptureEntity?

    @Query("DELETE FROM pending_captures WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_captures")
    suspend fun deleteAll()

    @Query("SELECT * FROM pending_captures ORDER BY capturedAt DESC")
    fun observeAll(): Flow<List<PendingCaptureEntity>>

    @Query("SELECT * FROM pending_captures ORDER BY id")
    suspend fun getAll(): List<PendingCaptureEntity>

    @Query("SELECT COUNT(*) FROM pending_captures WHERE dayEpoch = :day")
    suspend fun countForDay(day: Long): Int

    @Query(
        "SELECT COUNT(*) FROM pending_captures WHERE amountPaise = :amount AND direction = :direction " +
            "AND capturedAt BETWEEN :from AND :to"
    )
    suspend fun countNear(amount: Long, direction: EntryType, from: Long, to: Long): Int
}

@Dao
interface DayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(d: DayStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<DayStatusEntity>)

    @Query("DELETE FROM day_status WHERE dayEpoch = :day")
    suspend fun delete(day: Long)

    @Query("DELETE FROM day_status")
    suspend fun deleteAll()

    @Query("SELECT * FROM day_status")
    fun observeAll(): Flow<List<DayStatusEntity>>

    @Query("SELECT * FROM day_status")
    suspend fun getAll(): List<DayStatusEntity>
}

@Dao
interface SettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(s: SettingsEntity)

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>
}
