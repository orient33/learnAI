package com.example.learnai.db

import android.content.Context
import androidx.room.Room

object DbProvider {
    @Volatile
    private var instance: AppDb? = null

    fun get(context: Context): AppDb {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDb::class.java,
                "learnai.db",
            ).build().also { instance = it }
        }
    }
}
