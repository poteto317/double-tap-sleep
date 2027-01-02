package dev.doubletapsleep

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class VideoManifestTest {
    private val manifest = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))

    private fun Element.android(name: String) =
        getAttributeNS("http://schemas.android.com/apk/res/android", name)

    private fun elements(tag: String): List<Element> {
        val nodes = manifest.getElementsByTagName(tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }

    @Test
    fun recordingCanOnlyBeStartedWithinThisApp() {
        val activity = elements("activity").single { it.android("name") == ".VideoActivity" }
        val service = elements("service").single { it.android("name") == ".VideoService" }
        assertEquals("false", activity.android("exported"))
        assertEquals("false", service.android("exported"))
        assertEquals(setOf("camera", "microphone"), service.android("foregroundServiceType").split("|").toSet())
    }

    @Test
    fun declaresRecordingPermissionsWithoutRequiringAMicrophoneToInstall() {
        val permissions = elements("uses-permission").map { it.android("name") }
        for (permission in listOf("CAMERA", "RECORD_AUDIO", "FOREGROUND_SERVICE",
                "FOREGROUND_SERVICE_CAMERA", "FOREGROUND_SERVICE_MICROPHONE")) {
            assertTrue(permission, "android.permission.$permission" in permissions)
        }
        val microphone = elements("uses-feature").single { it.android("name") == "android.hardware.microphone" }
        assertEquals("false", microphone.android("required"))
    }
}
