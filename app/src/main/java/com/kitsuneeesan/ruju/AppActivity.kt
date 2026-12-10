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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

/** The app proper (the launcher entry); the widgets' settings live in MainActivity / QuranStyleActivity. */
class AppActivity : ComponentActivity() {
    /** A verse to open (surah, ayah), asked for by the Quran widget. */
    private val request = mutableStateOf<Pair<Int, Int>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { AppTheme { Surface { AppRoot(request) } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.hasExtra("surah")) request.value = intent.getIntExtra("surah", 1) to intent.getIntExtra("ayah", 1)
    }
}

/** Home, Quran and Learn tabs; the reader and the Imsakiyah table open over them (Back returns). */
@Composable
private fun AppRoot(request: androidx.compose.runtime.MutableState<Pair<Int, Int>?>) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var imsakiyah by rememberSaveable { mutableStateOf(false) }
    var qibla by rememberSaveable { mutableStateOf(false) }
    var islamic by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(request.value) {
        request.value?.let { tab = 1; imsakiyah = false; qibla = false; islamic = false; reading = it; request.value = null }
    }
    Scaffold(bottomBar = {
        if (reading == null && !imsakiyah && !qibla && !islamic) NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(painterResource(R.drawable.ic_mosque), null, Modifier.size(24.dp)) }, label = { Text(stringResource(R.string.nav_home)) })
            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(painterResource(R.drawable.ic_quran), null) }, label = { Text(stringResource(R.string.nav_quran)) })
            NavigationBarItem(tab == 2, { tab = 2 }, { Icon(painterResource(R.drawable.ic_lantern), null) }, label = { Text(stringResource(R.string.nav_learn)) })
        }
    }) { inner ->
        androidx.compose.foundation.layout.Box(Modifier.padding(inner)) {
            val open = reading
            when {
                imsakiyah -> ImsakiyahScreen { imsakiyah = false }
                qibla -> QiblaScreen { qibla = false }
                islamic -> IslamicDaysScreen { islamic = false }
                open != null -> ReaderScreen(open.first, open.second) { reading = null }
                tab == 0 -> HomeScreen(onVerse = { s, a -> tab = 1; reading = s to a }, onImsakiyah = { imsakiyah = true }, onQibla = { qibla = true }, onIslamicDays = { islamic = true })
                tab == 1 -> QuranScreen { s, a -> reading = s to a }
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
