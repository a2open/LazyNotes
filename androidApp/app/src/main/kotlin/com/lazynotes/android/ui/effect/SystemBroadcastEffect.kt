package com.lazynotes.android.ui.effect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * 在当前组合生命周期内动态注册非导出系统广播；回调更新不会触发重复注册。
 * 仅适用于受保护的系统广播（如时区变化）或应用内广播。
 *
 * @param action 要监听的广播 Action 名称。
 * @param additionalActions 与主广播共用接收器的其他动作，默认只监听主广播。
 * @param onReceive 匹配到任一动作时的接收回调。
 */
@Composable
fun SystemBroadcastEffect(
    action: String,
    vararg additionalActions: String,
    onReceive: (Intent) -> Unit,
) {
    val context = LocalContext.current
    val currentOnReceive by rememberUpdatedState(onReceive)

    DisposableEffect(context, action, *additionalActions) {
        val filter = IntentFilter(action).apply {
            additionalActions.forEach { addAction(it) }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent != null && filter.hasAction(intent.action)) {
                    currentOnReceive(intent)
                }
            }
        }
        // Android 13+ 动态注册广播必须显式声明导出策略。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }
}
