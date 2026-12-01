package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [RecentDocumentEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class EduOfficeDatabase : RoomDatabase() {
  abstract fun recentDocumentDao(): RecentDocumentDao

  companion object {
    @Volatile
    private var INSTANCE: EduOfficeDatabase? = null

    fun getInstance(context: Context): EduOfficeDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          EduOfficeDatabase::class.java,
          "edu_office_db",
        ).build().also { INSTANCE = it }
      }
    }
  }
}
