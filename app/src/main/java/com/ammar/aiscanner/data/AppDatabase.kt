package com.ammar.aiscanner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    @Query("SELECT * FROM documents WHERE saved = 1")
    suspend fun allSaved(): List<ScanDocument>

    @Upsert
    suspend fun upsert(doc: ScanDocument)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ScanDocument::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DocumentDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("merchant", "receiptDate", "total", "tax", "currency").forEach { col ->
                    db.execSQL("ALTER TABLE documents ADD COLUMN $col TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "scanner.db"
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
