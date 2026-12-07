package com.cfilm.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.cfilm.app.data.local.dao.MovieDao
import com.cfilm.app.data.local.dao.SearchHistoryDao
import com.cfilm.app.data.local.dao.UserContentDao
import com.cfilm.app.data.local.dao.UserDao
import com.cfilm.app.data.local.entities.MovieEntity
import com.cfilm.app.data.local.entities.SearchHistoryEntity
import com.cfilm.app.data.local.entities.UserContentEntity
import com.cfilm.app.data.local.entities.UserEntity

@Database(
    entities = [UserContentEntity::class, MovieEntity::class, UserEntity::class, SearchHistoryEntity::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PelisDatabase : RoomDatabase() {
    abstract val userContentDao: UserContentDao
    abstract val movieDao: MovieDao
    abstract val userDao: UserDao
    abstract val searchHistoryDao: SearchHistoryDao

    companion object {
        const val DATABASE_NAME = "pelis_el_primazo_db"
    }
}
