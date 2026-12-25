package com.kitsuneeesan.ruju

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.concurrent.thread

internal val LocalDockPadding = staticCompositionLocalOf { 0.dp }

/** The app proper (the launcher entry); the widgets' settings live in MainActivity / QuranStyleActivity. */
class AppActivity : ComponentActivity() {
    /** A verse to open (surah, ayah), asked for by the Quran widget. */
    private val request = mutableStateOf<Pair<Int, Int>?>(null)
    /** The fasting record to open (0 = no, 1 = the record, 2 = the recap), asked for from Settings or a reminder. */
    private val puasaRequest = mutableIntStateOf(0)
    /** A Ramadan day (epoch day) opened straight to the missed-fast picker from a notification action. */
    private val puasaMissedDay = mutableStateOf<Long?>(null)
    /** The full murottal player, asked for by its notification. */
    private val playerRequest = mutableStateOf(false)
    /** The reading target, asked for by its widget. */
    private val bacaRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Murottal.restore(this)  // the queue as it was left, paused
        Audio.restore(this)
        if (savedInstanceState == null) handle(intent)
        setContent { AppRoot(request, puasaRequest, puasaMissedDay, playerRequest, bacaRequest) }
        // Prayer reminders are on from the start: ask once to show notifications (Android 13+), and set the first one.
        val asked = getSharedPreferences("reminder", MODE_PRIVATE)
        if (Reminder.isOn(this) && !Adhan.canNotify(this) && !asked.getBoolean("asked", false)) {
            asked.edit().putBoolean("asked", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        thread { Reminder.scheduleNext(this); PuasaReminder.scheduleNext(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.hasExtra("surah")) request.value = intent.getIntExtra("surah", 1) to intent.getIntExtra("ayah", 1)
        if (intent.getBooleanExtra("puasa", false)) {
            puasaRequest.intValue = 1
            if (intent.hasExtra("puasa_missed_day")) {
                val epoch = intent.getLongExtra("puasa_missed_day", Long.MIN_VALUE)
                if (epoch != Long.MIN_VALUE) {
                    puasaMissedDay.value = epoch
                    PuasaReminder.cancelNotification(this, PuasaReminder.DAILY_ID)
                }
            }
        }
        if (intent.getBooleanExtra("murottal", false)) playerRequest.value = true
        if (intent.getBooleanExtra("baca", false)) bacaRequest.value = true
    }
}

/** Home, Quran and Learn tabs; the reader and the Imsakiyah table open over them (Back returns). */
@Composable
private fun AppRoot(
    request: androidx.compose.runtime.MutableState<Pair<Int, Int>?>,
    puasaRequest: androidx.compose.runtime.MutableIntState,
    puasaMissedDay: androidx.compose.runtime.MutableState<Long?>,
    playerRequest: androidx.compose.runtime.MutableState<Boolean>,
    bacaRequest: androidx.compose.runtime.MutableState<Boolean>,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var readingSurah by rememberSaveable { mutableIntStateOf(0) }
    var readingAyah by rememberSaveable { mutableIntStateOf(1) }
    var imsakiyah by rememberSaveable { mutableStateOf(false) }
    var qibla by rememberSaveable { mutableStateOf(false) }
    var islamic by rememberSaveable { mutableStateOf(false) }
    var puasa by rememberSaveable { mutableIntStateOf(0) }
    var zakat by rememberSaveable { mutableStateOf(false) }
    var baca by rememberSaveable { mutableStateOf(false) }
    // Inside a Learn part (a lesson, a quiz, a guide): those screens have no dock in the mockups.
    var learnDeep by rememberSaveable { mutableStateOf(false) }
    var space by remember { mutableStateOf(false) }  // the solar system of Learn to read is on screen
    LaunchedEffect(request.value) {
        request.value?.let { tab = 1; imsakiyah = false; qibla = false; islamic = false; zakat = false; baca = false; puasa = 0; readingSurah = it.first; readingAyah = it.second; request.value = null }
    }
    var player by rememberSaveable { mutableStateOf(false) }
    var queue by rememberSaveable { mutableStateOf(false) }
    var playerSettings by rememberSaveable { mutableStateOf(false) }
    var murottalLibrary by rememberSaveable { mutableStateOf(false) }
    var murottalPack by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(bacaRequest.value) {
        if (bacaRequest.value) { readingSurah = 0; imsakiyah = false; qibla = false; islamic = false; zakat = false; puasa = 0; player = false; baca = true; bacaRequest.value = false }
    }
    LaunchedEffect(playerRequest.value) {
        if (playerRequest.value) { if (Murottal.queue.isNotEmpty()) player = true; playerRequest.value = false }
    }
    LaunchedEffect(puasaRequest.intValue) {
        if (puasaRequest.intValue > 0) { readingSurah = 0; imsakiyah = false; qibla = false; islamic = false; zakat = false; baca = false; puasa = puasaRequest.intValue; puasaRequest.intValue = 0 }
    }

    // Whether the floating dock is visible (hidden when a full-screen overlay is open).
    val showDock = readingSurah == 0 && !imsakiyah && !qibla && !islamic && !zakat && !baca && puasa == 0 && !player && !queue && !playerSettings && !(tab == 2 && learnDeep)
    // Keep the screens clear of the floating dock and the system navigation area.
    val dockPad = if (showDock) if (Murottal.queue.isNotEmpty()) 148.dp else 80.dp else 0.dp
    val page = when {
        imsakiyah -> "imsakiyah"
        qibla -> "qibla"
        islamic -> "islamic"
        zakat -> "zakat"
        playerSettings -> "player-settings"
        queue -> "queue"
        player -> "player"
        puasa > 0 -> "puasa"
        readingSurah > 0 -> "reader"
        baca -> "baca"  // under the reader, so Back from a surah returns to the target
        else -> "tab-$tab"
    }

    val inSettings = page == "player-settings"
    val showStars = !inSettings && page != "reader"
    // The solar system is always night and fills the screen, whatever the device appearance; the system bars follow it.
    val dark = isSystemInDarkTheme() || space
    val window = (LocalContext.current as ComponentActivity).window
    LaunchedEffect(dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
    AppTheme(dark) { Surface { Box(Modifier.fillMaxSize().background(if (inSettings) androidx.compose.ui.res.colorResource(R.color.ui_bg) else MaterialTheme.colorScheme.background)) {
        if (showStars) StarField()
        // ---- Main content ----
        CompositionLocalProvider(LocalDockPadding provides dockPad) {
            AnimatedContent(
                targetState = page,
                modifier = Modifier.fillMaxSize().then(if (space) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
                transitionSpec = {
                    fadeIn(tween(320, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(200))
                },
                label = "page-transition",
            ) { target ->
                when (target) {
                    "imsakiyah" -> ImsakiyahScreen { imsakiyah = false }
                    "qibla" -> QiblaScreen { qibla = false }
                    "islamic" -> IslamicDaysScreen { islamic = false }
                    "zakat" -> ZakatScreen { zakat = false }
                    "baca" -> BacaScreen({ baca = false }) { s, a -> readingSurah = s; readingAyah = a }
                    "player-settings" -> MurottalSettingsScreen { playerSettings = false }
                    "queue" -> MurottalQueueScreen(onBack = { queue = false }, onSettings = { playerSettings = true })
                    "player" -> MurottalScreen(onClose = { player = false }, onQueue = { queue = true })
                    "puasa" -> PuasaScreen(
                        startRecap = puasa == 2,
                        missedDay = puasaMissedDay.value,
                        onMissedDayConsumed = { puasaMissedDay.value = null },
                    ) { puasa = 0 }
                    "reader" -> ReaderScreen(readingSurah.coerceIn(1, 114), readingAyah) { readingSurah = 0 }
                    "tab-0" -> HomeScreen(onVerse = { s, a -> tab = 1; readingSurah = s; readingAyah = a }, onImsakiyah = { imsakiyah = true }, onQibla = { qibla = true }, onIslamicDays = { islamic = true }, onZakat = { zakat = true }, onBaca = { baca = true }, onPuasa = { recap -> puasa = if (recap) 2 else 1 })
                    "tab-1" -> QuranScreen(
                        onOpen = { s, a -> readingSurah = s; readingAyah = a },
                        onPlayer = { player = true },
                        onSettings = { playerSettings = true },
                        library = murottalLibrary,
                        onLibrary = { murottalLibrary = it },
                        libraryPack = murottalPack,
                        onLibraryPack = { murottalPack = it },
                    )
                    else -> LearnScreen(onDeep = { learnDeep = it }, onSpace = { space = it })
                }
            }
        }

        // ---- Floating dock ----
        androidx.compose.animation.AnimatedVisibility(
            visible = showDock,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(320, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(180)),
        ) {
            Column(
                Modifier.navigationBarsPadding().padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = Murottal.queue.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(320, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(260, easing = FastOutSlowInEasing)),
                ) {
                    MiniPlayer { player = true }
                }
                FloatingDock(tab) { tab = it }
            }
        }
    } } }
}

/** Pill-shaped floating navigation dock with three tabs. */
@Composable
private fun FloatingDock(selected: Int, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val tabs = listOf(
        Triple(0, R.drawable.ic_mosque,  R.string.nav_home),
        Triple(1, R.drawable.ic_quran,   R.string.nav_quran),
        Triple(2, R.drawable.ic_lantern, R.string.nav_learn),
    )
    val dockShape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .shadow(16.dp, dockShape)
            .clip(dockShape)
            .background(c.surfaceContainer.copy(alpha = .96f))
            .border(1.dp, c.outline.copy(alpha = .55f), dockShape)
            .animateContentSize(tween(240))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tabs.forEach { (index, icon, label) ->
            val active = selected == index
            val itemShape = RoundedCornerShape(22.dp)
            val itemColor by animateColorAsState(
                if (active) c.primaryContainer else Color.Transparent,
                animationSpec = tween(220), label = "dock-tab-$index",
            )
            Row(
                Modifier
                    .animateContentSize(tween(240))
                    .clip(itemShape)
                    .background(itemColor)
                    .clickable { onSelect(index) }
                    .padding(horizontal = if (active) 18.dp else 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painterResource(icon), null,
                    Modifier.size(22.dp),
                    tint = if (active) c.onPrimaryContainer else c.onSurfaceVariant,
                )
                if (active) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onPrimaryContainer,
                    )
                }
            }
        }
    }
}
