package app.pontocerto

import app.pontocerto.ui.theme.Palettes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Diálogos (diagnóstico, calendário, relógio) precisam de fundo opaco em todos os temas. */
class DialogBackgroundTest {
    @Test fun fundoDeDialogoOpacoEmTodosOsTemas() {
        for (p in Palettes.all) for (dark in listOf(false, true)) {
            assertEquals("${p.name} dark=$dark", 1f, p.scheme(dark).surfaceContainerHigh.alpha, 0.001f)
        }
    }
}
