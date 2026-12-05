package com.parzij.recurra.testing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

internal fun captureDeviceScreenshot(): Bitmap {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    return automation.takeScreenshot() ?: ParcelFileDescriptor.AutoCloseInputStream(
        automation.executeShellCommand("screencap -p")
    ).use { input ->
        checkNotNull(BitmapFactory.decodeStream(input)) { "Android did not return a screenshot" }
    }
}
