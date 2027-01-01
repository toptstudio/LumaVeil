package com.luma.veil.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val profileRule = BaselineProfileRule()

    @Test
    fun startupAndHexEditing() = profileRule.collect(
        packageName = "com.luma.veil",
        includeInStartupProfile = true
    ) {
        pressHome()
        startActivityAndWait()

        val colorField = device.findObject(By.res("com.luma.veil:id/hex_input"))
        colorField.click()
        colorField.setText("FF8800")
        device.pressBack()
        pressHome()
    }
}
