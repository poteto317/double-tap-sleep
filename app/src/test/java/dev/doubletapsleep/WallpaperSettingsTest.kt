package dev.doubletapsleep

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperSettingsTest {

    /** 値は文字列なので、クラスの名前を変えて食い違ってもビルドは通ってしまう。 */
    @Test
    fun settingsActivityMatchesClassName() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val wallpaper = factory.newDocumentBuilder()
            .parse(File("src/main/res/xml/wallpaper.xml")).documentElement

        assertEquals(
            SettingsActivity::class.java.name,
            wallpaper.getAttributeNS("http://schemas.android.com/apk/res/android", "settingsActivity"),
        )
    }
}
