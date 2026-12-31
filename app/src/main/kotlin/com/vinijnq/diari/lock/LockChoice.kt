package com.vinijnq.diari.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.settings.Label
import com.vinijnq.diari.settings.Paper
import com.vinijnq.diari.ui.Toggle
import com.vinijnq.diari.ui.tappable

/** Turns the lock on and off. Both ask first: on, to be sure that it works, and off, to be sure that it is him. */
@Composable
fun LockChoice(lock: Lock, ask: (title: String, onYes: () -> Unit) -> Unit) {
    var impossible by remember { mutableStateOf(false) }
    Paper(
        Modifier
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(lock.isOn) }
            .tappable(if (lock.isOn) "Desligar" else "Ligar") {
                val turnOn = !lock.isOn
                impossible = turnOn && !lock.canTurnOn()
                if (!impossible) ask(if (turnOn) "Ligar a digital" else "Desligar a digital") { lock.turn(turnOn) }
            },
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label("Bloqueio do diário")
                Explained("Digital ou senha do celular")
            }
            Toggle(lock.isOn)
        }
    }
    Explained(
        if (impossible) "Teu celular tá sem senha. Põe uma nos ajustes dele e volta aqui."
        else "Pede de novo depois de 30 segundos fora do app e não deixa tirar print.",
        Modifier.padding(horizontal = 12.dp),
    )
}
