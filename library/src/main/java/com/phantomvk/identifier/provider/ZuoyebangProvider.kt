package com.phantomvk.identifier.provider

import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import com.zuoyebang.iot.oaid.OaidApi

internal class ZuoyebangProvider(config: ProviderConfig) : AbstractProvider(config) {

  override fun run() {
    if (config.isVerifyLimitAdTracking) {
      try {
        if (!OaidApi.isSupported()) {
          getConsumer().onError(LIMIT_AD_TRACKING_IS_ENABLED)
          return
        }
      } catch (_: Throwable) {
      }
    }

    val oaid = OaidApi.getOaid(config.context)
    getConsumer().onSuccess(IdentifierResult(oaid))
  }
}
