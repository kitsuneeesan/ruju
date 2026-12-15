package com.kitsuneeesan.ruju

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlin.concurrent.thread

/** The app proper (the launcher entry); the widgets' settings live in MainActivity / QuranStyleActivity. */
class AppActivity : ComponentActivity() {
    /** A verse to open (surah, ayah), asked for by the Quran widget. */
    private val request = mutableStateOf<Pair<Int, Int>?>(null)
    /** The fasting record to open (0 = no, 1 = the record, 2 = the recap), asked for from Settings or a reminder. */
    private val puasaRequest = mutableIntStateOf(0)
    /** The full murottal player, asked for by its notification. */
    private val playerRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Murottal.restore(this)  // the queue as it was left, paused
        handle(intent)
        setContent { AppTheme { Surface { AppRoot(request, puasaRequest, playerRequest) } } }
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
        if (intent.getBooleanExtra("puasa", false)) puasaRequest.intValue = 1
        if (intent.getBooleanExtra("murottal", false)) playerRequest.value = true
    }
}

/** Home, Quran and Learn tabs; the reader and the Imsakiyah table open over them (Back returns). */
@Composable
private fun AppRoot(
    request: androidx.compose.runtime.MutableState<Pair<Int, Int>?>,
    puasaRequest: androidx.compose.runtime.MutableIntState,
    playerRequest: androidx.compose.runtime.MutableState<Boolean>,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var imsakiyah by rememberSaveable { mutableStateOf(false) }
    var qibla by rememberSaveable { mutableStateOf(false) }
    var islamic by rememberSaveable { mutableStateOf(false) }
    // The fasting record over the tabs: 0 closed, 1 the record, 2 its recap.
    var puasa by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(request.value) {
        request.value?.let { tab = 1; imsakiyah = false; qibla = false; islamic = false; puasa = 0; reading = it; request.value = null }
    }
    // The murottal: the full player, its queue and its settings open over everything; the mini player sits above the tabs.
    var player by rememberSaveable { mutableStateOf(false) }
    var queue by rememberSaveable { mutableStateOf(false) }
    var playerSettings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(playerRequest.value) {
        if (playerRequest.value) { if (Murottal.queue.isNotEmpty()) player = true; playerRequest.value = false }
    }
    LaunchedEffect(puasaRequest.intValue) {
        if (puasaRequest.intValue > 0) { reading = null; imsakiyah = false; qibla = false; islamic = false; puasa = puasaRequest.intValue; puasaRequest.intValue = 0 }
    }
    Scaffold(bottomBar = {
        if (reading == null && !imsakiyah && !qibla && !islamic && puasa == 0 && !player && !queue && !playerSettings) Column {
            if (Murottal.queue.isNotEmpty()) MiniPlayer { player = true }
            NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(painterResource(R.drawable.ic_mosque), null, Modifier.size(24.dp)) }, label = { Text(stringResource(R.string.nav_home)) })
            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(painterResource(R.drawable.ic_quran), null) }, label = { Text(stringResource(R.string.nav_quran)) })
            NavigationBarItem(tab == 2, { tab = 2 }, { Icon(painterResource(R.drawable.ic_lantern), null) }, label = { Text(stringResource(R.string.nav_learn)) })
            }
        }
    }) { inner ->
        androidx.compose.foundation.layout.Box(Modifier.padding(inner)) {
            val open = reading
            when {
                imsakiyah -> ImsakiyahScreen { imsakiyah = false }
                qibla -> QiblaScreen { qibla = false }
                islamic -> IslamicDaysScreen { islamic = false }
                playerSettings -> MurottalSettingsScreen { playerSettings = false }
                queue -> MurottalQueueScreen(onBack = { queue = false }, onSettings = { playerSettings = true })
                player -> MurottalScreen(onClose = { player = false }, onQueue = { queue = true })
                puasa > 0 -> PuasaScreen(startRecap = puasa == 2) { puasa = 0 }
                open != null -> ReaderScreen(open.first, open.second) { reading = null }
                tab == 0 -> HomeScreen(onVerse = { s, a -> tab = 1; reading = s to a }, onImsakiyah = { imsakiyah = true }, onQibla = { qibla = true }, onIslamicDays = { islamic = true }, onPuasa = { recap -> puasa = if (recap) 2 else 1 })
                tab == 1 -> QuranScreen(onOpen = { s, a -> reading = s to a }, onPlayer = { player = true })
                else -> LearnScreen()
            }
        }
    }
}

/** Material You colours on Android 12+, otherwise the widgets' green. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFA8E6B4), onPrimary = Color(0xFF0B2615))
        else -> lightColorScheme(primary = Color(0xFF2F6B45))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
