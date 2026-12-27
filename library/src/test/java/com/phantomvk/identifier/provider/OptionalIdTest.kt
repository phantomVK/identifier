package com.phantomvk.identifier.provider

import android.app.Application
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.model.IdConfig
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class OptionalIdTest {
  private val config = ProviderConfig(Application()).apply {
    idConfig = IdConfig(isAaidEnabled = true, isVaidEnabled = true)
  }

  @Test
  fun deniedAaidKeepsOaidAndStillQueriesVaid() {
    assertEquals(IdentifierResult("xiaomi-oaid", vaid = "xiaomi-vaid"), query(XiaomiProvider(config)))
  }

  @Test
  fun missingVaidMethodKeepsOaidAndAaid() {
    assertEquals(IdentifierResult("oppo-oaid", aaid = "oppo-aaid"), query(OppoIdProvider(config)))
  }

  @Test
  fun disabledOptionalIdsStayNull() {
    config.idConfig = IdConfig()
    assertEquals(IdentifierResult("xiaomi-oaid"), query(XiaomiProvider(config)))
    assertEquals(IdentifierResult("oppo-oaid"), query(OppoIdProvider(config)))
  }

  private fun query(provider: AbstractProvider): IdentifierResult {
    val results = mutableListOf<IdentifierResult>()
    provider.setConsumer(object : Consumer {
      override fun onSuccess(result: IdentifierResult) {
        results.add(result)
      }

      override fun onError(msg: String, throwable: Throwable?) {
        throw AssertionError(msg, throwable)
      }
    })
    provider.run()
    return results.single()
  }
}
