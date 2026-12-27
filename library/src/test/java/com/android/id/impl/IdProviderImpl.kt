package com.android.id.impl

import android.content.Context

// Test stand-in for the compile-only Xiaomi and OPPO framework class.
@Suppress("UNUSED_PARAMETER")
class IdProviderImpl {
  fun getOAID(context: Context) = "xiaomi-oaid"
  fun getAAID(context: Context): String = throw SecurityException("AAID unavailable")
  fun getVAID(context: Context) = "xiaomi-vaid"

  fun getOUID(context: Context) = "oppo-oaid"
  fun getAUID(context: Context) = "oppo-aaid"
  // Some ROMs do not implement getDUID.
}
