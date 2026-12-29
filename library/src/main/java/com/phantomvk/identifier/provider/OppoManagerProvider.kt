package com.phantomvk.identifier.provider

import android.app.OplusNotificationManager
import android.os.Binder
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig

internal class OppoManagerProvider(config: ProviderConfig) : OppoBaseProvider(config) {

  override fun run() {
    val o = OplusNotificationManager()
    val p = config.context.packageName
    val u = Binder.getCallingUid()

    if (config.isVerifyLimitAdTracking) {
      if (!o.checkGetStdid(p, u, OAID)) {
        getConsumer().onError(LIMIT_AD_TRACKING_IS_ENABLED)
        return
      }
    }

    try {
      when (val r = checkId(o.getStdid(p, u, OAID))) {
        is Failed -> getConsumer().onError(r.msg, r.throwable)
        is Success -> {
          val aaid = optionalId(config.idConfig.isAaidEnabled) { checkId(o.getStdid(p, u, AAID)) }
          val vaid = optionalId(config.idConfig.isVaidEnabled) { checkId(o.getStdid(p, u, VAID)) }
          getConsumer().onSuccess(IdentifierResult(r.id, aaid, vaid))
        }
      }
    } catch (t: Throwable) {
      getConsumer().onError(EXCEPTION_THROWN, t)
    }
  }
}
