package com.ammar.aiscanner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE saved = 1 ORDER BY updatedAt DESC")
    fun observeSaved(): Flow<List<ScanDocument>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observe(id: String): Flow<ScanDocument?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: String): ScanDocument?

    @Query("SELECT * FROM documents WHERE saved = 0")
    suspend fun drafts(): List<ScanDocument>

    @Upsert
    suspend fun upsert(doc: ScanDocument)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ScanDocument::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DocumentDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "scanner.db"
                ).build().also { instance = it }
            }
    }
}
