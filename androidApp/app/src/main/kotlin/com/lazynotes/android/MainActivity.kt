package com.lazynotes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.navigation.LazyNotesApp

/** 应用主入口：启用边到边显示并挂载导航根容器，业务 ViewModel 由各页面导航作用域按需持有。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LazyNotesTheme {
                LazyNotesApp()
            }
        }
    }
}
