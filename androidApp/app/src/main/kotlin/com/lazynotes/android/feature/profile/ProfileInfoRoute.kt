package com.lazynotes.android.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * 个人信息路由容器：仅订阅账号资料与编辑态，关闭空间统计与退出弹层订阅以减少无关开销。
 */
@Composable
internal fun ProfileInfoRoute(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = viewModel(
        factory = remember {
            ProfileViewModel.factory(
                observeStats = false,
                observeExitDialogs = false
            )
        },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val avatarPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.replaceAvatarFromUri(uri)
        }
    }

    val actions = remember(viewModel, onBack, avatarPicker) {
        ProfileInfoActions(
            onBack = onBack,
            onPickAvatar = {
                avatarPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            },
            onOpenNicknameEditor = viewModel::openNicknameEditor,
            onUpdateNicknameDraft = viewModel::updateNicknameDraft,
            onDismissNicknameEditor = viewModel::dismissNicknameEditor,
            onSaveNickname = viewModel::saveNickname,
        )
    }

    ProfileInfoScreen(state = state, actions = actions)
}
