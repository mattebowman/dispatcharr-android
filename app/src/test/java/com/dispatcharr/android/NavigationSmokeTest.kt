package com.dispatcharr.android

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * JVM smoke test: launches the real app UI and clicks through every bottom
 * navigation tab. Catches on-device composition crashes (e.g. the Settings
 * tab crash from nested vertical scroll) without needing an emulator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = DispatcharrApp::class)
class NavigationSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun clickingEveryTabDoesNotCrash() {
        for (tab in listOf("Channels", "Guide", "Search", "Favorites", "Settings")) {
            rule.onNodeWithText(tab, substring = false).performClick()
            rule.waitForIdle()
        }
    }
}
