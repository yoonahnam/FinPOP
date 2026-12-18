package com.finpop.app.data.user

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val nickname: String,
    @SerialName("total_points") val totalPoints: Int,
    @SerialName("user_level") val userLevel: Int,
    @SerialName("wallet_gold") val walletGold: Int,
    @SerialName("selected_character_id") val selectedCharacterId: String? = null,
)

@Serializable
data class OwnedCharacter(
    @SerialName("character_id") val id: String,
    @SerialName("character_level") val level: Int,
)

object UserRepository {

    suspend fun updateNickname(userId: String, nickname: String): UserProfile {
        val client = SupabaseProvider.client
        check(client.auth.currentUserOrNull()?.id == userId)
        return client.from("users").update({ set("nickname", nickname) }) {
            filter { eq("id", userId) }
            select(Columns.list("id", "nickname", "total_points", "user_level", "wallet_gold", "selected_character_id"))
        }.decodeSingle<UserProfile>()
    }

    suspend fun getOwnedCharacters(userId: String): List<OwnedCharacter> =
        SupabaseProvider.client.from("user_characters")
            .select(Columns.list("character_id", "character_level")) {
                filter { eq("user_id", userId) }
            }
            .decodeList<OwnedCharacter>()

    /** 로그인한 내 정보를 users 테이블에서 가져온다. */
    suspend fun getMyProfile(): UserProfile {
        val uid = SupabaseProvider.client.auth.currentUserOrNull()?.id
            ?: error("로그인이 필요합니다")
        return SupabaseProvider.client.from("users")
            .select(Columns.list("id", "nickname", "total_points", "user_level", "wallet_gold", "selected_character_id")) {
                filter { eq("id", uid) }
            }
            .decodeSingle<UserProfile>()
    }
}
