package com.finpop.app.data.user

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

@Serializable
private data class SavedProfile(
    val id: String,
    val nickname: String,
    @SerialName("total_points") val totalPoints: Int,
    @SerialName("user_level") val userLevel: Int,
    @SerialName("wallet_gold") val walletGold: Int,
    @SerialName("selected_character_id") val selectedCharacterId: String? = null,
    val avatar: String,
)

@Serializable
private data class AvatarRow(val avatar: String)

object UserRepository {

    /**
     * 닉네임·프로필 이미지 변경 (서버 함수 finpop_update_profile).
     * 서버가 본인 행의 nickname, avatar 만 바꾸고 2~8자·이미지 형식을 검증한다.
     * @return 변경된 프로필과 저장된 avatar 값
     */
    suspend fun updateProfile(nickname: String, avatar: String): Pair<UserProfile, String> {
        val saved = SupabaseProvider.client.postgrest.rpc("finpop_update_profile", buildJsonObject {
            put("p_nickname", nickname)
            put("p_avatar", avatar)
        }).decodeAs<SavedProfile>()
        return UserProfile(
            id = saved.id, nickname = saved.nickname, totalPoints = saved.totalPoints, userLevel = saved.userLevel,
            walletGold = saved.walletGold, selectedCharacterId = saved.selectedCharacterId,
        ) to saved.avatar
    }

    /** 서버에 저장된 내 프로필 이미지. ("CHEESE" 등 기본 팝콘 이름 또는 "photo:..." 사진) */
    suspend fun getMyAvatar(): String =
        SupabaseProvider.client.postgrest.rpc("finpop_my_avatar").decodeAs<AvatarRow>().avatar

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
