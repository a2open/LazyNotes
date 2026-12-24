package com.lazynotes.android.feature.profile.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lazynotes.android.BuildConfig
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.NICKNAME_LIMIT
import com.lazynotes.shared.profile.ProfileError
import com.lazynotes.shared.profile.ProfilePreviewFixtures

/** 真实 Dialog 窗口宿主，仅负责弹窗生命周期与遮罩交互。 */
@Composable
internal fun ProfileDialogHost(
    canDismiss: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
        ),
        content = content,
    )
}

/** 修改昵称纯 UI 卡片，脱离 Dialog 窗口便于独立预览；留空保存可恢复默认标题。 */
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
    ProfileDialogCard(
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

/** 「关于懒人笔记」纯 UI 卡片，脱离 Dialog 窗口便于独立预览。 */
@Composable
internal fun AboutDialogCard(
    versionName: String = BuildConfig.VERSION_NAME,
    onDismiss: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    ProfileDialogCard(
        title = "懒人笔记",
        confirmText = "知道了",
        canDismiss = true,
        canConfirm = true,
        dismissText = null,
        onDismiss = onDismiss,
        onConfirm = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "版本 $versionName",
                color = colors.muted,
                fontSize = 13.sp,
            )
            Text(
                text = "像给自己发消息一样，随手记下灵感与生活，离线可用，之后再慢慢整理。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
internal fun ProfileDialogCard(
    title: String,
    confirmText: String,
    canDismiss: Boolean,
    canConfirm: Boolean,
    dismissText: String? = "取消",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmColor: Color = LocalTimelineColors.current.primary,
    content: @Composable () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        contentColor = colors.ink,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissText != null) {
                    TextButton(onClick = onDismiss, enabled = canDismiss) {
                        Text(dismissText, color = colors.muted)
                    }
                }
                TextButton(onClick = onConfirm, enabled = canConfirm) {
                    Text(
                        text = confirmText,
                        color = if (canConfirm) confirmColor else colors.muted,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProfileDialogPreviewHost(content: @Composable () -> Unit) {
    LazyNotesTheme {
        Box(
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Preview(name = "修改昵称弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "修改昵称弹窗 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NicknameEditorDialogPreview() {
    val state = ProfilePreviewFixtures.editingNickname()
    ProfileDialogPreviewHost {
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
@Preview(name = "修改昵称超限 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NicknameEditorDialogTooLongPreview() {
    val state = ProfilePreviewFixtures.editingNicknameTooLong()
    ProfileDialogPreviewHost {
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

@Preview(name = "关于弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "关于弹窗 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AboutDialogPreview() {
    ProfileDialogPreviewHost {
        AboutDialogCard(versionName = "0.2.0", onDismiss = {})
    }
}
