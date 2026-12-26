package app.pontocerto.health

import app.pontocerto.data.MailProvider
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HealthLevel { OK, WARN, ERROR }

/** O que o botão de cada item faz. */
enum class HealthFix { NONE, NOTIFICATIONS, REMINDER_CHANNEL, EXACT_ALARMS, BATTERY, MAIL_SETTINGS, SYNC_NOW, AUTO_SEARCH, ALARMS, UPDATE }

data class HealthItem(
    val id: String,
    val title: String,
    val detail: String,
    val level: HealthLevel,
    val fix: HealthFix = HealthFix.NONE,
    val fixLabel: String? = null,
)

/** Tudo o que a verificação precisa saber; montado na tela a partir do sistema e do app. */
data class HealthInputs(
    val now: LocalDateTime,
    val notificationsAllowed: Boolean,
    val reminderChannelOn: Boolean,
    val exactAlarmsAllowed: Boolean,
    val batteryUnrestricted: Boolean,
    val provider: MailProvider,
    val email: String,
    val passwordSet: Boolean,
    val lastSyncAt: Long,
    val lastSyncError: String?,
    val lastReceipt: LocalDateTime?,
    val autoSearchEnabled: Boolean,
    val alarmsEnabled: Boolean,
    val hasWorkDays: Boolean,
    val nextReminder: LocalDateTime?,
    val currentVersion: String,
    val updateVersion: String?,
)

object HealthCheck {
    private val ptBR = Locale("pt", "BR")
    private val dayTime = DateTimeFormatter.ofPattern("EEE dd/MM 'às' HH:mm", ptBR)
    private val time = DateTimeFormatter.ofPattern("HH:mm", ptBR)

    fun evaluate(i: HealthInputs): List<HealthItem> = buildList {
        // ---- E-mail
        val mailOk = i.email.isNotBlank() && (i.provider != MailProvider.IMAP || i.passwordSet)
        add(
            when {
                i.email.isBlank() -> HealthItem("mail", "E-mail não configurado", "Sem o e-mail o app não encontra os comprovantes.", HealthLevel.ERROR, HealthFix.MAIL_SETTINGS, "Configurar")
                i.provider == MailProvider.IMAP && !i.passwordSet -> HealthItem("mail", "Falta a senha de app", "Informe a senha de app do Gmail (16 letras).", HealthLevel.ERROR, HealthFix.MAIL_SETTINGS, "Configurar")
                else -> HealthItem("mail", "E-mail configurado", i.email, HealthLevel.OK)
            }
        )

        // ---- Última busca
        if (mailOk) add(
            when {
                i.lastSyncError != null -> HealthItem("sync", "A última busca falhou", friendlyError(i.lastSyncError), HealthLevel.ERROR, HealthFix.SYNC_NOW, "Tentar de novo")
                i.lastSyncAt <= 0L -> HealthItem("sync", "Nenhuma busca feita ainda", "Faça uma busca para conferir se o e-mail está funcionando.", HealthLevel.WARN, HealthFix.SYNC_NOW, "Buscar agora")
                else -> {
                    val at = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(i.lastSyncAt), java.time.ZoneId.systemDefault())
                    val days = Duration.between(at, i.now).toDays()
                    if (days >= 4) HealthItem("sync", "Sem buscas há $days dias", "Última busca ${at.format(dayTime)}. A busca automática pode estar sendo bloqueada pela bateria.", HealthLevel.WARN, HealthFix.SYNC_NOW, "Buscar agora")
                    else HealthItem("sync", "Busca funcionando", "Última busca ${when(at.toLocalDate()) { i.now.toLocalDate() -> "hoje às ${at.format(time)}"; else -> at.format(dayTime) }}.", HealthLevel.OK)
                }
            }
        )

        // ---- Último comprovante
        if (mailOk) add(
            when (val r = i.lastReceipt) {
                null -> HealthItem("receipt", "Nenhum comprovante lido ainda", "Se você já bateu o ponto, use \"Diagnosticar busca\" em Ajustes para ver o motivo.", HealthLevel.WARN, HealthFix.SYNC_NOW, "Buscar agora")
                else -> {
                    val days = Duration.between(r, i.now).toDays()
                    if (days >= 5) HealthItem("receipt", "Último comprovante há $days dias", "Lido ${r.format(dayTime)}. Se esteve trabalhando nesse tempo, algo impede a leitura.", HealthLevel.WARN, HealthFix.SYNC_NOW, "Buscar agora")
                    else HealthItem("receipt", "Comprovantes chegando", "Último lido: ${r.format(dayTime)}.", HealthLevel.OK)
                }
            }
        )

