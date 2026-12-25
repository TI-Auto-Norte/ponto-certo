package app.pontocerto

import app.pontocerto.data.MailProvider
import app.pontocerto.health.HealthCheck
import app.pontocerto.health.HealthFix
import app.pontocerto.health.HealthInputs
import app.pontocerto.health.HealthLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class HealthCheckTest {
    private val now = LocalDateTime.of(2027, 1, 13, 10, 0)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val healthy = HealthInputs(
        now = now, notificationsAllowed = true, reminderChannelOn = true, exactAlarmsAllowed = true,
        batteryUnrestricted = true, provider = MailProvider.IMAP, email = "fulano@gmail.com", passwordSet = true,
        lastSyncAt = ms(now.minusMinutes(20)), lastSyncError = null, lastReceipt = now.minusHours(2),
        autoSearchEnabled = true, alarmsEnabled = true, hasWorkDays = true, nextReminder = now.plusHours(2),
        currentVersion = "1.3.0", updateVersion = null,
    )

    private fun item(i: HealthInputs, id: String) = HealthCheck.evaluate(i).first { it.id == id }

    @Test fun tudoCerto() {
        val items = HealthCheck.evaluate(healthy)
        assertTrue(items.all { it.level == HealthLevel.OK })
        assertEquals(HealthLevel.OK to "Tudo certo", HealthCheck.summary(items))
    }

    @Test fun semEmailOuSenha() {
        assertEquals(HealthLevel.ERROR, item(healthy.copy(email = ""), "mail").level)
        assertEquals(HealthFix.MAIL_SETTINGS, item(healthy.copy(passwordSet = false), "mail").fix)
        // Sem e-mail não faz sentido avaliar busca e comprovantes.
        assertTrue(HealthCheck.evaluate(healthy.copy(email = "")).none { it.id == "sync" || it.id == "receipt" })
    }

    @Test fun buscaComErroTraduzida() {
        val it = item(healthy.copy(lastSyncError = "Falha de login IMAP: verifique e-mail e senha de app"), "sync")
        assertEquals(HealthLevel.ERROR, it.level)
        assertTrue(it.detail.contains("senha de app"))
        assertEquals(HealthFix.SYNC_NOW, it.fix)
    }

    @Test fun buscaParadaEComprovanteAntigo() {
        assertEquals(HealthLevel.WARN, item(healthy.copy(lastSyncAt = ms(now.minusDays(5))), "sync").level)
        assertEquals(HealthLevel.WARN, item(healthy.copy(lastSyncAt = 0), "sync").level)
        assertEquals(HealthLevel.WARN, item(healthy.copy(lastReceipt = now.minusDays(6)), "receipt").level)
        assertEquals(HealthLevel.WARN, item(healthy.copy(lastReceipt = null), "receipt").level)
        assertEquals(HealthLevel.OK, item(healthy.copy(lastReceipt = now.minusDays(3)), "receipt").level) // fim de semana prolongado
    }

    @Test fun permissoes() {
        val i = healthy.copy(notificationsAllowed = false, exactAlarmsAllowed = false, batteryUnrestricted = false)
        assertEquals(HealthLevel.ERROR, item(i, "notif").level)
        assertEquals(HealthLevel.ERROR, item(i, "exact").level)
        assertEquals(HealthLevel.WARN, item(i, "battery").level)
        assertEquals(HealthLevel.ERROR to "2 problemas impedem o app de funcionar", HealthCheck.summary(HealthCheck.evaluate(i)))
        // Canal de lembretes só aparece quando as notificações estão permitidas.
        assertEquals(HealthFix.REMINDER_CHANNEL, item(healthy.copy(reminderChannelOn = false), "channel").fix)
    }

    @Test fun lembretesEVersao() {
        assertEquals(HealthLevel.WARN, item(healthy.copy(alarmsEnabled = false), "alarms").level)
        assertEquals(HealthLevel.WARN, item(healthy.copy(nextReminder = null), "alarms").level)
        assertEquals(HealthLevel.WARN, item(healthy.copy(autoSearchEnabled = false), "auto").level)
        val v = item(healthy.copy(updateVersion = "1.4.0"), "version")
        assertEquals(HealthFix.UPDATE, v.fix)
        assertEquals(HealthLevel.WARN to "1 ponto de atenção", HealthCheck.summary(listOf(v)))
    }
}
