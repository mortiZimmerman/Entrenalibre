package org.entrenalibre.app

import android.app.Application
import androidx.room.Room
import org.entrenalibre.app.data.AppDatabase

class EntrenaLibreApp : Application() {
    val database by lazy { Room.databaseBuilder(this, AppDatabase::class.java, "entrenalibre.db").build() }
}
