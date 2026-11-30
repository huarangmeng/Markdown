package com.hrm.markdown.runtime

/**
 * Identifies a replaceable capability and the type of its implementation. Use the key
 * published by the capability owner. Its name is for diagnostics and does not determine identity.
 */
class MarkdownPluginKey<T : Any>(val name: String)

/** Collects replacements while a directive registry is being built. */
class MarkdownPluginRegistrar internal constructor() {
    internal val replacements = linkedMapOf<MarkdownPluginKey<*>, Any>()

    /** Replace the implementation of [key] for this registry. */
    fun <T : Any> replace(key: MarkdownPluginKey<T>, implementation: T) {
        replacements[key] = implementation
    }
}
