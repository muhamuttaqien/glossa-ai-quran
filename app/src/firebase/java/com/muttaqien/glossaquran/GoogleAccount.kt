package com.muttaqien.glossaquran

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

internal fun googleAccount(context: Context): GlossaAccount? = FirebaseAccount(
    FirebaseAuth.getInstance(), context.getString(R.string.glossa_api_url).takeUnless { it == "disabled" }
)

private class FirebaseAccount(
    private val auth: FirebaseAuth, override val endpoint: String?
) : GlossaAccount {
    override val signInLogo = com.google.android.gms.base.R.drawable.googleg_standard_color_18
    override val user get() = auth.currentUser?.let { GlossaUser(it.uid, it.email.orEmpty()) }

    override suspend fun idToken(uid: String): String {
        val session = auth.currentUser?.takeIf { it.uid == uid }
            ?: throw LunaFailure(UiMessage(R.string.glossa_login))
        val token = session.getIdToken(false).await().token
        if (token.isNullOrBlank() || auth.currentUser?.uid != uid) {
            throw LunaFailure(UiMessage(R.string.glossa_login))
        }
        return token
    }

    override fun observe(onChange: (GlossaUser?) -> Unit): () -> Unit {
        val listener = FirebaseAuth.AuthStateListener { onChange(user) }
        auth.addAuthStateListener(listener)
        return { auth.removeAuthStateListener(listener) }
    }

    override suspend fun signIn(activity: Activity) {
        val option = GetSignInWithGoogleOption.Builder(
            activity.getString(R.string.default_web_client_id)
        ).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (_: GetCredentialCancellationException) {
            return
        }
        check(credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        // Only Firebase receives the Google credential. Server access is a separate decision.
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }

    override suspend fun signOut(context: Context) {
        auth.signOut()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
