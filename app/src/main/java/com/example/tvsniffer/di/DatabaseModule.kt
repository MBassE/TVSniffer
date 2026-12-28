package com.example.tvsniffer.di
import android.content.Context
import androidx.room.Room
import com.example.tvsniffer.data.database.AppDatabase
import com.example.tvsniffer.data.model.SessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
@Module @InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "session_database")
            .fallbackToDestructiveMigration().build()
    @Provides fun provideSessionDao(db: AppDatabase): SessionDao = db.sessionDao()
}
