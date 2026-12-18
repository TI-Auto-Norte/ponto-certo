package app.pontocerto

import app.pontocerto.email.GmailApiSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderQueryTest {
    @Test fun vazioBuscaEmTudo() = assertNull(GmailApiSource.gmailLabelQuery("  "))
    @Test fun caixaDeEntrada() = assertEquals("in:inbox", GmailApiSource.gmailLabelQuery("INBOX"))
    @Test fun marcadorComEspacoEBarra() = assertEquals("label:rh-ponto-carol", GmailApiSource.gmailLabelQuery("RH/Ponto Carol"))
}
