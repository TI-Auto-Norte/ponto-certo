package app.pontocerto.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalTime

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {

    private object K {
        val weeklyHours = doublePreferencesKey("weeklyHours")
        val workDays = stringPreferencesKey("workDays")
        val daysOff = stringPreferencesKey("daysOff")
        val vacations = stringPreferencesKey("vacations")
        val entry = stringPreferencesKey("entry")
        val lunchStart = stringPreferencesKey("lunchStart")
        val lunchMinutes = intPreferencesKey("lunchMinutes")
        val exit = stringPreferencesKey("exit")
        val tolerance = intPreferencesKey("tolerance")
        val provider = stringPreferencesKey("provider")
        val email = stringPreferencesKey("email")
        val imapHost = stringPreferencesKey("imapHost")
        val mailFolder = stringPreferencesKey("mailFolder")
        val sender = stringPreferencesKey("sender")
        val subject = stringPreferencesKey("subject")
        val daysBack = intPreferencesKey("daysBack")
        val receivedFallback = booleanPreferencesKey("receivedFallback")
        val autoEnabled = booleanPreferencesKey("autoEnabled")
        val autoInterval = intPreferencesKey("autoInterval")
        val autoWindow = intPreferencesKey("autoWindow")
        val alarms = booleanPreferencesKey("alarms")
        val alarmBefore = intPreferencesKey("alarmBefore")
        val lateAlert = booleanPreferencesKey("lateAlert")
        val notifyDetected = booleanPreferencesKey("notifyDetected")
        val overtimeAlert = booleanPreferencesKey("overtimeAlert")
        val restAlert = booleanPreferencesKey("restAlert")
        val themeId = stringPreferencesKey("themeId")
        val themeMode = stringPreferencesKey("themeMode")
        val layout = stringPreferencesKey("layout")
        val lastSyncAt = longPreferencesKey("lastSyncAt")
        val onboardingDone = booleanPreferencesKey("onboardingDone")
        val lastSyncError = stringPreferencesKey("lastSyncError")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    /**
     * Versões antigas gravavam assunto "ponto" e remetente vazio como padrão, o que
     * descarta os e-mails "Carol: Comprovante Clock-In". Troca pelos padrões atuais.
     */
    suspend fun migrate() {
        context.dataStore.edit { prefs ->
            if (prefs[K.subject] == "ponto" && prefs[K.sender].isNullOrBlank()) {
                val d = Settings()
                prefs[K.subject] = d.subjectFilter
                prefs[K.sender] = d.senderFilter
            }
        }
    }

    suspend fun current(): Settings = settings.first()

    suspend fun update(transform: (Settings) -> Settings) {
        context.dataStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs.write(updated)
        }
    }

    suspend fun markSync(error: String?) {
        context.dataStore.edit { prefs ->
            if (error == null) {
                prefs[K.lastSyncAt] = System.currentTimeMillis()
                prefs.remove(K.lastSyncError)
            } else {
                prefs[K.lastSyncError] = error
            }
        }
    }

    // ---- Senha de app (IMAP) guardada criptografada ----
    private val secure by lazy {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun imapPassword(): String = secure.getString("imapPassword", "") ?: ""
    fun setImapPassword(value: String) = secure.edit().putString("imapPassword", value).apply()

    // ---- (de)serialização ----
    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            weeklyHours = this[K.weeklyHours] ?: d.weeklyHours,
            workDays = this[K.workDays]?.let { s ->
                s.split(',').filter { it.isNotBlank() }.map { DayOfWeek.valueOf(it) }.toSet()
            } ?: d.workDays,
            daysOff = this[K.daysOff]?.split(',')?.mapNotNull { runCatching { java.time.LocalDate.parse(it.trim()) }.getOrNull() }?.toSet()
                ?: d.daysOff,
            vacations = this[K.vacations]?.let(Vacation::decode) ?: d.vacations,
            entryTime = this[K.entry]?.let(LocalTime::parse) ?: d.entryTime,
            lunchStart = this[K.lunchStart]?.let(LocalTime::parse) ?: d.lunchStart,
            lunchMinutes = this[K.lunchMinutes] ?: d.lunchMinutes,
            exitTime = this[K.exit]?.let(LocalTime::parse) ?: d.exitTime,
            toleranceMinutes = this[K.tolerance] ?: d.toleranceMinutes,
            provider = this[K.provider]?.let { runCatching { MailProvider.valueOf(it) }.getOrNull() } ?: d.provider,
            email = this[K.email] ?: d.email,
            imapHost = this[K.imapHost] ?: d.imapHost,
            mailFolder = this[K.mailFolder] ?: d.mailFolder,
            senderFilter = this[K.sender] ?: d.senderFilter,
            subjectFilter = this[K.subject] ?: d.subjectFilter,
            daysBack = this[K.daysBack] ?: d.daysBack,
            useReceivedTimeFallback = this[K.receivedFallback] ?: d.useReceivedTimeFallback,
            autoSearchEnabled = this[K.autoEnabled] ?: d.autoSearchEnabled,
            autoSearchIntervalMin = this[K.autoInterval] ?: d.autoSearchIntervalMin,
            autoSearchWindowMin = this[K.autoWindow] ?: d.autoSearchWindowMin,
            alarmsEnabled = this[K.alarms] ?: d.alarmsEnabled,
            alarmMinutesBefore = this[K.alarmBefore] ?: d.alarmMinutesBefore,
            lateAlertEnabled = this[K.lateAlert] ?: d.lateAlertEnabled,
            notifyOnDetected = this[K.notifyDetected] ?: d.notifyOnDetected,
            overtimeAlertEnabled = this[K.overtimeAlert] ?: d.overtimeAlertEnabled,
            restAlertEnabled = this[K.restAlert] ?: d.restAlertEnabled,
            themeId = this[K.themeId] ?: d.themeId,
            themeMode = this[K.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            layoutStyle = this[K.layout]?.let { runCatching { LayoutStyle.valueOf(it) }.getOrNull() } ?: d.layoutStyle,
            lastSyncAt = this[K.lastSyncAt] ?: 0L,
            // Quem já usava o app antes do assistente (e-mail preenchido) não vê o assistente.
            onboardingDone = this[K.onboardingDone] ?: !this[K.email].isNullOrBlank(),
            lastSyncError = this[K.lastSyncError],
        )
    }

    private fun MutablePreferences.write(s: Settings) {
        this[K.weeklyHours] = s.weeklyHours
        this[K.onboardingDone] = s.onboardingDone
        this[K.workDays] = s.workDays.sortedBy { it.value }.joinToString(",") { it.name }
        // Guarda folgas de até 1 ano atrás (o histórico usa as passadas para não contar saldo negativo).
        val keepFrom = java.time.LocalDate.now().minusYears(1)
        this[K.daysOff] = s.daysOff.filter { !it.isBefore(keepFrom) }.sorted().joinToString(",")
        this[K.vacations] = Vacation.encode(s.vacations.filter { !it.end.isBefore(keepFrom) })
        this[K.entry] = s.entryTime.toString()
        this[K.lunchStart] = s.lunchStart.toString()
        this[K.lunchMinutes] = s.lunchMinutes
        this[K.exit] = s.exitTime.toString()
        this[K.tolerance] = s.toleranceMinutes
        this[K.provider] = s.provider.name
        this[K.email] = s.email.trim()
        this[K.imapHost] = s.imapHost.trim()
        this[K.mailFolder] = s.mailFolder.trim()
        this[K.sender] = s.senderFilter
        this[K.subject] = s.subjectFilter
        this[K.daysBack] = s.daysBack
        this[K.receivedFallback] = s.useReceivedTimeFallback
        this[K.autoEnabled] = s.autoSearchEnabled
        this[K.autoInterval] = s.autoSearchIntervalMin
        this[K.autoWindow] = s.autoSearchWindowMin
        this[K.alarms] = s.alarmsEnabled
        this[K.alarmBefore] = s.alarmMinutesBefore
        this[K.lateAlert] = s.lateAlertEnabled
        this[K.notifyDetected] = s.notifyOnDetected
        this[K.overtimeAlert] = s.overtimeAlertEnabled
        this[K.restAlert] = s.restAlertEnabled
        this[K.themeId] = s.themeId
        this[K.themeMode] = s.themeMode.name
        this[K.layout] = s.layoutStyle.name
    }
}
