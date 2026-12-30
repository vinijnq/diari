package com.vinijnq.diari

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vinijnq.diari.ui.DiariTheme

/** The app's root. Blank on purpose until the first screen exists. */
@Composable
fun DiariApp() {
    Box(
        Modifier
            .fillMaxSize()
            .background(DiariTheme.colors.background),
    )
}
