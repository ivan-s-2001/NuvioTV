package com.nuvio.tv.core.extensions

import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class NativeExtensionRegistryTest {
    private fun home(
        id: String,
        priority: Int = 0,
        version: Int = 1,
        action: (List<String>) -> List<String>
    ) = object : HomeOrderExtension {
        override val descriptor = ExtensionDescriptor(
            id, id, version, priority, setOf(ExtensionCapability.HOME_ORDER)
        )
        override fun order(keys: List<String>) = action(keys)
    }

    @Test fun orderIsDeterministicAndValid() {
        val calls = mutableListOf<String>()
        val first = home("first", 10) { calls.add("first"); it.reversed() }
        val second = home("second", 0) { calls.add("second"); it }
        val registry = NativeExtensionRegistry(listOf(second, first))
        assertEquals(listOf("b", "a"), registry.orderHome(listOf("a", "b")))
        assertEquals(listOf("first", "second"), calls)
    }

    @Test fun invalidOrBrokenHookCannotDestroyRows() {
        val invalid = home("invalid", 20) { listOf("invented") }
        val broken = home("broken", 10) { throw IllegalStateException("test failure") }
        val valid = home("valid") { it.reversed() }
        val registry = NativeExtensionRegistry(listOf(invalid, broken, valid))
        assertEquals(listOf("b", "a"), registry.orderHome(listOf("a", "b")))
        assertEquals(mapOf("invalid" to 1L, "broken" to 1L), registry.failureCounts())
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsAreRejected() {
        NativeExtensionRegistry(listOf(home("same") { it }, home("same") { it }))
    }

    @Test(expected = IllegalArgumentException::class)
    fun incompatibleVersionIsRejected() {
        NativeExtensionRegistry(listOf(home("future", version = 99) { it }))
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotSwallowed() {
        NativeExtensionRegistry(listOf(home("cancel") { throw CancellationException() }))
            .orderHome(listOf("a"))
    }

    @Test fun undeclaredCapabilityDoesNotExecute() {
        val extension = object : HomeOrderExtension {
            override val descriptor = ExtensionDescriptor("no-grant", "no-grant", capabilities = emptySet())
            override fun order(keys: List<String>): List<String> = error("Must not execute")
        }
        val registry = NativeExtensionRegistry(listOf(extension))
        assertEquals(listOf("a"), registry.orderHome(listOf("a")))
        assertTrue(registry.failureCounts().isEmpty())
    }
}
