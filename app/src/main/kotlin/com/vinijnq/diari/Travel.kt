package com.vinijnq.diari

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import java.time.LocalDate

/** Carries the date between its page and its line in the list, so it reads as one thing that moves. */
@OptIn(ExperimentalSharedTransitionApi::class)
class Travel(private val shared: SharedTransitionScope, private val visibility: AnimatedVisibilityScope) {

    @Composable
    fun number(date: LocalDate, moves: Boolean): Modifier = carry("numero-$date", moves)

    @Composable
    fun weekday(date: LocalDate, moves: Boolean): Modifier = carry("dia-$date", moves)

    @Composable
    private fun carry(key: String, moves: Boolean): Modifier {
        if (!moves) return Modifier
        return with(shared) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key),
                animatedVisibilityScope = visibility,
                boundsTransform = { _, _ -> spring(dampingRatio = 0.9f, stiffness = 380f) },
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillHeight),
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberTravel(shared: SharedTransitionScope, visibility: AnimatedVisibilityScope): Travel =
    remember(shared, visibility) { Travel(shared, visibility) }
