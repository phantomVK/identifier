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

  private class Callback(private val onCall: () -> Unit = {}) : Consumer {
    var result: IdentifierResult? = null
    var error: String? = null
    var calls = 0

    override fun onSuccess(result: IdentifierResult) {
      this.result = result
      calls++
      onCall()
    }

    override fun onError(msg: String, throwable: Throwable?) {
      error = msg
      calls++
      onCall()
    }
  }

  private fun config(callback: Callback): ProviderConfig {
    return ProviderConfig(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      isMergeRequests = true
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

  private fun finishAndRunCallbacks(finish: () -> Unit) {
    val queuedCount = tasks.size
    finish()
    tasks.drop(queuedCount).forEach { it.run() }
  }

  @After
  fun cleanUp() {
    requests.forEach { it.dispose() }
  }

  @Test
  fun cancelOwnerKeepsQueryForOtherSubscribers() {
    val ownerCallback = Callback()
    val ownerConfig = config(ownerCallback)
    val owner = start(ownerConfig)
    val followerCallback = Callback()
    val follower = start(config(followerCallback))

    owner.dispose()

    assertTrue(owner.isDisposed())
    assertFalse(ownerConfig.isDisposed.get())
    assertEquals(1, tasks.size)
    finishAndRunCallbacks { owner.onSuccess(result) }
    assertEquals(0, ownerCallback.calls)
    assertEquals(result, followerCallback.result)
    assertEquals(1, followerCallback.calls)
    assertTrue(follower.isDisposed())
    assertTrue(ownerConfig.isDisposed.get())
  }

  @Test
  fun cancelFollowerKeepsOwnerQuery() {
    val ownerCallback = Callback()
    val ownerConfig = config(ownerCallback)
    val owner = start(ownerConfig)
    val followerCallback = Callback()
    val follower = start(config(followerCallback))

    follower.dispose()
    assertFalse(ownerConfig.isDisposed.get())
    finishAndRunCallbacks { owner.onError("query failed", null) }

    assertEquals("query failed", ownerCallback.error)
    assertEquals(1, ownerCallback.calls)
    assertEquals(0, followerCallback.calls)
    assertTrue(ownerConfig.isDisposed.get())
  }

  @Test
  fun cancelLastSubscriberAllowsNewQuery() {
    val ownerConfig = config(Callback())
    val owner = start(ownerConfig)
    val follower = start(config(Callback()))

    owner.dispose()
    follower.dispose()
    assertTrue(ownerConfig.isDisposed.get())

    val nextCallback = Callback()
    val next = start(config(nextCallback))
    assertEquals(2, tasks.size)
    finishAndRunCallbacks { next.onSuccess(result) }
    assertEquals(result, nextCallback.result)
  }

  @Test
  fun cancelOnlySubscriberAllowsNewQuery() {
    val ownerConfig = config(Callback())
    start(ownerConfig).dispose()
    assertTrue(ownerConfig.isDisposed.get())

    val next = start(config(Callback()))
    assertEquals(2, tasks.size)
    finishAndRunCallbacks { next.onSuccess(result) }
  }

  @Test
  fun mergedSuccessContinuesAfterSubscriberThrows() {
    assertMergedCallbacksContinue { owner, callback ->
      finishAndRunCallbacks { owner.onSuccess(result) }
      assertEquals(result, callback.result)
      assertNull(callback.error)
    }
  }

  @Test
  fun mergedErrorContinuesAfterSubscriberThrows() {
    val error = "query failed"
    assertMergedCallbacksContinue { owner, callback ->
      finishAndRunCallbacks { owner.onError(error, null) }
      assertEquals(error, callback.error)
      assertNull(callback.result)
    }
  }

  private fun assertMergedCallbacksContinue(complete: (SerialRunnable, Callback) -> Unit) {
    var calls = 0
    val onCall: () -> Unit = {
      calls++
      if (calls == 1) {
        throw IllegalStateException("subscriber failed")
      }
    }

    val ownerCallback = Callback(onCall)
    val owner = start(config(ownerCallback))
    val followerCallback = Callback(onCall)
    val follower = start(config(followerCallback))

    assertEquals(1, tasks.size)
    complete(owner, followerCallback)

    assertEquals(1, ownerCallback.calls)
    assertEquals(1, followerCallback.calls)
    assertTrue(owner.isDisposed())
    assertTrue(follower.isDisposed())
  }

  @Test
  fun asyncSuccessFromBackgroundUsesConfiguredExecutor() {
    assertNotSame(Looper.getMainLooper(), Looper.myLooper())
    val callback = Callback()
    val request = start(config(callback).apply { isMergeRequests = false })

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
    val request = start(config(callback).apply { isMergeRequests = false })
    val error = "query failed"

    request.onError(error, null)

    assertEquals(0, callback.calls)
    assertEquals(2, tasks.size)
    tasks.last().run()
    assertEquals(1, callback.calls)
    assertEquals(error, callback.error)
  }

  @Test
  fun lateResultsCannotCompleteReplacementQuery() {
    val oldOwner = start(config(Callback()))
    oldOwner.dispose()
    val nextCallback = Callback()
    val nextConfig = config(nextCallback)
    val next = start(nextConfig)

    finishAndRunCallbacks {
      oldOwner.onSuccess(result)
      oldOwner.onError("late failure", null)
    }
    assertEquals(0, nextCallback.calls)
    assertFalse(nextConfig.isDisposed.get())

    finishAndRunCallbacks { next.onSuccess(result) }
    assertEquals(result, nextCallback.result)
    assertEquals(1, nextCallback.calls)
  }
}
