package com.timbre.dsp.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.timbre.dsp.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      MainScreen()
    }
  }

  @Test
  fun mainScreen_rendersDashboard() {
    composeTestRule.onNodeWithText("Equalizer").assertExists()
    composeTestRule.onNodeWithText("Effects").assertExists()
    composeTestRule.onNodeWithText("Sessions").assertExists()
    composeTestRule.onNodeWithText("Settings").assertExists()
    composeTestRule.onNodeWithText("Acoustic Response Curve").assertExists()
  }
}
