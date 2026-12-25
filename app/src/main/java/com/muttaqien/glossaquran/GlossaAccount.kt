package com.muttaqien.glossaquran

import android.app.Activity
import android.content.Context

internal data class GlossaUser(val uid: String, val email: String)

internal interface GlossaAccount {
    val endpoint: String?
    val user: GlossaUser?
    suspend fun idToken(uid: String): String
    fun observe(onChange: (GlossaUser?) -> Unit): () -> Unit
    suspend fun signIn(activity: Activity)
    suspend fun signOut(context: Context)
}
