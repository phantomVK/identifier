package com.phantomvk.identifier.provider

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.internal.SerialRunnable
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executor

@RunWith(AndroidJUnit4::class)
class AbstractProviderTest {
  private val provider = TestProvider(ProviderConfig(InstrumentationRegistry.getInstrumentation().targetContext))

  private class TestProvider(
    config: ProviderConfig,
    private val beforeResult: () -> Unit = {}
  ) : AbstractProvider(config) {
    override fun run() = bindService(Intent("test.bind"))

    override fun call(binder: IBinder): BinderResult {
      beforeResult()
      return Success("test-oaid", null, null)
    }

    fun validatedId(id: String?): String? = checkId(id).id

    fun errorMessage(id: String?): String? = (checkId(id) as? Failed)?.msg
  }

  private class BindingContext(base: Context) : ContextWrapper(base) {
    lateinit var connection: ServiceConnection
    var onBind: () -> Unit = {}
    val name = ComponentName(base.packageName, "TestService")
    val events = mutableListOf<String>()

    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
      connection = conn
      onBind()
      return true
    }

    override fun unbindService(conn: ServiceConnection) {
      assertEquals(connection, conn)
      events.add("unbind")
    }
  }

  @Test
  fun rejectsZeroPlaceholdersWithWhitespace() {
    assertEquals(ID_IS_INVALID, provider.errorMessage(" 0000 "))
    assertEquals(ID_IS_INVALID, provider.errorMessage("\t00000000-0000-0000-0000-000000000000\n"))
    assertEquals(ID_IS_INVALID, provider.errorMessage("0000 \t- 0000"))
  }

  @Test
  fun keepsBlankInputError() {
    assertEquals(ID_IS_NULL_OR_BLANK, provider.errorMessage(" \t\n"))
  }

  @Test
  fun keepsValidIdUnchanged() {
    val id = " 00000000-0000-0000-0000-000000000001 "
    assertEquals(id, provider.validatedId(id))
  }

  @Test
  fun unbindsBeforeNotifyingSuccess() {
    val context = bindTestProvider()
    context.connection.onServiceConnected(context.name, Binder())

    assertEquals(listOf("unbind", "success:test-oaid"), context.events)
  }

  @Test
  fun unbindsBeforeNotifyingDisconnect() {
    val context = bindTestProvider()
    context.connection.onServiceDisconnected(context.name)

    assertEquals(listOf("unbind", "error:Service is disconnected."), context.events)
  }

  @Test
  fun disconnectDuringCallIgnoresLateSuccess() {
    val context = bindTestProvider { it.connection.onServiceDisconnected(it.name) }
    context.connection.onServiceConnected(context.name, Binder())

    assertEquals(listOf("unbind", "error:Service is disconnected."), context.events)
  }

  @Test
  fun disconnectDuringCallIgnoresLateFailure() {
    val context = bindTestProvider {
      it.connection.onServiceDisconnected(it.name)
      throw IllegalStateException("IPC failed")
    }
    context.connection.onServiceConnected(context.name, Binder())

    assertEquals(listOf("unbind", "error:Service is disconnected."), context.events)
  }

  @Test
  fun successIgnoresLateDisconnect() {
    val context = bindTestProvider()
    context.connection.onServiceConnected(context.name, Binder())
    context.connection.onServiceDisconnected(context.name)

    assertEquals(listOf("unbind", "success:test-oaid"), context.events)
  }

  @Test
  fun disconnectBeforeQueuedCallSkipsIpc() {
    val tasks = ArrayList<Runnable>()
    val context = bindTestProvider(Executor { tasks.add(it) }) { it.events.add("ipc") }
    context.connection.onServiceConnected(context.name, Binder())
    context.connection.onServiceDisconnected(context.name)
    tasks.single().run()

    assertEquals(listOf("unbind", "error:Service is disconnected."), context.events)
  }

  @Test
  fun disposeDuringBindUnbindsOnceAfterBindReturns() {
    val context = bindTestProvider(duringBind = { ctx, config ->
      SerialRunnable(config).dispose()
      ctx.events.add("bind returning")
    })
    context.connection.onServiceConnected(context.name, Binder())
    context.connection.onServiceDisconnected(context.name)

    assertEquals(listOf("bind returning", "unbind"), context.events)
  }

  @Test
  fun callbackBeforeBindReturnsDoesNotRegisterConnectionAgain() {
    val context = bindTestProvider(duringBind = { ctx, _ ->
      ctx.connection.onServiceConnected(ctx.name, Binder())
    })
    context.connection.onServiceDisconnected(context.name)

    assertEquals(listOf("unbind", "success:test-oaid"), context.events)
  }

  private fun bindTestProvider(
    dispatcher: Executor = Executor { it.run() },
    duringBind: (BindingContext, ProviderConfig) -> Unit = { _, _ -> },
    beforeResult: (BindingContext) -> Unit = {}
  ): BindingContext {
    val context = BindingContext(InstrumentationRegistry.getInstrumentation().targetContext)
    val config = ProviderConfig(context).apply { executor = dispatcher }
    context.onBind = { duringBind(context, config) }
    val provider = TestProvider(config) { beforeResult(context) }
    provider.setConsumer(object : Consumer {
      override fun onSuccess(result: IdentifierResult) {
        context.events.add("success:${result.oaid}")
      }

      override fun onError(msg: String, throwable: Throwable?) {
        context.events.add("error:$msg")
      }
    })
    provider.run()
    return context
  }
}
