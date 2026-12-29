package com.phantomvk.identifier.internal

import android.app.Application
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.MemoryConfig
import com.phantomvk.identifier.model.ProviderConfig
import com.phantomvk.identifier.provider.AbstractProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS

class SerialRunnableCacheTest {
  private val worker = Executors.newSingleThreadExecutor()
  private val requests = mutableListOf<SerialRunnable>()
  private val config = ProviderConfig(Application()).apply { memoryConfig = MemoryConfig(true) }
  private val execute = SerialRunnable::class.java.getDeclaredMethod(
    "execute", List::class.java, Int::class.javaPrimitiveType
  ).apply { isAccessible = true }

  private class PendingProvider(config: ProviderConfig) : AbstractProvider(config) {
    val request = SerialRunnable(config)

    override fun run() = Unit

    fun succeed(oaid: String) {
      getConsumer().onSuccess(IdentifierResult(oaid))
    }
  }

  @Before
  fun setUp() {
    CacheCenter.clear()
  }

  @After
  fun tearDown() {
    requests.forEach { it.dispose() }
    worker.shutdownNow()
    CacheCenter.clear()
  }

  private fun start(merge: Boolean): PendingProvider {
    val conf = config.clone().apply { isMergeRequests = merge }
    val provider = PendingProvider(conf)
    requests.add(provider.request)
    conf.executor = Executor { execute.invoke(provider.request, listOf(provider), 0) }
    provider.request.run()
    return provider
  }

  private fun <T> completeAfter(merge: Boolean, action: (SerialRunnable) -> T): T {
    val provider = start(merge)
    val release = CountDownLatch(1)
    val pending = worker.submit {
      assertTrue(release.await(5, SECONDS))
      provider.succeed("old")
    }
    try {
      return action(provider.request)
    } finally {
      release.countDown()
      pending.get(5, SECONDS)
    }
  }

  @Test
  fun cancelledRequestCannotOverwriteNewCache() {
    checkReplacement(merge = false)
  }

  @Test
  fun cancelledGroupCannotOverwriteNewCache() {
    checkReplacement(merge = true)
  }

  private fun checkReplacement(merge: Boolean) {
    completeAfter(merge) { owner ->
      owner.dispose()
      start(merge).succeed("new")
      assertEquals("new", CacheCenter.get(config)?.oaid)
    }
    assertEquals("new", CacheCenter.get(config)?.oaid)
  }

  @Test
  fun lateResultCannotPublishToReplacementGroup() {
    val replacement = completeAfter(merge = true) { owner ->
      owner.dispose()
      start(merge = true)
    }
    assertNull(CacheCenter.get(config))
    assertFalse(replacement.request.isDisposed)
    replacement.succeed("new")
    assertEquals("new", CacheCenter.get(config)?.oaid)
  }

  @Test
  fun cancelledOwnerStillCachesForRemainingSubscriber() {
    val follower = completeAfter(merge = true) { owner ->
      val subscriber = start(merge = true)
      owner.dispose()
      subscriber
    }
    assertTrue(follower.request.isDisposed)
    assertEquals("old", CacheCenter.get(config)?.oaid)
  }

  @Test
  fun cancellingLastSubscriberPreventsCacheWrite() {
    completeAfter(merge = true) { owner ->
      val follower = start(merge = true)
      owner.dispose()
      follower.request.dispose()
    }
    assertNull(CacheCenter.get(config))
  }

  @Test
  fun racingCompletionCannotWriteAfterDisposeReturns() {
    val barrier = CyclicBarrier(2)
    val replacement = IdentifierResult("new")
    for (merge in listOf(false, true)) {
      repeat(100) {
        CacheCenter.clear()
        val provider = start(merge)
        val pending = worker.submit {
          barrier.await(5, SECONDS)
          provider.succeed("old")
        }
        barrier.await(5, SECONDS)
        provider.request.dispose()
        CacheCenter.put(config, replacement)
        pending.get(5, SECONDS)
        assertEquals("merge=$merge", replacement.oaid, CacheCenter.get(config)?.oaid)
      }
    }
  }
}
