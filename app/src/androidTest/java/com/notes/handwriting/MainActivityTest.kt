package com.notes.handwriting

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForNotebookToOpen() {
        composeRule.waitUntil(5000L) {
            listOf("compact_top_toolbar", "toolbar_expand_arrow").any {
                composeRule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun toolbarIsPinnedOnLaunchAndPinToggleCollapsesAndExpands() {
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()

        // Unpin toolbar -> collapses to expandable arrow
        composeRule.onNodeWithTag("tool_pin").performScrollTo().performClick()
        composeRule.onNodeWithTag("toolbar_expand_arrow").assertIsDisplayed()

        // Tap expand arrow -> reveals toolbar temporarily
        composeRule.onNodeWithTag("toolbar_expand_arrow").performClick()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()

        // Re-pin toolbar
        composeRule.onNodeWithTag("tool_pin").performScrollTo().performClick()
        composeRule.onNodeWithTag("compact_top_toolbar").assertIsDisplayed()
    }

    @Test
    fun eraseAllShowsConfirmationDialog() {
        composeRule.onNodeWithTag("tool_eraser").performScrollTo().performClick()
        composeRule.onNodeWithTag("tool_erase_all").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Clear", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
    }
}
