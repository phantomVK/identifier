package com.phantomvk.identifier.internal

import android.os.Handler
import android.os.Looper
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import java.util.concurrent.ConcurrentHashMap

internal object CacheCenter {

  val mainHandler by lazy { Handler(Looper.getMainLooper()) }

  private val map = ConcurrentHashMap<String, IdentifierResult>()

  internal fun get(config: ProviderConfig): IdentifierResult? {
    return if (config.memoryConfig.isEnabled) {
      map[config.getCacheKey()]
    } else {
      null
    }
  }

  internal fun put(config: ProviderConfig, result: IdentifierResult) {
    if (config.memoryConfig.isEnabled) {
      val cacheKey = config.getCacheKey()
      map.put(cacheKey, result)
    }
  }

  fun clear() {
    map.clear()
  }
}
