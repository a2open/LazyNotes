package com.lazynotes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lazynotes.shared.TimelinePreview
import com.lazynotes.shared.TimelineSnapshot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val snapshot = TimelinePreview.snapshot()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                TimelineSample(snapshot)
            }
        }
    }
}

@Composable
private fun TimelineSample(snapshot: TimelineSnapshot) {
    val dark = isSystemInDarkTheme()
    Surface(color = if (dark) Color(0xFF111111) else Color(0xFFEDEDED)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Text(
                snapshot.title,
                Modifier.align(Alignment.CenterHorizontally).padding(16.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            HorizontalDivider()
            Text(
                "KMP 联调 · ${snapshot.noteId}",
                Modifier.align(Alignment.CenterHorizontally).padding(20.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                snapshot.text,
                Modifier.align(Alignment.End).padding(horizontal = 16.dp)
                    .widthIn(max = 290.dp)
                    .background(if (dark) Color(0xFF36A65E) else Color(0xFF95EC69), RoundedCornerShape(7.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                color = Color.Black,
            )
        }
    }
}
