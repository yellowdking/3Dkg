package com.yellowdking.threedkg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.yellowdking.threedkg.data.PuzzleRepository
import com.yellowdking.threedkg.state.EditorViewModel
import com.yellowdking.threedkg.ui.editor.EditorScreen

class MainActivity : ComponentActivity() {
    private val editorViewModel: EditorViewModel by viewModels {
        EditorViewModel.factory(PuzzleRepository(applicationContext.filesDir))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = Color(0xFFF3F5F8),
                    surface = Color(0xFFFFFFFF),
                    primary = Color(0xFF2563EB),
                    onSurface = Color(0xFF111827),
                ),
            ) {
                EditorScreen(viewModel = editorViewModel)
            }
        }
    }
}
