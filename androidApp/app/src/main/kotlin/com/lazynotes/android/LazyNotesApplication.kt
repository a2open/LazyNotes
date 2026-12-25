package com.lazynotes.android

import android.app.Application
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.createAccountStore
import kotlinx.coroutines.MainScope

/** 应用入口：除 `uiTest` 变体外统一创建进程级账号协调器；未配置云端环境时自动保持游客模式。 */
class LazyNotesApplication : Application(), AccountStoreOwner {
    override var accountStore: AccountStore? = null
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.BUILD_TYPE != "uiTest") {
            accountStore = createAccountStore(this, MainScope())
        }
    }
}
