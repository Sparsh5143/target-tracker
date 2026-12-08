package com.sparsh.target.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        EntryEntity::class,
        HeadEntity::class,
        PendingCaptureEntity::class,
        DayStatusEntity::class,
        SettingsEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun heads(): HeadDao
    abstract fun captures(): CaptureDao
    abstract fun days(): DayDao
    abstract fun settings(): SettingsDao

    companion object {
        val DEFAULT_HEADS = listOf(
            "Books & Publishing",
            "EdTech / Courses",
            "Wholesale / Retail",
            "Software / SaaS",
            "Consulting",
            "Fixed Overhead",
            "Marketing & Ads",
            "Inventory / COGS",
            "Misc",
        )

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "target.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DEFAULT_HEADS.forEachIndexed { i, name ->
                            db.execSQL(
                                "INSERT INTO heads (name, sortOrder, archived) VALUES (?, ?, 0)",
                                arrayOf<Any>(name, i),
                            )
                        }
                    }
                })
                .build()
    }
}
