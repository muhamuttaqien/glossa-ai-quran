package com.muttaqien.quranreader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.core.content.IntentCompat

// A separate window keeps the ayah sheet intact and gives the cards the actual activity bounds.
class GrammarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val word = IntentCompat.getSerializableExtra(intent, WORD, MorphologyWord::class.java)
        val title = intent.getStringExtra(TITLE)
        if (word == null || title == null) {
            finish()
            return
        }
        val night = intent.getBooleanExtra(NIGHT, false)
        val bars = if (night) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            MaterialTheme(colorScheme = readerPalette(night)) {
                GrammarPage(title, word, night, onBack = { finish() })
            }
        }
    }

    companion object {
        private const val TITLE = "title"
        private const val WORD = "word"
        private const val NIGHT = "night"

        fun intent(context: Context, title: String, word: MorphologyWord, night: Boolean) =
            Intent(context, GrammarActivity::class.java)
                .putExtra(TITLE, title)
                .putExtra(WORD, word)
                .putExtra(NIGHT, night)
    }
}
