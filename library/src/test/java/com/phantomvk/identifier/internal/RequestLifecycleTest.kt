package com.phantomvk.identifier.internal

import android.app.Application
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.ProviderConfig
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executor

class RequestLifecycleTest {
  private val tasks = ArrayList<Runnable>()
  private val events = ArrayList<String>()

  private fun start(name: String): SerialRunnable {
    val config = ProviderConfig(Application()).apply {
      isAsyncCallback = true
      executor = Executor { tasks.add(it) }
      consumer = object : Consumer {
        override fun onSuccess(result: IdentifierResult) {
          events.add("$name: ${result.oaid}")
        }

        override fun onError(msg: String, throwable: Throwable?) {
          events.add("$name: $msg")
        }
      }
    }
    return SerialRunnable(config).also { it.run() }
  }

  @Test
  fun sameKeyRequestsCompleteIndependentlyAndOnlyOnce() {
    val first = start("first")
    val second = start("second")
    // Leave provider lookups queued and simulate their results directly.
    assertEquals(2, tasks.size)
    tasks.clear()

    second.onError("failed", null)
    second.onSuccess(IdentifierResult("late"))
    assertTrue(second.isDisposed())
    assertFalse(first.isDisposed())
    first.onSuccess(IdentifierResult("ok"))
    first.onError("late", null)
    assertTrue(first.isDisposed())

    tasks.forEach { it.run() }
    assertEquals(listOf("second: failed", "first: ok"), events)
  }

  @Test
  fun cancellationIgnoresLateResultsAndLeavesOtherRequestActive() {
    val first = start("first")
    val second = start("second")
    tasks.clear()

    first.dispose()
    first.dispose()
    first.onSuccess(IdentifierResult("late"))
    first.onError("late", null)
    assertTrue(first.isDisposed())
    assertFalse(second.isDisposed())
    assertTrue(tasks.isEmpty())

    second.onSuccess(IdentifierResult("ok"))
    tasks.forEach { it.run() }
    assertEquals(listOf("second: ok"), events)
  }
}
