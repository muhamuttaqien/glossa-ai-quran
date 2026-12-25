package com.muttaqien.glossaquran

import androidx.annotation.StringRes

// Only personal providers have a key store, a direct client and a model price.
// Glossa stays local until the app has an authenticated service connection.
internal data class AiSelection(val personal: AiProvider?) {
    val id get() = personal?.id ?: "glossa"
    val label get() = personal?.label ?: "Glossa AI API"
    val name get() = personal?.let { "${it.company} API" } ?: label

    fun configured(saved: Set<AiProvider>) = personal != null && personal in saved

    fun canSave(draft: String, saved: Boolean) = when {
        personal == null -> draft.isEmpty()
        draft.isEmpty() -> saved
        else -> personal.acceptsKey(draft)
    }

    companion object {
        val Glossa = AiSelection(null)
        val choices = listOf(Glossa) + AiProvider.entries.map(::AiSelection)

        fun restore(id: String?, saved: Set<AiProvider>): AiSelection {
            // Before provider selection existed, OpenAI keys had no preference ID.
            if (id == null && AiProvider.OpenAI in saved) return AiSelection(AiProvider.OpenAI)
            return choices.firstOrNull { it.id == id } ?: Glossa
        }
    }
}

// These are weekly preview limits, never a locally inferred account balance.
internal enum class GlossaFeature(@StringRes val title: Int, val limit: Int, val route: String) {
    Chat(R.string.glossa_chat, 250, "chat"),
    Daily(R.string.daily_ayah, 50, "daily"),
    Search(R.string.glossa_search, 50, "search")
}
