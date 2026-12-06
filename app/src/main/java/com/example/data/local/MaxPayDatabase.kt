package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        MarketOrderEntity::class,
        OrderHistoryEntity::class,
        UpiAccountEntity::class,
        TransferHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MaxPayDatabase : RoomDatabase() {
    abstract fun maxPayDao(): MaxPayDao

    companion object {
        @Volatile
        private var INSTANCE: MaxPayDatabase? = null

        fun getInstance(context: Context): MaxPayDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MaxPayDatabase::class.java,
                    "maxpay_database"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
