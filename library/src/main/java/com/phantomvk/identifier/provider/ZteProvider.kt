package com.phantomvk.identifier.provider

import android.app.ZteDeviceIdentifyManager
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig

internal class ZteProvider(config: ProviderConfig) : AbstractProvider(config) {

  override fun run() {
    val manager = ZteDeviceIdentifyManager(config.context)

    if (config.isVerifyLimitAdTracking) {
      try {
        val isSupported = manager.isSupported(config.context)
        if (!isSupported) {
          getConsumer().onError(LIMIT_AD_TRACKING_IS_ENABLED)
          return
        }
      } catch (_: Throwable) {
      }
    }

    when (val r = checkId(manager.getOAID(config.context))) {
      is Failed -> getConsumer().onError(r.msg, r.throwable)
      is Success -> {
        val aaid = optionalId(config.idConfig.isAaidEnabled) { checkId(manager.getAAID(config.context)) }
        val vaid = optionalId(config.idConfig.isVaidEnabled) { checkId(manager.getVAID(config.context)) }
        getConsumer().onSuccess(IdentifierResult(r.id, aaid, vaid))
      }
    }
  }
}