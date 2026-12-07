package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LevelProgressEntity::class,
        ActiveSessionEntity::class,
        DailyChallengeEntity::class,
        DifficultyRecordEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_session ADD COLUMN remainingUndos INTEGER NOT NULL DEFAULT 5")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_challenges` (
                        `dateKey` TEXT NOT NULL,
                        `tierOrdinal` INTEGER NOT NULL,
                        `colorCount` INTEGER NOT NULL,
                        `themeOrdinal` INTEGER NOT NULL,
                        `initialTubesJson` TEXT NOT NULL,
                        `currentTubesJson` TEXT NOT NULL,
                        `undoStackJson` TEXT NOT NULL,
                        `remainingUndos` INTEGER NOT NULL,
                        `extraTubeUsed` INTEGER NOT NULL,
                        `moveCount` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `bestMoves` INTEGER,
                        `completedAtMs` INTEGER,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`dateKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_session ADD COLUMN initialTubesJson TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE level_progress ADD COLUMN bestTimeMs INTEGER")
                db.execSQL("ALTER TABLE active_session ADD COLUMN elapsedTimeMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_challenges ADD COLUMN elapsedTimeMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tier_records` (
                        `tierOrdinal` INTEGER NOT NULL,
                        `bestTimeMs` INTEGER NOT NULL,
                        `bestLevelNumber` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`tierOrdinal`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_session ADD COLUMN puzzlePieceColorId INTEGER")
                db.execSQL("ALTER TABLE active_session ADD COLUMN puzzlePieceCollected INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_session ADD COLUMN puzzlePieceRolled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_challenges ADD COLUMN puzzlePieceColorId INTEGER")
                db.execSQL("ALTER TABLE daily_challenges ADD COLUMN puzzlePieceCollected INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_challenges ADD COLUMN puzzlePieceRolled INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chromaflow_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
