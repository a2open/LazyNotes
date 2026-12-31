package com.lazynotes.android.feature.profile.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.AppDialogCard
import com.lazynotes.android.ui.component.AppDialogPreviewHost
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.NICKNAME_LIMIT
import com.lazynotes.shared.profile.ProfileError
import com.lazynotes.shared.profile.ProfilePreviewFixtures

/**
 * 修改昵称纯 UI 卡片，脱离 Dialog 窗口便于独立预览；留空保存可恢复默认标题。
 *
 * @param draft 昵称输入框当前文本。
 * @param saving 是否正在保存昵称，为 true 时禁用输入与取消操作。
 * @param canSave 是否满足保存条件，控制确认按钮可用态。
 * @param error 昵称校验或保存失败原因，为空时不展示错误文案。
 */
@Composable
internal fun NicknameEditorDialogCard(
    draft: String,
    saving: Boolean,
    canSave: Boolean,
    error: ProfileError?,
    onUpdateDraft: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    AppDialogCard(
        title = "修改昵称",
        confirmText = if (saving) "保存中…" else "保存",
        canDismiss = !saving,
        canConfirm = canSave,
        onDismiss = onDismiss,
        onConfirm = onSave,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = onUpdateDraft,
                enabled = !saving,
                singleLine = true,
                placeholder = { Text("留空恢复默认标题", color = colors.muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.divider,
                    focusedContainerColor = colors.background,
                    unfocusedContainerColor = colors.background,
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            val errorText = when (error) {
                ProfileError.NicknameTooLong -> "昵称最多 $NICKNAME_LIMIT 字"
                ProfileError.NicknameSaveFailed -> "昵称保存失败，请重试"
                else -> null
            }
            if (errorText != null) {
                Text(text = errorText, color = colors.danger, fontSize = 13.sp)
            }
        }
    }
}

@Preview(name = "修改昵称弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "修改昵称弹窗 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NicknameEditorDialogPreview() {
    val state = ProfilePreviewFixtures.editingNickname()
    AppDialogPreviewHost {
        NicknameEditorDialogCard(
            draft = state.nicknameDraft.orEmpty(),
            saving = state.savingNickname,
            canSave = state.canSaveNickname,
            error = state.error,
            onUpdateDraft = {},
            onDismiss = {},
            onSave = {},
        )
    }
}

@Preview(name = "修改昵称超限 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "修改昵称超限 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NicknameEditorDialogTooLongPreview() {
    val state = ProfilePreviewFixtures.editingNicknameTooLong()
    AppDialogPreviewHost {
        NicknameEditorDialogCard(
            draft = state.nicknameDraft.orEmpty(),
            saving = state.savingNickname,
            canSave = state.canSaveNickname,
            error = state.error,
            onUpdateDraft = {},
            onDismiss = {},
            onSave = {},
        )
    }
}
