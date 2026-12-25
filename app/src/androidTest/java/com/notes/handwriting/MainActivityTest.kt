package com.notes.handwriting

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun toolbarIsPinnedOnLaunchAndPinToggleCollapsesAndExpands() {
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()

        // Unpin toolbar -> collapses to expandable arrow
        composeRule.onNodeWithTag("tool_pin").performClick()
        composeRule.onNodeWithTag("toolbar_expand_arrow").assertIsDisplayed()

        // Tap expand arrow -> reveals toolbar temporarily
        composeRule.onNodeWithTag("toolbar_expand_arrow").performClick()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()

        // Re-pin toolbar
        composeRule.onNodeWithTag("tool_pin").performClick()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()
    }

    @Test
    fun eraseAllShowsConfirmationDialog() {
        composeRule.onNodeWithTag("tool_erase_all").performClick()
        composeRule.onNodeWithText("Clear notebook?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
    }
}
