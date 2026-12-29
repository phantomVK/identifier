package com.phantomvk.identifier.internal

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executor

@RunWith(AndroidJUnit4::class)
class SerialRunnableTest {
  private val requests = ArrayList<SerialRunnable>()
  private val tasks = ArrayList<Runnable>()
  private val result = IdentifierResult("test-oaid")

  private class Callback : Consumer {
    var result: IdentifierResult? = null
    var error: String? = null
    var calls = 0

    override fun onSuccess(result: IdentifierResult) {
      this.result = result
      calls++
    }

    override fun onError(msg: String, throwable: Throwable?) {
      error = msg
      calls++
    }
  }

  private fun config(callback: Callback): ProviderConfig {
    return ProviderConfig(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      isAsyncCallback = true
      executor = Executor { tasks.add(it) }
      consumer = callback
    }
  }

  private fun start(config: ProviderConfig): SerialRunnable {
    return SerialRunnable(config).also {
      requests.add(it)
      it.run()
    }
  }

  @After
  fun cleanUp() {
    requests.forEach { it.dispose() }
  }

  @Test
  fun asyncSuccessFromBackgroundUsesConfiguredExecutor() {
    assertNotSame(Looper.getMainLooper(), Looper.myLooper())
    val callback = Callback()
    val request = start(config(callback))

    request.onSuccess(result)

    assertEquals(0, callback.calls)
    assertEquals(2, tasks.size)
    tasks.last().run()
    assertEquals(1, callback.calls)
    assertEquals(result, callback.result)
  }

  @Test
  fun asyncErrorFromBackgroundUsesConfiguredExecutor() {
    assertNotSame(Looper.getMainLooper(), Looper.myLooper())
    val callback = Callback()
    val request = start(config(callback))
    val error = "query failed"

    request.onError(error, null)

    assertEquals(0, callback.calls)
    assertEquals(2, tasks.size)
    tasks.last().run()
    assertEquals(1, callback.calls)
    assertEquals(error, callback.error)
  }
}
