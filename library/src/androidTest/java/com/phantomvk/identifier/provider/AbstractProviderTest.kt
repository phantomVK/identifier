package com.phantomvk.identifier.provider

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.phantomvk.identifier.model.ProviderConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AbstractProviderTest {
  private val provider = TestProvider(ProviderConfig(InstrumentationRegistry.getInstrumentation().targetContext))

  private class TestProvider(config: ProviderConfig) : AbstractProvider(config) {
    override fun run() = Unit

    fun validatedId(id: String?): String? = checkId(id).id

    fun errorMessage(id: String?): String? = (checkId(id) as? Failed)?.msg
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
}
