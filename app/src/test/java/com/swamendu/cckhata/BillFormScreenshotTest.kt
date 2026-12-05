package com.swamendu.cckhata

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The first real look at a screen the emulator cannot reach. Robolectric gives a real Context
// and a real SQLite database, so a screen that reads stock and prefs renders as it does on the
// phone. If this test cannot set the screen up, it must fail rather than pass quietly - a check
// that never runs has cost this project three times already.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class BillFormScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun billFormRenders() {
        compose.setContent {
            MaterialTheme { BillForm(isQuote = false, onNewBill = { }) }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/bill-form.png")
    }
}
