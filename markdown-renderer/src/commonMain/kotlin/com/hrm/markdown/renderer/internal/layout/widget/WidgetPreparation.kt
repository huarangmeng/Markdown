package com.hrm.markdown.renderer.internal.layout.widget

/** A bounded cache for identical requests within one document's renderer configuration. */
internal class WidgetPreparation<Request : Any>(
    private val build: (Request) -> PreparedWidget?,
) {
    private val results = linkedMapOf<Request, PreparedWidget?>()

    fun prepare(request: Request): PreparedWidget? {
        if (request in results) return results[request]
        val result = build(request)
        if (results.size >= 128) results.remove(results.keys.first())
        results[request] = result
        return result
    }
}
