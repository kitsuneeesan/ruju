package com.kitsuneeesan.ruju

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The share card for one verse ("surah" and "ayah"), straight over the home screen: the share button of the Quran widgets. */
class ShareVerseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val surah = intent.getIntExtra("surah", 1)
        val ayah = intent.getIntExtra("ayah", 1)
        lifecycleScope.launch {
            val ayat = withContext(Dispatchers.IO) { runCatching { Quran.surah(this@ShareVerseActivity, surah).getJSONArray("ayat") }.getOrNull() }
            if (ayat == null) {
                Toast.makeText(this@ShareVerseActivity, R.string.quran_offline, Toast.LENGTH_SHORT).show()
                finish()
            } else setContent {
                AppTheme(isSystemInDarkTheme()) {
                    ShareVerseDialog(Surahs.all(this@ShareVerseActivity)[surah - 1].latin, surah, ayah, ayat, Quran.lang(this@ShareVerseActivity), onDismiss = ::finish)
                }
            }
        }
    }
}
