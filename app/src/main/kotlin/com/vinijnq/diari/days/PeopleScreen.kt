package com.vinijnq.diari.days

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ai.Moment
import com.vinijnq.diari.ai.Person
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.ai.nameKey
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.ui.BigButton
import com.vinijnq.diari.ui.Chip
import com.vinijnq.diari.ui.Choices
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Field
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.GlassScene
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SceneTitle
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.monthSeenFrom
import com.vinijnq.diari.ui.onDayFrom
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import java.time.LocalDate

/** Null until they were read. Every fix brings them again. */
@Composable
private fun rememberPeople(questions: Questions): State<List<Person>?> =
    produceState<List<Person>?>(null, questions, questions.fixes.all) { value = questions.people() }

/** Who is who: everyone he writes about, with who it is in his own words. */
@Composable
internal fun PeopleScreen(questions: Questions, today: LocalDate, onPerson: (Person) -> Unit, onBack: () -> Unit) {
    val people by rememberPeople(questions)
    var showsHidden by remember { mutableStateOf(false) }
    val (hidden, there) = people.orEmpty().partition { it.hidden }
    GlassScene(onBack = onBack) { room ->
        Days(rememberLazyListState(), room) {
            item(key = "titulo") { SceneTitle("Pessoas", Modifier.column().padding(bottom = 14.dp)) }
            if (people != null && there.isEmpty()) item(key = "nada") {
                Explained("Quem aparecer nos teus dias entra aqui depois que a IA ler.", Modifier.column())
            }
            items(there, key = { it.keys.min() }) { PersonLine(it, today, Modifier.animateItem()) { onPerson(it) } }
            if (hidden.isNotEmpty()) item(key = "fora") {
                Chip(
                    if (showsHidden) "Esconder quem eu tirei" else "Ver quem eu tirei",
                    Modifier.animateItem().column().padding(top = 14.dp),
                ) { showsHidden = !showsHidden }
            }
            if (showsHidden) items(hidden, key = { it.keys.min() }) { PersonLine(it, today, Modifier.animateItem()) { onPerson(it) } }
        }
    }
}

@Composable
private fun PersonLine(person: Person, today: LocalDate, modifier: Modifier, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Column(modifier.tappable("Ver o que tu escreveu", onTap).column().heightIn(min = 48.dp).padding(vertical = 10.dp)) {
        BasicText(person.name, style = rememberStyle(cuts.weekday.copy(size = 18, optical = 18), 24.sp).copy(color = colors.text))
        val soft = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft)
        person.who?.let { BasicText(it, style = soft) }
        val days = person.called.size
        BasicText("${if (days == 1) "1 dia" else "$days dias"}, o último ${person.called.keys.max().onDayFrom(today)}", style = soft)
    }
}

/** Everything he wrote about one person, from the first day to the last. Each piece opens its day. */
@Composable
internal fun PersonScreen(questions: Questions, key: String, today: LocalDate, onMoment: (Moment) -> Unit, onBack: () -> Unit) {
    val people by rememberPeople(questions)
    val person = people?.find { key in it.keys }
    val moments by produceState<List<Moment>?>(null, person) { value = person?.let { questions.momentsWith(it) } }
    var fixing by remember { mutableStateOf(false) }
    val style = rememberStyle(rememberCuts().question, 25.sp)
    GlassScene(onBack = onBack) { room ->
        Days(rememberLazyListState(), room) {
            if (person == null) return@Days
            item(key = "titulo") {
                Column(Modifier.column()) {
                    SceneTitle(person.name)
                    person.who?.let { Explained(it, Modifier.padding(top = 4.dp)) }
                    if (person.alsoCalled.isNotEmpty()) Explained("Também: ${person.alsoCalled.joinToString()}")
                    Chip("Corrigir", Modifier.padding(top = 4.dp, bottom = 8.dp)) { fixing = true }
                }
            }
            if (moments?.isEmpty() == true) item(key = "nada") { Explained("Nenhum trecho com esse nome.", Modifier.column()) }
            items(moments.orEmpty().groupBy { it.date }.toList(), key = { it.first.toEpochDay() }) { (date, there) ->
                DateRow(date, Modifier.column().padding(vertical = 12.dp), month = date.monthSeenFrom(today)) {
                    for (moment in there) BasicText(
                        moment.words,
                        Modifier.fillMaxWidth().tappable("Abrir nesse trecho") { onMoment(moment) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                        style = style.copy(color = DiariTheme.colors.text),
                    )
                }
            }
        }
    }
    if (fixing && person != null) PersonSheet(questions, person, people.orEmpty()) { fixing = false }
}

/** Fixes what the AI understood wrong. What is written here is worth more than what it finds later. */
@Composable
private fun PersonSheet(questions: Questions, person: Person, people: List<Person>, onDismiss: () -> Unit) {
    val name = rememberTextFieldState(person.name)
    val who = rememberTextFieldState(person.who.orEmpty())
    var failed by remember { mutableStateOf(false) }
    fun done(saved: Boolean) { if (saved) onDismiss() else failed = true }
    GlassSheet("Corrigir", onDismiss, dismissOutside = false) {
        val typed = nameKey(name.text.toString())
        val other = people.find { it !== person && nameKey(it.name) == typed }
        SheetWords(
            "Quem é?",
            when {
                failed -> "Não consegui guardar. Tenta de novo."
                other != null -> "${other.name} já existe. As duas viram uma pessoa só."
                else -> "A IA usa isso pra saber de quem tu tá falando."
            },
        )
        Line(name, "Nome")
        Line(who, "Quem é, do teu jeito")
        Choices { part ->
            BigButton("Deixar", part(1f), Tone.Quiet, onDismiss)
            BigButton("Guardar", part(1f)) { done(questions.fixes.fix(person, name.text.toString(), who.text.toString())) }
        }
        Column(Modifier.padding(horizontal = 6.dp)) {
            if (person.isJoined) Chip("Separar de novo") { done(questions.fixes.separate(person)) }
            Chip(if (person.hidden) "Voltar pra lista" else "Tirar da lista") { done(questions.fixes.hide(person, !person.hidden)) }
        }
    }
}

@Composable
private fun Line(state: TextFieldState, hint: String) = Field(
    state, hint, rememberStyle(rememberCuts().listLine, 26.sp),
    Modifier.fillMaxWidth().background(DiariTheme.colors.background, RoundedCornerShape(16.dp))
        .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 13.dp),
    writes = true,
)
