package com.muttaqien.quranreader

import androidx.annotation.StringRes

// Keep errors language-neutral until display, including failures that arrive during a language change.
internal data class UiMessage(@StringRes val id: Int, val number: Int? = null)
