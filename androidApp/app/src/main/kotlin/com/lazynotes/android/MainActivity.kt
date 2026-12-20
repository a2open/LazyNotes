package com.lazynotes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.lazynotes.android.feature.timeline.LazyNotesTheme
import com.lazynotes.android.feature.timeline.TimelineRoute
import com.lazynotes.android.feature.timeline.TimelineViewModel

/** 应用主入口：启用边到边显示，将时间线状态交给 [TimelineViewModel] 持有。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[TimelineViewModel::class.java]
        setContent {
            LazyNotesTheme {
                TimelineRoute(viewModel)
            }
        }
    }
}
