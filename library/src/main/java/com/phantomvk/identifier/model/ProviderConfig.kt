package com.phantomvk.identifier.model

import android.content.Context
import android.content.ServiceConnection
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.functions.OnPrivacyAcceptedListener
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class ProviderConfig(val context: Context) {
  // Global configs.
  var executor: Executor = Executors.newCachedThreadPool()
  var isDebug = false
  var isMergeRequests = false
  var onPrivacyAcceptedListener: OnPrivacyAcceptedListener? = null

  // Local configs.
  var isAsyncCallback = false
  var isExperimental = false
  var isExternalSdkQuerying = false
  var isVerifyLimitAdTracking = false
  var idConfig = IdConfig()
  var memoryConfig = MemoryConfig(false)
  val countDownLatchAwaitMilliSec = 3000L

  // Runtime configs.
  val isDisposed = AtomicBoolean()
  var consumer: Consumer? = null
  private val connections = HashMap<ServiceConnection, BindingState>()

  private enum class BindingState { BINDING, BOUND }

  fun clone(): ProviderConfig {
    val config = ProviderConfig(context)

    // Global configs.
    config.executor = executor
    config.isDebug = isDebug
    config.isMergeRequests = isMergeRequests
    config.onPrivacyAcceptedListener = onPrivacyAcceptedListener

    // Local configs.
    config.isAsyncCallback = isAsyncCallback
    config.isExperimental = isExperimental
    config.isExternalSdkQuerying = isExternalSdkQuerying
    config.isVerifyLimitAdTracking = isVerifyLimitAdTracking
    config.idConfig = idConfig.clone()
    config.memoryConfig = memoryConfig.clone()
    return config
  }

  fun getCacheKey(): String {
    var flag = if (idConfig.isAaidEnabled) 1 else 0
    if (idConfig.isVaidEnabled) flag += 2
    if (idConfig.isGoogleAdsIdEnabled) flag += 4
    if (isVerifyLimitAdTracking) flag += 8
    return flag.toString()
  }

  internal fun addServiceConn(conn: ServiceConnection): Boolean = synchronized(connections) {
    if (isDisposed.get()) {
      return false
    }

    connections[conn] = BindingState.BINDING
    return true
  }

  internal fun markServiceBound(conn: ServiceConnection) = synchronized(connections) {
    if (connections.containsKey(conn)) {
      connections[conn] = BindingState.BOUND
    }
  }

  internal fun isServiceConnActive(conn: ServiceConnection): Boolean = synchronized(connections) {
    !isDisposed.get() && connections.containsKey(conn)
  }

  internal fun removeServiceConn(conn: ServiceConnection): Boolean = synchronized(connections) {
    connections.remove(conn) != null
  }

  // A pending bind must be released by the binding thread after bindService returns.
  internal fun clearServiceConn(): List<ServiceConnection> = synchronized(connections) {
    if (connections.isEmpty()) {
      return emptyList()
    }

    val bound = ArrayList<ServiceConnection>(connections.size)
    val entries = connections.entries.iterator()
    while (entries.hasNext()) {
      val entry = entries.next()
      if (entry.value == BindingState.BOUND) {
        bound.add(entry.key)
        entries.remove()
      }
    }

    return bound
  }
}