        // ---- Permissões
        add(
            if (i.notificationsAllowed) HealthItem("notif", "Notificações permitidas", "Os lembretes aparecem na tela.", HealthLevel.OK)
            else HealthItem("notif", "Notificações bloqueadas", "Sem isso os lembretes e alertas não aparecem.", HealthLevel.ERROR, HealthFix.NOTIFICATIONS, "Permitir")
        )
        if (i.notificationsAllowed && !i.reminderChannelOn) add(
            HealthItem("channel", "Lembretes silenciados", "A categoria \"Lembretes de ponto\" está desativada nas notificações do Android.", HealthLevel.ERROR, HealthFix.REMINDER_CHANNEL, "Ativar")
        )
        add(
            if (i.exactAlarmsAllowed) HealthItem("exact", "Alarmes exatos permitidos", "Os lembretes tocam no minuto certo.", HealthLevel.OK)
            else HealthItem("exact", "Alarmes exatos bloqueados", "Os lembretes podem atrasar vários minutos.", HealthLevel.ERROR, HealthFix.EXACT_ALARMS, "Permitir")
        )
        add(
            if (i.batteryUnrestricted) HealthItem("battery", "Bateria sem restrição", "O Android não suspende o app.", HealthLevel.OK)
            else HealthItem("battery", "App com restrição de bateria", "O Android pode atrasar a busca automática e o widget. Toque em Ajustar → Bateria → Sem restrições.", HealthLevel.WARN, HealthFix.BATTERY, "Ajustar")
        )

        // ---- Lembretes e busca automática
        add(
            when {
                !i.alarmsEnabled -> HealthItem("alarms", "Lembretes desligados", "O app não avisa antes das batidas.", HealthLevel.WARN, HealthFix.ALARMS, "Ligar")
                !i.hasWorkDays -> HealthItem("alarms", "Nenhum dia de trabalho marcado", "Marque os dias em Ajustes → Jornada.", HealthLevel.WARN, HealthFix.MAIL_SETTINGS, "Abrir ajustes")
                i.nextReminder == null -> HealthItem("alarms", "Nenhum lembrete agendado", "Confira a jornada, as folgas e as férias.", HealthLevel.WARN)
                else -> HealthItem("alarms", "Próximo lembrete", i.nextReminder.format(dayTime).replaceFirstChar { it.uppercase() } + ".", HealthLevel.OK)
            }
        )
        add(
            if (i.autoSearchEnabled) HealthItem("auto", "Busca automática ligada", "Procura o comprovante quando chega a hora de cada batida.", HealthLevel.OK)
            else HealthItem("auto", "Busca automática desligada", "As batidas só entram quando você toca em Atualizar.", HealthLevel.WARN, HealthFix.AUTO_SEARCH, "Ligar")
        )

        // ---- Versão
        add(
            if (i.updateVersion != null) HealthItem("version", "Nova versão ${i.updateVersion} disponível", "Você está na ${i.currentVersion}.", HealthLevel.WARN, HealthFix.UPDATE, "Atualizar")
            else HealthItem("version", "App atualizado", "Versão ${i.currentVersion}.", HealthLevel.OK)
        )
    }

    /** Traduz mensagens técnicas comuns para algo que o usuário entenda. */
    fun friendlyError(e: String): String = when {
        e.contains("login", true) || e.contains("authentic", true) || e.contains("senha", true) ->
            "E-mail ou senha de app incorretos. Gere uma nova senha de app e cole em Ajustes."
        e.contains("UnknownHost", true) || e.contains("Unable to resolve", true) || e.contains("timed out", true) || e.contains("timeout", true) || e.contains("connect", true) ->
            "Sem conexão com o servidor de e-mail. Confira a internet e tente de novo."
        e.contains("Pasta", true) -> e
        else -> e
    }

    fun summary(items: List<HealthItem>): Pair<HealthLevel, String> {
        val errors = items.count { it.level == HealthLevel.ERROR }
        val warns = items.count { it.level == HealthLevel.WARN }
        return when {
            errors > 0 -> HealthLevel.ERROR to (if (errors == 1) "1 problema impede o app de funcionar" else "$errors problemas impedem o app de funcionar")
            warns > 0 -> HealthLevel.WARN to (if (warns == 1) "1 ponto de atenção" else "$warns pontos de atenção")
            else -> HealthLevel.OK to "Tudo certo"
        }
    }
}
