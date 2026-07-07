package com.example.tvsniffer.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.tvsniffer.data.model.SessionEntity

@Database(entities = [SessionEntity::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    // TODO: 定义 DAO
}
