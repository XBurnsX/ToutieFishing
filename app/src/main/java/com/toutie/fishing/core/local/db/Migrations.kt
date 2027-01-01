package com.toutie.fishing.core.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migrations {
    val MIGRATION_1_2: Migration =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `equipment` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`category` TEXT NOT NULL, `subcategory` TEXT NOT NULL, `brand` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `color` TEXT NOT NULL, `depth` TEXT NOT NULL, `weightG` REAL, `photoPath` TEXT, " +
                        "`conditions` TEXT NOT NULL, `species` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                        "`favorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

    val MIGRATION_2_3: Migration =
        object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `equipment` ADD COLUMN `advice` TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_3_4: Migration =
        object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `spots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `waterType` TEXT NOT NULL, `lat` REAL NOT NULL, `lng` REAL NOT NULL, " +
                        "`notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

    val MIGRATION_4_5: Migration =
        object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("species", "current", "clarity", "photos", "analysis", "width", "structure").forEach { col ->
                    db.execSQL("ALTER TABLE `spots` ADD COLUMN `$col` TEXT NOT NULL DEFAULT ''")
                }
            }
        }

    val MIGRATION_5_6: Migration =
        object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `equipment` ADD COLUMN `specs` TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_6_7: Migration =
        object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`spotId` INTEGER, `spotName` TEXT NOT NULL, `rodId` INTEGER, `species` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `pausedTotalMs` INTEGER NOT NULL, " +
                        "`pausedAt` INTEGER, `currentLureId` INTEGER)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_catches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sessionId` INTEGER NOT NULL, `at` INTEGER NOT NULL, `species` TEXT NOT NULL, `lureId` INTEGER)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_lure_uses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sessionId` INTEGER NOT NULL, `lureId` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `pausedMs` INTEGER NOT NULL)"
                )
            }
        }

    val MIGRATION_7_8: Migration =
        object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_catches ADD COLUMN lengthCm REAL")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN weightLb REAL")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN released INTEGER")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN place TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN lat REAL")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN lng REAL")
            }
        }

    val MIGRATION_22_23: Migration =
        object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN obsCurrent TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sessions ADD COLUMN obsClarity TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_21_22: Migration =
        object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN chosenCurrent TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sessions ADD COLUMN chosenClarity TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_20_21: Migration =
        object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_catches ADD COLUMN byOther INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN otherName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN otherLure TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_19_20: Migration =
        object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_catches ADD COLUMN photo TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_18_19: Migration =
        object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_lure_uses ADD COLUMN suggestedRank INTEGER")
            }
        }

    val MIGRATION_17_18: Migration =
        object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS lure_losses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, lureId INTEGER NOT NULL, sessionId INTEGER NOT NULL, at INTEGER NOT NULL, spotId INTEGER, spotName TEXT NOT NULL)"
                )
            }
        }

    val MIGRATION_16_17: Migration =
        object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE logbooks ADD COLUMN sky TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE logbooks ADD COLUMN tempC REAL")
                db.execSQL("ALTER TABLE logbooks ADD COLUMN windKmh REAL")
                db.execSQL("ALTER TABLE logbooks ADD COLUMN pressureHpa REAL")
            }
        }

    val MIGRATION_15_16: Migration =
        object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_catches ADD COLUMN sky TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN tempC REAL")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN windKmh REAL")
                db.execSQL("ALTER TABLE session_catches ADD COLUMN pressureHpa REAL")
            }
        }

    val MIGRATION_14_15: Migration =
        object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN startScore INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN startScoreParts TEXT NOT NULL DEFAULT ''")
            }
        }

    val MIGRATION_13_14: Migration =
        object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_pauses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sessionId` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER)"
                )
            }
        }

    val MIGRATION_12_13: Migration =
        object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE equipment ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }

    val MIGRATION_11_12: Migration =
        object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_lure_uses ADD COLUMN endedAt INTEGER")
            }
        }

    val MIGRATION_10_11: Migration =
        object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE equipment ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE equipment ADD COLUMN lostCount INTEGER NOT NULL DEFAULT 0")
            }
        }

    val MIGRATION_9_10: Migration =
        object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE spots ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
            }
        }

    val MIGRATION_8_9: Migration =
        object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN sky TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sessions ADD COLUMN tempC REAL")
                db.execSQL("ALTER TABLE sessions ADD COLUMN windKmh REAL")
                db.execSQL("ALTER TABLE sessions ADD COLUMN pressureHpa REAL")
            }
        }
}
