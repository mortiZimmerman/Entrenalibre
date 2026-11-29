package org.entrenalibre.app

import android.app.Application
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.entrenalibre.app.data.AppDatabase

class EntrenaLibreApp : Application() {
    val database by lazy { Room.databaseBuilder(this, AppDatabase::class.java, "entrenalibre.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build() }

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN distanceKm REAL")
                db.execSQL("ALTER TABLE exercises ADD COLUMN exerciseType TEXT NOT NULL DEFAULT 'Fuerza'")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN quantity TEXT")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN calories INTEGER")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN proteinGrams REAL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN carbohydratesGrams REAL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN fatGrams REAL")
            }
        }
    }
}
