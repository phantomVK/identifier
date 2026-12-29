package com.phantomvk.identifier.provider

import android.content.ComponentName
import android.content.ContentProviderClient
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig

internal abstract class AbstractProvider(protected val config: ProviderConfig) {

  abstract fun run()

  protected open fun getInterfaceName(): String = ""

  protected open fun call(binder: IBinder): BinderResult = Failed(NOT_SUPPORTED)

  private lateinit var consumer: Consumer

  // This method must be public.
  fun setConsumer(callback: Consumer) {
    consumer = callback
  }

  protected fun getConsumer(): Consumer {
    return consumer
  }

  protected fun isPackageInfoExisted(packageName: String): Boolean {
    return try { config.context.packageManager.getPackageInfo(packageName, 0) != null } catch (_: Throwable) { false }
  }

  protected fun isContentProviderExisted(packageName: String): Boolean {
    return try { config.context.packageManager.resolveContentProvider(packageName, 0) != null } catch (_: Throwable) { false }
  }

  protected fun readBoolean(
    remote: IBinder,
    code: Int,
    defValue: Boolean,
    arg: Int? = null
  ): Boolean {
    var data: Parcel? = null
    var reply: Parcel? = null

    try {
      data = Parcel.obtain()
      reply = Parcel.obtain()

      data.writeInterfaceToken(getInterfaceName())
      arg?.let { data.writeInt(it) }
      remote.transact(code, data, reply, 0)
      reply.readException()
      return 0 != reply.readInt()
    } catch (_: Throwable) {
      return defValue
    } finally {
      reply?.recycle()
      data?.recycle()
    }
  }

  protected fun queryId(
    binder: IBinder,
    oaidCode: Int,
    vaidCode: Int,
    aaidCode: Int
  ): BinderResult {
    return when (val o = getId(binder, oaidCode)) {
      is Failed -> o
      is Success -> {
        val vaid = if (config.idConfig.isVaidEnabled) getId(binder, vaidCode).id else null
        val aaid = if (config.idConfig.isAaidEnabled) getId(binder, aaidCode).id else null
        Success(o.id, vaid, aaid)
      }
    }
  }

  protected inline fun optionalId(enabled: Boolean, query: () -> BinderResult): String? {
    if (!enabled) {
      return null
    }

    return try {
      query().id
    } catch (_: Throwable) {
      null
    }
  }

  protected fun getId(remote: IBinder, code: Int): BinderResult {
    var data: Parcel? = null
    var reply: Parcel? = null

    try {
      data = Parcel.obtain()
      reply = Parcel.obtain()

      data.writeInterfaceToken(getInterfaceName())
      data.writeString(config.context.packageName)
      remote.transact(code, data, reply, 0)
      reply.readException()
      return checkId(reply.readString())
    } catch (t: Throwable) {
      return Failed(EXCEPTION_THROWN, t)
    } finally {
      reply?.recycle()
      data?.recycle()
    }
  }

  protected fun checkId(id: String?, callback: Consumer? = null): BinderResult {
    val result = when {
      id.isNullOrBlank() -> Failed(ID_IS_NULL_OR_BLANK)
      id.any { it != '0' && it != '-' && !it.isWhitespace() } -> Success(id, null, null)
      else -> Failed(ID_IS_INVALID)
    }

    if (callback != null) {
      when (result) {
        is Failed -> callback.onError(result.msg)
        is Success -> callback.onSuccess(IdentifierResult(result.id))
      }
    }

    return result
  }

