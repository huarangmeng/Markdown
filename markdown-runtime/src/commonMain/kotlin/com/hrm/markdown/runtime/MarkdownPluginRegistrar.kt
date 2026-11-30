package com.hrm.markdown.runtime

/**
 * Identifies a replaceable capability and the type of its implementation. Use the key
 * published by the capability owner. Two instances with the same [name] are distinct keys.
 *
 * @param T The implementation type accepted by this capability.
 * @property name A diagnostic name shown when registrations conflict.
 */
class MarkdownPluginKey<T : Any>(val name: String)

/**
 * Collects one plugin's replacements during [MarkdownDirectivePlugin.registerReplacements].
 * The registry takes a snapshot of these entries after the callback returns.
 */
class MarkdownPluginRegistrar internal constructor() {
    internal val replacements = linkedMapOf<MarkdownPluginKey<*>, Any>()

    /**
     * Provide [implementation] for the capability identified by [key]. A subsequent registration
     * for the same key takes precedence according to the registry's plugin order.
     */
    fun <T : Any> replace(key: MarkdownPluginKey<T>, implementation: T) {
        replacements[key] = implementation
    }
}
