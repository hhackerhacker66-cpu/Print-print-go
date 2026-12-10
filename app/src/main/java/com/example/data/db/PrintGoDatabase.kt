package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedPrinterEntity::class, PrintHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PrintGoDatabase : RoomDatabase() {
    abstract fun savedPrinterDao(): SavedPrinterDao
    abstract fun printHistoryDao(): PrintHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: PrintGoDatabase? = null

        fun getInstance(context: Context): PrintGoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrintGoDatabase::class.java,
                    "print_go_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
