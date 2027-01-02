package com.lazynotes.android

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.lazynotes.android.core.state.AccountStoreOwner
import com.lazynotes.android.ui.image.AppImageCache
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.createAccountStore
import kotlinx.coroutines.MainScope

/** 应用入口：除 `uiTest` 变体外统一创建进程级账号协调器，并提供进程级图片加载配置；未配置云端环境时自动保持游客模式。 */
class LazyNotesApplication : Application(), AccountStoreOwner, SingletonImageLoader.Factory {
    override var accountStore: AccountStore? = null
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.BUILD_TYPE != "uiTest") {
            accountStore = createAccountStore(this, MainScope())
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        AppImageCache.createImageLoader(context)
}
