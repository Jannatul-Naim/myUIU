package com.myuiu.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Launches the real app and drives the main screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeListsPortalsAndTools() {
        rule.onNodeWithText("myUIU").assertIsDisplayed()
        listOf("UCAM", "UCAM Cloud", "ELMS", "UIU Website").forEach {
            rule.onNodeWithText(it).assertExists()
        }
    }

    @Test
    fun cgpaCalculatorUpdatesResult() {
        rule.onNodeWithText("Tools").performClick()
        rule.onNodeWithText("CGPA Calculator").performClick()
        // Default: 3 courses x 3 credits with grade A, first trimester.
        rule.onNodeWithText("New CGPA").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("4.00").fetchSemanticsNodes().size >= 2)

        rule.onNodeWithText("Credits done").performTextInput("30")
        rule.onNodeWithText("Current CGPA").performTextInput("3")
        // (30*3 + 9*4) / 39 = 3.23
        rule.onNodeWithText("3.23").assertIsDisplayed()
        rule.onNodeWithText("39").assertIsDisplayed()
    }

    @Test
    fun targetCgpaShowsRequiredGpa() {
        rule.onNodeWithText("Tools").performClick()
        rule.onNodeWithText("Target CGPA").performClick()
        rule.onNodeWithText("Credits done").performTextInput("30")
        rule.onNodeWithText("Current CGPA").performTextInput("3.2")
        rule.onNodeWithText("Credits this trimester").performTextInput("12")
        rule.onAllNodesWithText("Target CGPA")[1].performTextInput("3.3")
        // (3.3*42 - 3.2*30) / 12 = 3.55
        rule.onNodeWithText("3.55").assertIsDisplayed()
    }

    @Test
    fun marksToGrade() {
        rule.onNodeWithText("Tools").performClick()
        rule.onNodeWithText("Marks to Grade").performClick()
        rule.onNodeWithText("Total marks out of 100").performTextInput("87")
        rule.onNodeWithText("Grade point 3.67").assertIsDisplayed()
    }

    @Test
    fun settingsShowsSavedLoginSection() {
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Offer to save passwords").assertIsDisplayed()
        rule.onNodeWithText("Saved logins").assertExists()
        rule.onAllNodesWithText("Not saved").fetchSemanticsNodes().let { assertTrue(it.size == 3) }
    }
}
