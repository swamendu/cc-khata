package com.swamendu.cckhata

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The owner is asked about a price only after there is a quote to ask about - a price with no
 * handset against it is a conversation, not a request.
 */
@RunWith(RobolectricTestRunner::class)
class FloorAskTest {

    @get:Rule val compose = createComposeRule()

    @Test fun thereIsNothingToAskAboutBeforeAQuoteIsSent() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithText("Ask the owner for a lower price").assertDoesNotExist()
    }

    @Test fun theFloorIsToldTheOwnerDecides() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithText("Send a quote to the counter").assertExists()
    }
}
