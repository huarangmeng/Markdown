package com.hrm.markdown.preview.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.hrm.markdown.preview.PreviewCategory

internal val pluginPreviewCategory = PreviewCategory(
    id = "plugins",
    title = "插件",
    description = "自定义指令、HTML 导出与内置渲染替换",
    icon = "🧩",
    groups = listOf(
        directivePluginPreviewGroup,
        renderPluginPreviewGroup,
    ),
)

@Composable
internal fun PluginPreviewSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Switch(checked = checked, onCheckedChange = onCheckedChange)
        Text(label)
    }
}
