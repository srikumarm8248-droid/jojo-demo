package com.widgetverse.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "widget_designs")
data class WidgetDesignEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val kind: String,
    val stylePack: String,
    val columns: Int,
    val rows: Int,
    val documentJson: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "placed_widgets")
data class PlacedWidgetEntity(
    @PrimaryKey val appWidgetId: Int,
    val designId: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    @PrimaryKey val cacheKey: String, // e.g. "bengaluru|C"
    val city: String,
    val unit: String,
    val temperature: Double,
    val weatherCode: Int,
    val conditionText: String,
    val updatedAtMillis: Long
)

@Dao
interface WidgetDao {
    @Query("SELECT * FROM widget_designs ORDER BY updatedAtMillis DESC")
    fun observeAllDesigns(): Flow<List<WidgetDesignEntity>>

    @Query("SELECT * FROM widget_designs")
    suspend fun getAllDesignsOnce(): List<WidgetDesignEntity>

    @Query("SELECT * FROM widget_designs ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getLatestDesign(): WidgetDesignEntity?

    @Query("SELECT * FROM widget_designs WHERE id = :id LIMIT 1")
    suspend fun getDesignById(id: String): WidgetDesignEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDesign(design: WidgetDesignEntity)

    @Query("DELETE FROM widget_designs WHERE id = :id")
    suspend fun deleteDesign(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlacedWidget(placed: PlacedWidgetEntity)

    @Query("SELECT designId FROM placed_widgets WHERE appWidgetId = :appWidgetId LIMIT 1")
    suspend fun getDesignIdForAppWidget(appWidgetId: Int): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeather(weather: WeatherCacheEntity)

    @Query("SELECT * FROM weather_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getWeather(cacheKey: String): WeatherCacheEntity?
}

@Database(
    entities = [WidgetDesignEntity::class, PlacedWidgetEntity::class, WeatherCacheEntity::class],
    version = 2,
    exportSchema = false
)
abstract class WidgetDatabase : RoomDatabase() {
    abstract fun widgetDao(): WidgetDao

    companion object {
        @Volatile
        private var INSTANCE: WidgetDatabase? = null

        fun getInstance(context: Context): WidgetDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WidgetDatabase::class.java,
                    "widgetverse.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
