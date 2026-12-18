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
 * A phone that is not linked says so, rather than showing an empty list as if the shop had sold
 * nothing.
 */
@RunWith(RobolectricTestRunner::class)
class ViewerScreenTest {

    @get:Rule val compose = createComposeRule()

    @Test fun theViewerOffersNoWayToChangeAnything() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        compose.setContent { ViewerScreen() }
        compose.onNodeWithText("Viewing only - this phone cannot change anything").assertExists()
        compose.onNodeWithText("This phone is not linked to the shop PC.").assertExists()
    }
}
