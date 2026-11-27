package com.textsnap.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.textsnap.app.data.local.FolderDao
import com.textsnap.app.data.local.FolderEntity
import com.textsnap.app.data.local.NoteDao
import com.textsnap.app.data.local.TextSnapDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTextSnapDatabase(
        @ApplicationContext context: Context,
        folderDaoProvider: Provider<FolderDao>
    ): TextSnapDatabase {
        return Room.databaseBuilder(
            context,
            TextSnapDatabase::class.java,
            TextSnapDatabase.DATABASE_NAME
        )
            .fallbackToDestructiveMigration()
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        folderDaoProvider.get().insertFolders(
                            listOf(
                                FolderEntity(name = "General", colorHex = 0xFF3949AB),
                                FolderEntity(name = "Documents", colorHex = 0xFF42A5F5),
                                FolderEntity(name = "Receipts", colorHex = 0xFFFFA000),
                                FolderEntity(name = "Study Notes", colorHex = 0xFF2E7D32),
                                FolderEntity(name = "Visiting Cards", colorHex = 0xFF6A1B9A)
                            )
                        )
                    }
                }
            })
            .build()
    }

    @Provides
    @Singleton
    fun provideNoteDao(database: TextSnapDatabase): NoteDao = database.noteDao()

    @Provides
    @Singleton
    fun provideFolderDao(database: TextSnapDatabase): FolderDao = database.folderDao()
}
