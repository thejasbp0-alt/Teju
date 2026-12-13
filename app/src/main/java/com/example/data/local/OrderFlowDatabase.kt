package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CoinEntity::class, CandleEntity::class, IndicatorPresetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class OrderFlowDatabase : RoomDatabase() {
    abstract fun orderFlowDao(): OrderFlowDao

    companion object {
        fun build(context: Context): OrderFlowDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                OrderFlowDatabase::class.java,
                "orderflow_pro.db"
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
