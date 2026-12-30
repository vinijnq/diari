package com.vinijnq.diari.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/** Opens the page where the words that were looked for are, and marks them for a moment. */
@Composable
internal fun ShowPassage(state: WritingState, passage: IntRange?) {
    val follow = LocalFollow.current
    LaunchedEffect(state, passage) {
        if (passage == null || follow == null) return@LaunchedEffect
        var view = state.view
        // The text has its lines and its place only after the first frame.
        while (view?.layout == null || !follow.show(state, view.topOfLineAt(passage.first))) {
            withFrameNanos { }
            view = state.view
        }
        if (view.writable || passage.last >= view.length()) return@LaunchedEffect
        val fade = Animatable(1f)
        try {
            view.setSelection(passage.first, passage.last + 1)
            delay(1_600)
            fade.animateTo(0f, tween(900)) { view.selectionAlpha = value }
        } finally {
            // Someone may already be writing here, with a caret of their own.
            if (!view.writable) view.setSelection(view.length())
            view.selectionAlpha = 1f
        }
    }
}
