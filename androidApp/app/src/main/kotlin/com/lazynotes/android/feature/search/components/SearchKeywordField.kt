package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/**
 * 组合检索关键词输入框：随输入即时回显，查询节流由共享层控制；无障碍语义标记为“搜索输入框”。
 *
 * @param keyword 当前关键词文本；非空时在右侧显示“清除”按钮。
 */
@Composable
internal fun SearchKeywordField(keyword: String, onUpdateKeyword: (String) -> Unit) {
    val colors = LocalTimelineColors.current
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = keyword,
        onValueChange = onUpdateKeyword,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // 输入已触发实时查询，搜索键只结束输入。
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        leadingIcon = { SearchIcon(color = colors.muted) },
        trailingIcon = if (keyword.isNotEmpty()) {
            {
                TextButton(onClick = { onUpdateKeyword("") }) {
                    Text("清除", color = colors.muted, fontSize = 13.sp)
                }
            }
        } else {
            null
        },
        placeholder = { Text("搜索笔记内容", color = colors.muted, fontSize = 15.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.divider,
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "搜索输入框" },
    )
}

@Preview(name = "关键词 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "关键词 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchKeywordFieldPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Column {
                SearchKeywordField("") {}
                SearchKeywordField("骑行") {}
            }
        }
    }
}
