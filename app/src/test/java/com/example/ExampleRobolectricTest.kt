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
  fun `app name and developer strings match Arythm branding`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Arythm", context.getString(R.string.app_name))
    assertEquals("Ayush Raj", context.getString(R.string.developer_name))
    assertEquals("https://arythm-ar.vercel.app", context.getString(R.string.official_website_url))
  }
}
