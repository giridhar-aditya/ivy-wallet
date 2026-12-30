package com.ivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.ivy.base.legacy.Theme
import com.ivy.legacy.IvyWalletPreview
import com.ivy.legacy.data.model.TimePeriod
import com.ivy.ui.testing.PaparazziScreenshotTest
import com.ivy.ui.testing.PaparazziTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class HomePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Home Screen`() {
        snapshot(theme) {
            HomeUiTest(theme == PaparazziTheme.Dark)
        }
    }

    @OptIn(ExperimentalAnimationApi::class)
    @Test
    fun `snapshot header with a long name`() {
        snapshot(theme) {
            IvyWalletPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                HomeHeader(
                    percentExpanded = 1f,
                    name = "Alexandria Catherine Montgomery Wellington",
                    period = TimePeriod(),
                    currency = "INR",
                    balance = 1000.0,
                    hideBalance = false,
                    onShowMonthModal = {},
                    onSettingsClick = {},
                    onBalanceClick = {},
                    onHiddenBalanceClick = {},
                    onSelectNextMonth = {},
                    onSelectPreviousMonth = {},
                )
            }
        }
    }
}