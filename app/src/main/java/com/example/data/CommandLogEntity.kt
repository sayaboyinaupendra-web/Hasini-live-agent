package com.example.data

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

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transcript: String,
    val languageCode: String,
    val intent: String,
    val reply: String,
    val rawJson: String,
    val source: String,
    val modelUsed: String?,
    val succeeded: Boolean,
    val statusDetail: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface CommandLogDao {
    @Query("SELECT * FROM command_logs ORDER BY timestamp DESC LIMIT 20")
    fun observeAll(): Flow<List<CommandLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: CommandLogEntity): Long

    @Query("DELETE FROM command_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM command_logs")
    suspend fun clearAll()
}

@Database(entities = [CommandLogEntity::class], version = 1, exportSchema = false)
abstract class VoiceAgentDatabase : RoomDatabase() {
    abstract fun commandLogDao(): CommandLogDao

    companion object {
        @Volatile
        private var INSTANCE: VoiceAgentDatabase? = null

        fun getInstance(context: Context): VoiceAgentDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoiceAgentDatabase::class.java,
                    "voiceagent_local.db"
                ).build().also { INSTANCE = it }
            }
    }
}
