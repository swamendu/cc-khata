package com.swamendu.cckhata

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsEnabled
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The floor can only send a quote that is complete enough for the counter to bill.
 */
@RunWith(RobolectricTestRunner::class)
class FloorScreenTest {

    @get:Rule val compose = createComposeRule()

    @Test fun sendIsClosedOnAnEmptyForm() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithTag("floorSend").assertIsNotEnabled()
    }

    @Test fun aQuoteWithoutAPriceCannotBeSent() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithTag("floorBuyer").performTextInput("Ramesh")
        compose.onNodeWithTag("floorModel").performTextInput("Galaxy")
        compose.onNodeWithTag("floorSend").assertIsNotEnabled()
    }

    @Test fun aCompleteQuoteCanBeSent() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithTag("floorBuyer").performTextInput("Ramesh")
        compose.onNodeWithTag("floorModel").performTextInput("Galaxy")
        compose.onNodeWithTag("floorPrice").performTextInput("18000")
        compose.onNodeWithTag("floorSend").assertIsEnabled()
    }
}
