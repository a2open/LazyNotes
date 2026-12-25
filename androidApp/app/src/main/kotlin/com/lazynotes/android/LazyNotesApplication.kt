package com.lazynotes.android

import android.app.Application
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.createAccountStore
import kotlinx.coroutines.MainScope

/** 仅调试应用恢复开发环境会话，账号与游客笔记分别保存在独立空间。 */
class LazyNotesApplication : Application(), AccountStoreOwner {
    override var accountStore: AccountStore? = null
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.BUILD_TYPE == "debug") {
            accountStore = createAccountStore(this, MainScope())
        }
    }
}
