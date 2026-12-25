package app.pontocerto.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PunchDao {
    @Query("SELECT * FROM punches WHERE deleted = 0 AND timestamp >= :from AND timestamp < :to ORDER BY timestamp")
    fun observeBetween(from: Long, to: Long): Flow<List<Punch>>

    @Query("SELECT * FROM punches WHERE deleted = 0 AND timestamp >= :from AND timestamp < :to ORDER BY timestamp")
    suspend fun between(from: Long, to: Long): List<Punch>

    @Query("SELECT * FROM punches WHERE deleted = 0 ORDER BY timestamp")
    suspend fun all(): List<Punch>

    @Query("SELECT * FROM punches WHERE deleted = 0 AND source = 'EMAIL' ORDER BY timestamp DESC LIMIT 1")
    suspend fun lastEmail(): Punch?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(punch: Punch): Long

    @Query("SELECT COUNT(*) FROM punches WHERE messageId = :messageId")
    suspend fun countByMessage(messageId: String): Int

    @Query("SELECT * FROM punches WHERE messageId = :messageId LIMIT 1")
    suspend fun byMessage(messageId: String): Punch?

    @Query("UPDATE punches SET deleted = 1 WHERE id = :id")
    suspend fun softDelete(id: Long)

    @Query("UPDATE punches SET deleted = 0 WHERE id = :id")
    suspend fun restore(id: Long)

    /** Batidas manuais podem ser removidas de verdade. */
    @Query("DELETE FROM punches WHERE id = :id AND source = 'MANUAL'")
    suspend fun hardDeleteManual(id: Long)

    /** Batidas de e-mail excluídas pelo usuário (para restaurar). */
    @Query("SELECT * FROM punches WHERE deleted = 1 AND source = 'EMAIL' AND timestamp >= :from ORDER BY timestamp DESC")
    suspend fun deletedSince(from: Long): List<Punch>

    /** Batidas manuais ativas num intervalo (para trocar pela do comprovante quando ele chega). */
    @Query("SELECT * FROM punches WHERE deleted = 0 AND source = 'MANUAL' AND timestamp >= :from AND timestamp <= :to")
    suspend fun manualBetween(from: Long, to: Long): List<Punch>

    @Query("DELETE FROM punches")
    suspend fun clearAll()
}
