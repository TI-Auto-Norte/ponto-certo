package app.pontocerto

import app.pontocerto.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test fun compara_versoes() {
        assertTrue(UpdateChecker.isNewer("1.1.0", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("v1.10.0", "1.9.3"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.1"))
    }

    private val json = """{"tag_name":"v1.2.0","html_url":"https://github.com/x/y/releases/tag/v1.2.0","body":"Novidades",
        "draft":false,"prerelease":false,"assets":[{"name":"PontoCerto-1.2.0.apk","browser_download_url":"https://github.com/x/y/releases/download/v1.2.0/PontoCerto-1.2.0.apk"}]}"""

    @Test fun le_release() {
        val r = UpdateChecker.parse(json)!!
        assertEquals("1.2.0", r.version)
        assertTrue(r.apkUrl.endsWith(".apk"))
        assertEquals("Novidades", r.notes)
    }

    @Test fun ignora_prerelease_e_sem_apk() {
        assertNull(UpdateChecker.parse(json.replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(UpdateChecker.parse("""{"tag_name":"v1.2.0","assets":[]}"""))
    }
}
