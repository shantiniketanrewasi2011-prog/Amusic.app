package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name and developer strings match Amusic branding`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Amusic", context.getString(R.string.app_name))
    assertEquals("Ayush Raj", context.getString(R.string.developer_name))
  }
}
