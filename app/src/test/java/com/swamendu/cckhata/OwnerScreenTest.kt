package com.swamendu.cckhata

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * An unlinked owner's phone says so, rather than showing an empty dashboard as if the shop had
 * taken nothing.
 */
@RunWith(RobolectricTestRunner::class)
class OwnerScreenTest {

    @get:Rule val compose = createComposeRule()

    @Test fun anUnlinkedPhoneSaysItIsNotLinked() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        compose.setContent { OwnerScreen() }
        // it must not look like a shop that has taken nothing - it is a phone that is not connected
        compose.onNodeWithText("This phone is not linked to the shop PC.").assertExists()
    }
}
