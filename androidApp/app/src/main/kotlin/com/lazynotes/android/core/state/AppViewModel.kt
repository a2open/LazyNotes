package com.lazynotes.android.core.state

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * 在当前导航作用域内获取业务 ViewModel，并由 [LocalAppContainer] 显式注入进程级依赖容器。
 * 避免在各 ViewModel 中重复编写 `ViewModelProvider.Factory` 或反查 `Application`。
 */
@Composable
internal inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (container: AppContainer) -> VM,
): VM {
    val provided = LocalAppContainer.current
    return viewModel(key = key) {
        val container = provided ?: requireNotNull(this[APPLICATION_KEY]).findAppContainer()
        create(container)
    }
}
