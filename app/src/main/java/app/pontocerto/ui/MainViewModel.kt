package app.pontocerto.ui

import app.pontocerto.update.Release
import app.pontocerto.update.UpdateChecker
import android.app.Application
import android.app.PendingIntent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pontocerto.PontoApp
import app.pontocerto.data.Punch
import app.pontocerto.data.Settings
import app.pontocerto.domain.WorkDay
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toLocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface UiEvent {
    data class Message(val text: String, val undo: Punch? = null) : UiEvent
    data class Consent(val intent: PendingIntent) : UiEvent
}

data class HistoryState(
    val days: List<WorkDay> = emptyList(),
    val periodBalance: Long = 0,
    val periodWorked: Long = 0,
    val periodTarget: Long = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PontoApp
    private val repo = app.repository

    val settings: StateFlow<Settings?> = app.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Relógio que atualiza a tela (contador ao vivo, status das batidas). */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(LocalDateTime.now())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDateTime.now())

    private val today = now.map { it.toLocalDate() }.distinctUntilChanged()

    private val minuteTick = now.map { it.withSecond(0).withNano(0) }.distinctUntilChanged()

    /** Ontem + hoje, para checar interjornada. */
    private val recentPunches = today.flatMapLatest { d -> repo.observeRange(d.minusDays(1), d) }

    val todayState: StateFlow<TodayState?> = combine(settings, recentPunches, minuteTick) { s, punches, n ->
        if (s == null) return@combine null
        val d = n.toLocalDate()
        val todays = punches.filter { it.timestamp.toLocalDateTime().toLocalDate() == d }
        val yesterday = punches.filter { it.timestamp.toLocalDateTime().toLocalDate() != d }
        val expected = app.scheduler.effectiveExpected(s, d, todays)
        val day = WorkDayCalculator.compute(s, d, todays, n, expectedOverride = expected)
        TodayState(
            day = day,
            expected = expected,
            restMinutes = WorkDayCalculator.restBetween(yesterday, todays),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val historyDays = MutableStateFlow(30)

    val history: StateFlow<HistoryState> = combine(settings, historyDays, today) { s, n, d -> Triple(s, n, d) }
        .flatMapLatest { (s, n, d) ->
            val from = d.minusDays(n.toLong() - 1)
            repo.observeRange(from, d).map { punches ->
                if (s == null) return@map HistoryState()
                val byDay = punches.groupBy { it.timestamp.toLocalDateTime().toLocalDate() }
                val days = (0 until n).map { d.minusDays(it.toLong()) }.map { date ->
                    WorkDayCalculator.compute(s, date, byDay[date].orEmpty())
                }.filter { it.isWorkDay || it.isDayOff || it.punches.isNotEmpty() }
                // Hoje entra no saldo só depois de encerrado, para não "dever" horas no meio do dia.
                val closed = days.filter { it.date != d || it.punches.size >= 4 }
                HistoryState(
                    days = days,
                    periodBalance = closed.sumOf { it.balanceMinutes },
                    periodWorked = days.sumOf { it.workedMinutes },
                    periodTarget = closed.sumOf { it.targetMinutes },
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())

    val syncing = MutableStateFlow(false)

    /** Versão nova publicada no GitHub, se houver (checada ao abrir o app). */
    val update = MutableStateFlow<Release?>(null)

    init {
        viewModelScope.launch { update.value = UpdateChecker.check() }
    }

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun refresh(daysBack: Int? = null) {
        if (syncing.value) return
        viewModelScope.launch {
            syncing.value = true
            val r = repo.sync(daysBack)
            syncing.value = false
            when {
                r.consent != null -> _events.send(UiEvent.Consent(r.consent))
                r.error != null -> _events.send(UiEvent.Message("Erro: ${r.error}"))
                r.newPunches.isEmpty() -> _events.send(UiEvent.Message("Nenhuma batida nova (${r.scanned} e-mails verificados)"))
                else -> _events.send(UiEvent.Message("${r.newPunches.size} batida(s) nova(s) lançada(s) ✓"))
            }
            app.scheduler.rescheduleAll()
        }
    }

    fun addManual(at: LocalDateTime) = viewModelScope.launch {
        repo.addManual(at)
        app.scheduler.rescheduleAll()
        _events.send(UiEvent.Message("Batida manual lançada"))
    }

    fun delete(p: Punch) = viewModelScope.launch {
        repo.delete(p)
        app.scheduler.rescheduleAll()
        _events.send(UiEvent.Message("Batida excluída", undo = p))
    }

    fun restore(p: Punch) = viewModelScope.launch {
        repo.restore(p)
        app.scheduler.rescheduleAll()
    }

    /** Marca/desmarca um dia como folga (sem lembretes, sem saldo negativo). */
    fun toggleDayOff(date: LocalDate) = update { s ->
        s.copy(daysOff = if (date in s.daysOff) s.daysOff - date else s.daysOff + date)
    }

    /** Encerra as férias que incluem [date]: o último dia passa a ser a véspera. */
    fun endVacation(date: LocalDate) = update { s ->
        s.copy(vacations = s.vacations.mapNotNull { v ->
            when {
                date !in v -> v
                !v.start.isBefore(date) -> null
                else -> v.copy(end = date.minusDays(1))
            }
        })
    }

    fun update(transform: (Settings) -> Settings) = viewModelScope.launch {
        app.settingsStore.update(transform)
    }

    /** Lista as pastas da conta; em caso de erro, mostra a mensagem e devolve null. */
    suspend fun listFolders(): List<String>? {
        val r = repo.listFolders()
        r.exceptionOrNull()?.let { e ->
            if (e is app.pontocerto.email.ConsentRequiredException) _events.send(UiEvent.Consent(e.intent))
            else _events.send(UiEvent.Message("Não foi possível listar as pastas: ${e.message}"))
        }
        return r.getOrNull()
    }

    suspend fun diagnose(): List<String> = repo.diagnose()
    suspend fun testConnection(days: Int) = repo.testConnection(days.toLong())
    suspend fun lastReceipt() = repo.lastReceipt()

    /** Próximo lembrete, para a tela de saúde. */
    suspend fun nextReminder(): LocalDateTime? {
        val s = app.settingsStore.current()
        val now = LocalDateTime.now()
        return app.scheduler.nextReminder(s, now.toLocalDate(), repo.day(now.toLocalDate()), now)
    }
    suspend fun deletedPunches() = repo.deletedRecent()

    fun imapPassword(): String = app.settingsStore.imapPassword()
    fun setImapPassword(v: String) = app.settingsStore.setImapPassword(v)

    fun message(text: String) = viewModelScope.launch { _events.send(UiEvent.Message(text)) }


    suspend fun allPunches() = repo.all()
}

data class TodayState(
    val day: WorkDay,
    val expected: Map<app.pontocerto.domain.Slot, LocalDateTime>,
    val restMinutes: Long?,
)