  protected fun releaseContentProviderClient(client: ContentProviderClient) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      client.close()
    } else {
      @Suppress("DEPRECATION")
      client.release()
    }
  }

  protected fun unbindServiceQuietly(conn: ServiceConnection) {
    try {
      config.context.unbindService(conn)
    } catch (_: Throwable) {
      // Caused by: java.lang.IllegalArgumentException: Service not registered
    }
  }

  protected fun completeServiceQuery(
    conn: ServiceConnection,
    result: BinderResult
  ) {
    if (!config.removeServiceConn(conn)) {
      return
    }

    unbindServiceQuietly(conn)

    if (config.isDisposed.get()) {
      return
    }

    when (result) {
      is Success -> getConsumer().onSuccess(IdentifierResult(result.id, result.aaid, result.vaid))
      is Failed -> getConsumer().onError(result.msg, result.throwable)
    }
  }

  protected fun bindService(intent: Intent, callback: ConnectionCallback? = null) {
    val conn = object : ServiceConnection {
      override fun onServiceConnected(name: ComponentName, service: IBinder) {
        config.executor.execute {
          if (!config.isServiceConnActive(this)) {
            return@execute
          }

          val result = try {
            if (callback != null) {
              callback.invoke(service, this)
              return@execute
            }

            call(service)
          } catch (t: Throwable) {
            Failed(EXCEPTION_THROWN, t)
          }
          completeServiceQuery(this, result)
        }
      }

      override fun onServiceDisconnected(name: ComponentName) {
        completeServiceQuery(this, Failed("Service is disconnected."))
      }

      override fun onBindingDied(name: ComponentName) {
        completeServiceQuery(this, Failed("Service is on binding died."))
      }

      override fun onNullBinding(name: ComponentName) {
        completeServiceQuery(this, Failed("Service is on null binding."))
      }
    }

    if (!config.addServiceConn(conn)) {
      return
    }

    val bound = try {
      config.context.bindService(intent, conn, Context.BIND_AUTO_CREATE)
    } catch (t: Throwable) {
      completeServiceQuery(conn, Failed("Bind service error.", t))
      return
    }

    if (!bound) {
      completeServiceQuery(conn, Failed("Bind service return false."))
      return
    }

    config.markServiceBound(conn)

    if (config.isDisposed.get() && config.removeServiceConn(conn)) {
      unbindServiceQuietly(conn)
    }
  }

  protected interface ConnectionCallback {
    fun invoke(service: IBinder, conn: ServiceConnection)
  }

  protected sealed interface BinderResult { val id: String? }
  class Success(override val id: String, val vaid: String?, val aaid: String?) : BinderResult
  class Failed(val msg: String, val throwable: Throwable? = null, override val id: String? = null) : BinderResult
}

//    public static final String BLANK_ID_FORMAT = "00000000-0000-0000-0000-000000000000";
//    public static final String BLANK_ID_FORMAT_VIVO = "0000000000000000000000000000000000000000000000000000000000000000";
//    public static final String BLANK_ID_FORMAT_MEIZU = "00000000000000000000000000000000";
internal const val AIDL_INTERFACE_IS_NULL: String = "Aidl interface is null."
internal const val CONTENT_PROVIDER_CLIENT_IS_NULL: String = "ContentProvider client is null."
internal const val COUNTDOWN_LATCH_TIMEOUT: String = "CountDownLatch timeout."
internal const val BUNDLE_IS_NULL: String = "Bundle is null."
internal const val EXCEPTION_THROWN: String = "Exception thrown when querying id."
internal const val FAILED_TO_MOVE_CURSOR: String = "Failed to move cursor."
internal const val ID_INFO_IS_NULL: String = "Advertising identifier info is null."
internal const val ID_IS_NULL_OR_BLANK: String = "ID is null or blank."
internal const val ID_IS_INVALID: String = "ID is invalid."
internal const val LIMIT_AD_TRACKING_IS_ENABLED: String = "Limit ad tracking is enabled."
internal const val NO_AVAILABLE_COLUMN_INDEX: String = "No available column index."
internal const val NO_IMPLEMENTATION_FOUND: String = "No implementation found."
internal const val QUERY_CURSOR_IS_NULL: String = "Query cursor is null."
internal const val SIGNATURE_IS_NULL: String = "Signature is null."
internal const val SIGNATURE_HASH_IS_NULL: String = "Signature hash is null."
internal const val PRIVACY_IS_NOT_ACCEPTED: String = "Privacy is not accepted."
internal const val NOT_SUPPORTED = "Not supported."
