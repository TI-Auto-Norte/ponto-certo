package app.pontocerto.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PunchSource { EMAIL, MANUAL }

/**
 * Uma batida de ponto. Batidas excluídas pelo usuário ficam marcadas como [deleted]
 * para que a próxima sincronização não as importe de novo a partir do mesmo e-mail.
 */
@Entity(
    tableName = "punches",
    indices = [Index(value = ["messageId"], unique = true), Index("timestamp")]
)
data class Punch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Momento da batida, em epoch millis. */
    val timestamp: Long,
    val source: PunchSource,
    /** Identificador do e-mail de origem (null para batidas manuais). */
    val messageId: String? = null,
    /** NSR do comprovante, quando encontrado. */
    val nsr: String? = null,
    val note: String? = null,
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
