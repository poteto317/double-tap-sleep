package dev.doubletapsleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenTest {

    @Test
    fun recognizesCredentialInputIds() {
        listOf(
            "element:BouncerContent",
            "com.android.systemui:id/keyguard_security_container",
            "com.android.systemui:id/pinEntry",
            "com.android.systemui:id/simPinEntry",
            "com.android.systemui:id/passwordEntry",
            "com.android.systemui:id/lockPatternView",
        ).forEach { assertTrue(it, isCredentialInputId(it)) }
    }

    @Test
    fun ignoresPlainLockScreenIds() {
        listOf(
            null,
            "element:lockscreen",
            "com.android.systemui:id/keyguard_root_view",
            "com.android.systemui:id/keyguard_long_press",
            "com.android.systemui:id/device_entry_icon_view",
            "com.android.systemui:id/notificationShelf",
        ).forEach { assertFalse(it, isCredentialInputId(it)) }
    }
}
