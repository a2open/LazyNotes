package com.lazynotes.android

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.lazynotes.android.core.state.AppContainer
import com.lazynotes.android.core.state.AppContainerOwner
import com.lazynotes.android.ui.image.AppImageCache
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.createAccountStore
import kotlinx.coroutines.MainScope

/** 应用入口：统一创建进程级依赖容器（除 `uiTest` 变体外启用账号协调器），并提供进程级图片加载配置。 */
class LazyNotesApplication : Application(), AppContainerOwner, SingletonImageLoader.Factory {
    override var accountStore: AccountStore? = null
        private set

    override lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        accountStore = if (BuildConfig.BUILD_TYPE != "uiTest") {
            createAccountStore(this, MainScope())
        } else {
            null
        }
        appContainer = AppContainer(this, accountStore)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        AppImageCache.createImageLoader(context)
}
