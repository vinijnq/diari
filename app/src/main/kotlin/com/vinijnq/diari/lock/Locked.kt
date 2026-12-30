package com.vinijnq.diari.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.page.DayHeader
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import java.time.LocalDate

/**
 * Closed, there is only the date where it always is. Once open, the words come in around it.
 *
 * What is behind the lock is not even composed while it is closed.
 */
@Composable
fun Locked(lock: Lock, today: LocalDate, onAsk: () -> Unit, content: @Composable () -> Unit) {
    val arrival = remember { Animatable(if (lock.isClosed) 0f else 1f) }
    LaunchedEffect(lock.isClosed) {
        if (lock.isClosed) arrival.snapTo(0f) else arrival.animateTo(1f, spring(stiffness = 180f))
    }
    // He may be back from copying a key somewhere, and finds the screen he left.
    val places = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(DiariTheme.colors.background)) {
        if (lock.isClosed || arrival.value < 1f) ClosedPage(today, onAsk)
        if (!lock.isClosed) {
            Box(Modifier.graphicsLayer { alpha = arrival.value }) {
                places.SaveableStateProvider("diario") { content() }
            }
        }
    }
}

@Composable
private fun ClosedPage(today: LocalDate, onAsk: () -> Unit) {
    val ask by rememberUpdatedState(onAsk)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { ask() } },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = Rhythm.column).fillMaxWidth()) {
            DayHeader(today, today, onOpenDays = onAsk)
            BasicText(
                "Toca pra abrir",
                Modifier.tappable("Abrir o diário", onAsk).padding(horizontal = Rhythm.margin),
                style = rememberStyle(rememberCuts().month, 21.sp).copy(color = DiariTheme.colors.soft),
            )
        }
    }
}
