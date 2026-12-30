package com.vinijnq.diari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vinijnq.diari.ui.DiariTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as DiariApplication
    private val diary get() = app.diary

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        setContent {
            DiariTheme {
                DiariApp(diary, app.questions, app.settings)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        diary.flush()
        app.questions.flush()
    }
}
