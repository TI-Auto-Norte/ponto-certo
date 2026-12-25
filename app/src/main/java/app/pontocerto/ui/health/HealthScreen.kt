package app.pontocerto.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pontocerto.health.HealthCheck
import app.pontocerto.health.HealthFix
import app.pontocerto.health.HealthItem
import app.pontocerto.health.HealthLevel
import app.pontocerto.ui.components.SectionTitle
import app.pontocerto.ui.components.SurfaceCard
import app.pontocerto.ui.theme.LocalExtra

@Composable
fun healthColor(level: HealthLevel): Color {
    val e = LocalExtra.current
    return when (level) {
        HealthLevel.OK -> e.success
        HealthLevel.WARN -> e.warning
        HealthLevel.ERROR -> e.danger
    }
}

/**
 * Lista de verificação: o que precisa estar certo para os lembretes e a busca funcionarem,
 * com um botão para corrigir cada item.
 */
@Composable
fun HealthScreen(
    items: List<HealthItem>,
    onFix: (HealthFix) -> Unit,
    onBack: () -> Unit,
    onRecheck: () -> Unit,
    onWizard: () -> Unit,
) {
    val (level, summary) = HealthCheck.summary(items)
    val problems = items.filter { it.level != HealthLevel.OK }.sortedByDescending { it.level.ordinal }
    val ok = items.filter { it.level == HealthLevel.OK }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar", tint = MaterialTheme.colorScheme.onBackground) }
                Text("Saúde do app", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                IconButton(onClick = onRecheck) { Icon(Icons.Outlined.Refresh, "Verificar de novo", tint = MaterialTheme.colorScheme.onBackground) }
            }
        }
        item {
            val c = healthColor(level)
            Surface(shape = RoundedCornerShape(24.dp), color = c.copy(alpha = 0.14f), contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (level) { HealthLevel.OK -> Icons.Outlined.CheckCircle; HealthLevel.WARN -> Icons.Outlined.WarningAmber; HealthLevel.ERROR -> Icons.Outlined.ErrorOutline },
                        null, tint = c, modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(summary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            when (level) {
                                HealthLevel.OK -> "Lembretes e busca de comprovantes funcionando."
                                HealthLevel.WARN -> "O app funciona, mas pode atrasar ou deixar de avisar."
                                HealthLevel.ERROR -> "Corrija os itens em vermelho para o app funcionar."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (problems.isNotEmpty()) {
            item { SectionTitle("Precisa de atenção") }
            items(problems, key = { it.id }) { HealthRow(it, onFix) }
        }
        if (ok.isNotEmpty()) {
            item { SectionTitle("Funcionando") }
            item {
                SurfaceCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                    ok.forEach { HealthLine(it) }
                }
            }
        }
        item {
            OutlinedButton(onClick = onWizard, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Refazer o assistente de configuração")
            }
        }
    }
}

@Composable
private fun HealthRow(item: HealthItem, onFix: (HealthFix) -> Unit) {
    SurfaceCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 6.dp).size(12.dp).clip(CircleShape).background(healthColor(item.level)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (item.fixLabel != null && item.fix != HealthFix.NONE) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                FilledTonalButton(onClick = { onFix(item.fix) }) { Text(item.fixLabel) }
            }
        }
    }
}

@Composable
private fun HealthLine(item: HealthItem) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CheckCircle, null, tint = healthColor(item.level), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge)
            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Cartão-resumo para o topo de Ajustes. */
@Composable
fun HealthSummaryCard(items: List<HealthItem>, onOpen: () -> Unit) {
    val (level, summary) = HealthCheck.summary(items)
    val c = healthColor(level)
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(20.dp), color = c.copy(alpha = 0.12f), contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (level) { HealthLevel.OK -> Icons.Outlined.CheckCircle; HealthLevel.WARN -> Icons.Outlined.WarningAmber; HealthLevel.ERROR -> Icons.Outlined.ErrorOutline },
                null, tint = c,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Saúde do app", style = MaterialTheme.typography.titleSmall)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpen) { Text("Ver") }
        }
    }
}
