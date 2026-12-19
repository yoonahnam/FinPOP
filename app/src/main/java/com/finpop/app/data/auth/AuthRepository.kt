package com.finpop.app.data.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.finpop.app.BuildConfig
import com.finpop.app.core.network.SupabaseProvider
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Older sessions can still have the original sign-in timestamp.
internal fun isInitialLogin(created: Long, login: Long, now: Long): Boolean =
    login - created in -5_000L..5_000L && now - created in -60_000L..600_000L

internal fun needsRules(seen: Boolean?, guest: Boolean, initialLogin: Boolean): Boolean =
    when (seen) {
        true -> false
        false -> true
        null -> guest || initialLogin
    }

object AuthRepository {
    private const val RULES_SEEN = "finpop_rules_seen"

    @OptIn(kotlin.time.ExperimentalTime::class)
    fun pendingRulesUserId(): String? {
        val user = SupabaseProvider.client.auth.currentUserOrNull() ?: return null
        val seen = when (user.userMetadata?.get(RULES_SEEN)) {
            JsonPrimitive(true) -> true
            JsonPrimitive(false) -> false
            else -> null
        }
        // Older anonymous sessions predate the explicit flag. Google accounts have an email.
        val guest = user.email.isNullOrBlank() && user.phone.isNullOrBlank()
        val created = user.createdAt?.toEpochMilliseconds()
        val login = user.lastSignInAt?.toEpochMilliseconds()
        val initial = created != null && login != null && isInitialLogin(created, login, System.currentTimeMillis())
        return user.id.takeIf { needsRules(seen, guest, initial) }
    }

    suspend fun markRulesSeen(userId: String) {
        val auth = SupabaseProvider.client.auth
        if (auth.currentUserOrNull()?.id != userId) return
        auth.updateUser { data { put(RULES_SEEN, true) } }
    }

    /** 구글 계정 선택 → Supabase 로그인. 실패하면 예외를 던진다. */
    suspend fun signInWithGoogle(activityContext: Context) {
        // 1. 일회용 번호(nonce): 원본은 Supabase에, 해시값은 구글에 보낸다
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }

        // 2. 구글 계정 선택 창 띄우기 ("Google로 로그인" 버튼을 눌렀을 때 쓰는 방식)
        val googleOption = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val result = CredentialManager.create(activityContext)
            .getCredential(activityContext, request)

        // 3. 구글이 준 확인증(ID 토큰)을 Supabase에 넘겨 로그인
        val googleCredential = GoogleIdTokenCredential.createFrom(result.credential.data)
        SupabaseProvider.client.auth.signInWith(IDToken) {
            idToken = googleCredential.idToken
            provider = Google
            nonce = rawNonce
        }
    }

    /** 게스트로 시작: Supabase 익명 로그인. 이미 로그인돼 있으면 그 계정을 그대로 쓴다. */
    suspend fun signInAsGuest() {
        val auth = SupabaseProvider.client.auth
        auth.awaitInitialization()
        if (auth.currentSessionOrNull() == null) {
            auth.signInAnonymously(data = buildJsonObject { put(RULES_SEEN, false) })
        }
    }

    suspend fun hasSession(): Boolean {
        val auth = SupabaseProvider.client.auth
        auth.awaitInitialization()
        return auth.currentSessionOrNull() != null
    }

    suspend fun signOut(context: Context) {
        SupabaseProvider.client.auth.signOut()
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
