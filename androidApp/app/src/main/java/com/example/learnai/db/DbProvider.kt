package com.example.learnai.db

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DbProvider {
    @Volatile
    private var instance: AppDb? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE conversations ADD COLUMN updatedAtMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE conversations SET updatedAtMs = createdAtMs WHERE updatedAtMs = 0")
            db.execSQL("ALTER TABLE conversations ADD COLUMN title TEXT")
        }
    }

    fun get(context: Context): AppDb {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDb::class.java,
                "learnai.db",
            )
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
