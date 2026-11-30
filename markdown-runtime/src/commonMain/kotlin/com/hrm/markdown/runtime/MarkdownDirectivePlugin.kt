package com.hrm.markdown.runtime

/**
 * 把同一项 Markdown 扩展所需的能力注册在一起。只有 [id] 必须实现，只覆盖插件实际使用的成员。
 *
 * - 转换自定义输入语法时提供 [inputTransformers]。
 * - 自定义标签在 Compose 中显示时提供 [blockDirectiveRenderers] 或 [inlineDirectiveRenderers]。
 * - 自定义标签需要导出到 HTML 时提供对应的 HTML 回退。
 * - 替换公式或代码等原生内容的绘制时，只需实现 [registerReplacements]。
 *
 * 注册信息应在同一插件实例的生命周期内保持稳定。需要更换实现时，传入新的插件实例。
 */
interface MarkdownDirectivePlugin {
    /** 插件标识，用于排序和诊断。 */
    val id: String

    /**
     * 按优先级和 [id] 升序注册，默认为 0。输入转换器按此顺序串联执行。
     * 同一标签在同一输出通道重复注册，或同一能力被多次替换时，最后注册的实现生效。
     */
    val priority: Int get() = 0

    /**
     * 解析前执行的文本转换，按列表顺序应用。接收原文字符串的入口负责执行转换，
     * 接收已解析文档的入口直接消费该文档。
     */
    val inputTransformers: List<MarkdownInputTransformer> get() = emptyList()

    /** 以标签名为键，为块级指令提供 Compose 渲染。 */
    val blockDirectiveRenderers: Map<String, MarkdownBlockDirectiveRenderer> get() = emptyMap()

    /** 以标签名为键，为行内指令提供 Compose 渲染。 */
    val inlineDirectiveRenderers: Map<String, MarkdownInlineDirectiveRenderer> get() = emptyMap()

    /** 以标签名为键，为块级指令提供 HTML 导出结果。 */
    val htmlDirectiveFallbacks: Map<String, HtmlDirectiveFallback> get() = emptyMap()

    /** 以标签名为键，为行内指令提供 HTML 导出结果。 */
    val htmlInlineDirectiveFallbacks: Map<String, HtmlInlineDirectiveFallback> get() = emptyMap()

    /**
     * 在构建注册表时登记替换项。使用能力提供方发布的 key。
     * 此时只注册实现，实际测量和绘制由使用该能力的渲染器调用。
     */
    fun registerReplacements(registrar: MarkdownPluginRegistrar) {}
}
