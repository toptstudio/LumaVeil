package com.luma.veil.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val profileRule = BaselineProfileRule()

    @Test
    fun startupHexEditingAndFilterService() = profileRule.collect(
        packageName = "com.luma.veil",
        includeInStartupProfile = true
    ) {
        device.executeShellCommand(
            "appops set com.luma.veil SYSTEM_ALERT_WINDOW allow"
        )
        device.executeShellCommand(
            "pm grant com.luma.veil android.permission.POST_NOTIFICATIONS"
        )

        pressHome()
        startActivityAndWait()

        val colorField = device.findObject(By.res("com.luma.veil:id/hex_input"))
        colorField.click()
        colorField.setText("FF8800")
        device.pressBack()

        val action = device.findObject(By.res("com.luma.veil:id/filter_action_button"))
        action.click()
        device.wait(Until.hasObject(By.text("Turn off filter")), 5000)
        device.findObject(By.res("com.luma.veil:id/filter_action_button")).click()
        device.wait(Until.hasObject(By.text("Turn on filter")), 5000)
        pressHome()
    }
}
