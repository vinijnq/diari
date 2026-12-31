package com.vinijnq.diari

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.ai.findQuote
import com.vinijnq.diari.days.DaysScreen
import com.vinijnq.diari.days.PeopleScreen
import com.vinijnq.diari.days.PersonScreen
import com.vinijnq.diari.days.Reread
import com.vinijnq.diari.days.RereadSheet
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.page.DayHeader
import com.vinijnq.diari.page.OpenDayPage
import com.vinijnq.diari.page.PageBar
import com.vinijnq.diari.page.PastDayPage
import com.vinijnq.diari.page.PinSheet
import com.vinijnq.diari.page.WritingState
import com.vinijnq.diari.page.finishDay
import com.vinijnq.diari.page.openPauseAfter
import com.vinijnq.diari.settings.ModelsScreen
import com.vinijnq.diari.settings.Settings
import com.vinijnq.diari.settings.SettingsScreen
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.SheetStage
import com.vinijnq.diari.ui.glass.diariGlassSource
import com.vinijnq.diari.ui.glass.rememberDiariGlassBackdrop
import com.vinijnq.diari.voice.AndroidDictation
import com.vinijnq.diari.voice.DictationEngine
import com.vinijnq.diari.voice.DictationSheet
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Place { Pages, Days, People, Person, Settings, Models }

