package com.vinijnq.diari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vinijnq.diari.ui.DiariTheme

class MainActivity : ComponentActivity() {
    private val diary get() = (application as DiariApplication).diary

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        setContent {
            DiariTheme {
                DiariApp(diary, (application as DiariApplication).settings)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        diary.flush()
    }
}
