package com.hrm.markdown.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class MarkdownDirectiveReplacementsTest {
    @Test
    fun should_resolve_replacements_by_key_identity_and_plugin_order() {
        val key = MarkdownPluginKey<String>("feature")
        val otherKey = MarkdownPluginKey<Int>("feature")
        val registry = MarkdownDirectiveRegistry(listOf(
            plugin("z") {
                replace(key, "z")
                replace(otherKey, 4)
            },
            plugin("a", priority = 1) { replace(key, "priority") },
            plugin("a") { replace(key, "a") },
        ))

        assertEquals("priority", registry.findReplacement(key))
        assertEquals(4, registry.findReplacement(otherKey))
        assertNull(registry.findReplacement(MarkdownPluginKey<String>("feature")))
        assertSame(MarkdownDirectivePipeline.Empty, registry.inputPipeline)
    }

    @Test
    fun should_snapshot_replacements_and_resolve_same_priority_by_id() {
        val key = MarkdownPluginKey<String>("feature")
        lateinit var savedRegistrar: MarkdownPluginRegistrar
        val registry = MarkdownDirectiveRegistry(listOf(
            plugin("z") {
                savedRegistrar = this
                replace(key, "z")
            },
            plugin("a") { replace(key, "a") },
        ))
        savedRegistrar.replace(key, "later")

        assertEquals("z", registry.findReplacement(key))
    }

    private fun plugin(
        id: String,
        priority: Int = 0,
        register: MarkdownPluginRegistrar.() -> Unit,
    ): MarkdownDirectivePlugin = object : MarkdownDirectivePlugin {
        override val id = id
        override val priority = priority
        override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
            registrar.register()
        }
    }
}
