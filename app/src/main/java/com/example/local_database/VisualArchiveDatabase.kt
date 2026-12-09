package com.example.local_database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BookEntity::class,
        PageTextCacheEntity::class,
        PageAnalysisEntity::class,
        VisualBoardEntity::class,
        KnowledgeNodeEntity::class,
        KnowledgeEdgeEntity::class,
        BookmarkEntity::class,
        BookQuestionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VisualArchiveDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun pageTextCacheDao(): PageTextCacheDao
    abstract fun pageAnalysisDao(): PageAnalysisDao
    abstract fun visualBoardDao(): VisualBoardDao
    abstract fun knowledgeGraphDao(): KnowledgeGraphDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun bookQuestionDao(): BookQuestionDao

    companion object {
        @Volatile
        private var INSTANCE: VisualArchiveDatabase? = null

        fun getInstance(context: Context): VisualArchiveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VisualArchiveDatabase::class.java,
                    "visual_archive.db"
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
