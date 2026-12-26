package dev.doubletapsleep

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test

/** XMLに書いた設定画面の名前は文字列なので、クラスの名前を変えて食い違ってもビルドは通ってしまう。 */
class SettingsActivityReferenceTest {

    @Test
    fun wallpaperOpensSettingsActivity() {
        assertEquals(SettingsActivity::class.java.name, settingsActivityIn("wallpaper.xml"))
    }

    @Test
    fun accessibilityServiceOpensSettingsActivity() {
        assertEquals(SettingsActivity::class.java.name, settingsActivityIn("accessibility_service.xml"))
    }

    private fun settingsActivityIn(fileName: String): String {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(File("src/main/res/xml/$fileName")).documentElement
        return root.getAttributeNS("http://schemas.android.com/apk/res/android", "settingsActivity")
    }
}
