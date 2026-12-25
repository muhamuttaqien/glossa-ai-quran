package com.muttaqien.glossaquran

import android.app.Activity
import android.content.Context

internal interface GlossaAccount {
    val email: String?
    fun observe(onChange: (String?) -> Unit): () -> Unit
    suspend fun signIn(activity: Activity)
    suspend fun signOut(context: Context)
}