/**
 * The app's root. It opens on today's page, ready to write.
 *
 * Older days are the pages to the left. Tapping the date steps back and shows all of them in a list.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DiariApp(
    diary: Diary,
    questions: Questions,
    settings: Settings,
    onDelete: (LocalDate) -> Boolean,
    moreSettings: @Composable () -> Unit = {},
    dictationEngine: DictationEngine? = null,
) {
    var place by rememberSaveable { mutableStateOf(Place.Pages) }
    val today = diary.openDate
    val days = remember(diary.pastDays, today) { diary.pastDays + today }
    val pager = rememberPagerState(initialPage = days.lastIndex) { days.size }
    var dictating by remember { mutableStateOf<LocalDate?>(null) }
    val canDictate = place == Place.Pages && pager.settledPage == days.lastIndex && !diary.isFinished
    val writing = remember { WritingState().apply { if (!diary.isFinished) write() } }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    // The day whose number travels between its page and the list.
    var traveling by remember { mutableStateOf(today) }
    val search = rememberTextFieldState()
    // The days as a list or as a calendar, the way he left them.
    var calendar by rememberSaveable { mutableStateOf(false) }
    // The day opened from the search, and where in it the words are.
    var found by remember { mutableStateOf<Pair<LocalDate, IntRange>?>(null) }
    // What he is reading again at random, the days that already came up, and whether he is choosing it now.
    var reread by remember { mutableStateOf<Reread?>(null) }
    val cameUp = remember { mutableSetOf<LocalDate>() }
    var choosing by remember { mutableStateOf(false) }
    // One of the names of the person whose days are on the screen.
    var person by rememberSaveable { mutableStateOf("") }
    // The pin whose sheet is up.
    var pinned by remember { mutableStateOf<Pin?>(null) }
    // Where the way back from the settings leads.
    var beforeSettings by rememberSaveable { mutableStateOf(Place.Days) }
    val openSettings = {
        writing.rest()
        beforeSettings = place
        place = Place.Settings
    }

    fun openDays() {
        traveling = days[pager.currentPage]
        writing.rest()
        found = null
        reread = null
        search.clearText()
        place = Place.Days
    }

    fun openDay(date: LocalDate) {
        traveling = date
        scope.launch { pager.scrollToPage(days.indexOf(date)) }
        place = Place.Pages
    }

    /** Opens a day where these words are, or from the top when they are not in its text. */
    fun openWords(date: LocalDate, words: String) {
        found = diary.read(date)?.text?.let { findQuote(it, words) }?.let { date to it }
        if (date in days) openDay(date)
    }

    fun openAgain(which: Reread) {
        val day = which.pick(diary.pastDays, today, cameUp) ?: return
        cameUp += day
        reread = which
        found = null
        openDay(day)
    }

    KeepUpWithTheDay(diary, questions, writing) { place == Place.Pages && pager.settledPage == days.lastIndex }

    LaunchedEffect(canDictate, today) {
        if (!canDictate || dictating != today) dictating = null
    }
    LaunchedEffect(today) {
        if (pager.currentPage != days.lastIndex) pager.animateScrollToPage(days.lastIndex)
    }
    LaunchedEffect(pager, days) {
        // Turning to another day puts the keyboard away.
        snapshotFlow { pager.targetPage }.collect { if (it != days.lastIndex) writing.rest() }
    }
    BackHandler(place == Place.Pages && pager.currentPage != days.lastIndex) {
        scope.launch { pager.animateScrollToPage(days.lastIndex) }
    }
    BackHandler(place != Place.Pages) {
        place = when (place) {
            Place.Models -> Place.Settings
            Place.Settings -> beforeSettings
            Place.Person -> Place.People
            Place.People -> Place.Days
            else -> Place.Pages
        }
    }

    SheetStage {
        SharedTransitionLayout(Modifier.fillMaxSize().background(DiariTheme.colors.background)) {
            AnimatedContent(
                targetState = place,
                transitionSpec = {
                    fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                        fadeOut(spring(stiffness = Spring.StiffnessMedium))
                },
                label = "place",
            ) { shown ->
                val travel = rememberTravel(this@SharedTransitionLayout, this@AnimatedContent)
                when (shown) {
                    Place.Pages -> Box(Modifier.fillMaxSize()) {
                        val backdrop = rememberDiariGlassBackdrop()
                        HorizontalPager(
                            pager,
                            Modifier.diariGlassSource(backdrop).background(DiariTheme.colors.background),
                            key = { days[it].toEpochDay() },
                        ) { index ->
                            val date = days[index]
                            val passage = found?.takeIf { it.first == date }?.second
                            val header = @Composable {
                                DayHeader(
                                    date = date,
                                    today = today,
                                    onOpenDays = ::openDays,
                                    numberModifier = travel.number(date, date == traveling),
                                    weekdayModifier = travel.weekday(date, date == traveling),
                                )
                            }
                            if (date == today) {
                                OpenDayPage(
                                    diary, questions, writing, rememberScrollState(), openSettings, { writing.rest(); pinned = it }, header,
                                    onFinish = { finishDay(diary, questions, writing) }, passage = passage,
                                )
                            } else {
                                val page = remember(date) { diary.read(date) }
                                if (page != null) {
                                    PastDayPage(page, today, questions, rememberScrollState(), { pinned = it }, header, passage)
                                }
                            }
                        }
                        val onToday = pager.targetPage == days.lastIndex
                        PageBar(
                            backdrop,
                            onDays = ::openDays,
                            onDictate = if (onToday && !diary.isFinished) ({ writing.rest(); dictating = today }) else null,
                            onFinish = if (onToday && !diary.isFinished && !diary.isBlank) {
                                { finishDay(diary, questions, writing) }
                            } else null,
                            onToday = if (onToday) null else ({
                                found = null
                                scope.launch { pager.animateScrollToPage(days.lastIndex) }
                            }),
                            onAnother = reread?.takeIf { !onToday && it.daysIn(diary.pastDays, today).size > 1 }?.let { { openAgain(it) } },
                        )
                    }

                    Place.Days -> DaysScreen(
                        days = days,
                        today = today,
                        read = diary::read,
                        list = list,
                        travel = travel,
                        traveling = traveling,
                        onDay = ::openDay,
                        search = search,
                        onPassage = { date, words ->
                            found = date to words
                            openDay(date)
                        },
                        onDelete = { date ->
                            // The page behind the list stays the same one, or is today's if it was this one.
                            val behind = days.getOrNull(pager.currentPage)?.takeIf { it != date } ?: today
                            onDelete(date).also { gone ->
                                if (gone && date != today) {
                                    if (traveling == date) traveling = today
                                    scope.launch { pager.scrollToPage((diary.pastDays + today).indexOf(behind)) }
                                }
                            }
                        },
                        onSettings = openSettings,
                        onBack = { place = Place.Pages },
                        calendar = calendar,
                        onCalendar = { calendar = it },
                        pins = questions.pins.open,
                        onPin = { pinned = it },
                        onPeople = { place = Place.People },
                        onReread = { choosing = true },
                    )

                    Place.People -> PeopleScreen(
                        questions, today,
                        onPerson = { person = it.keys.first(); place = Place.Person },
                        onBack = { place = Place.Days },
                    )

                    Place.Person -> PersonScreen(
                        questions, person, today, onMoment = { openWords(it.date, it.words) },
                        onBack = { place = Place.People },
                    )

                    Place.Settings -> SettingsScreen(
                        settings, onModels = { place = Place.Models }, more = moreSettings,
                        onBack = { place = beforeSettings },
                    )

                    Place.Models -> ModelsScreen(
                        settings, onChosen = { place = Place.Settings }, onBack = { place = Place.Settings },
                    )
                }
            }
        }
        pinned?.let { pin ->
            PinSheet(questions.pins, pin, today, onDismiss = { pinned = null }) { date, words ->
                pinned = null
                openWords(date, words)
            }
        }
        if (choosing) RereadSheet(diary.pastDays, today, onDismiss = { choosing = false }) {
            choosing = false
            cameUp.clear()
            openAgain(it)
        }
        if (dictating == today && canDictate) {
            val context = LocalContext.current.applicationContext
            val voice = dictationEngine ?: remember(context) { AndroidDictation(context) }
            DictationSheet(
                engine = voice,
                onDismiss = { dictating = null },
                onInsert = { text ->
                    diary.openDate == today && !diary.isFinished && writing.appendDictation(text)
                },
            )
        }
    }
}

/** Notices the turn of the day and the return after a pause, for as long as the app is on the screen. */
@Composable
private fun KeepUpWithTheDay(diary: Diary, questions: Questions, writing: WritingState, isOnToday: () -> Boolean) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(diary, owner) {
        var day: LocalDate = diary.open.date
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                diary.refresh()
                if (diary.open.date != day) {
                    day = diary.open.date
                    writing.write()
                } else {
                    writing.openPauseAfter(diary)
                    if (isOnToday() && writing.isWriting) writing.write()
                }
                questions.resume()
                // Until it leaves the screen, only the day can change.
                while (diary.open.date == day) {
                    delay(20_000)
                    diary.refresh()
                }
            }
        }
    }
}
