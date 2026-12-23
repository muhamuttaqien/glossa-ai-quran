package com.muttaqien.quranreader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A separate window keeps the ayah sheet intact and gives the cards the actual activity bounds.
class GrammarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val word = IntentCompat.getSerializableExtra(intent, WORD, MorphologyWord::class.java)
        val title = intent.getStringExtra(TITLE)
        val glossary = intent.getBooleanExtra(GLOSSARY, false)
        if (!glossary && (word == null || title == null)) {
            finish()
            return
        }
        val settings = AppPreferences(applicationContext)
        val night = settings.theme == ReadingTheme.Dark
        val bars = if (night) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            AppTheme(settings.theme, settings.language) {
                val terms by produceState(word?.terms) {
                    if (glossary) value = withContext(Dispatchers.IO) {
                        Morphology { assets.open(it) }.allTerms()
                    }
                }
                GrammarPage(
                    title ?: LocalUi.current(R.string.full_glossary), word, terms, night,
                    onBack = { finish() }
                )
            }
        }
    }

    companion object {
        private const val GLOSSARY = "glossary"
        fun glossaryIntent(context: Context) =
            Intent(context, GrammarActivity::class.java).putExtra(GLOSSARY, true)

        private const val TITLE = "title"
        private const val WORD = "word"

        fun intent(context: Context, title: String, word: MorphologyWord) =
            Intent(context, GrammarActivity::class.java)
                .putExtra(TITLE, title)
                .putExtra(WORD, word)

    }
}
