package com.example.tvsniffer.data.database
import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.tvsniffer.data.model.SessionDao
import com.example.tvsniffer.data.model.SessionEntity
@Database(entities = [SessionEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() { abstract fun sessionDao(): SessionDao }
