package com.finpop.app.data.character

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ManagedCharacter(
    val id: String, val name: String, val unlockLevel: Int, val level: Int? = null,
    val maxLevel: Int, val abilityName: String, val description: String, val limit: String,
    val currentAmount: Int? = null, val nextAmount: Int? = null, val upgradeCost: Int? = null,
)

@Serializable
data class CharacterAccount(
    val userId: String, val points: Int, val userLevel: Int, val gold: Int,
    val selectedId: String? = null, val characters: List<ManagedCharacter>,
)

/** 소유권·비용·레벨은 인증된 RPC가 검증하며 앱은 변경할 금액을 보내지 않습니다. */
object CharacterRepository {
    suspend fun load(): CharacterAccount = SupabaseProvider.client.postgrest
        .rpc("finpop_character_state").decodeAs<CharacterAccount>()

    suspend fun act(operation: String, id: String, level: Int, key: String): CharacterAccount =
        SupabaseProvider.client.postgrest.rpc("finpop_character_action", buildJsonObject {
            put("p_operation", operation)
            put("p_character_id", id)
            put("p_expected_level", level)
            put("p_request_id", key)
        }).decodeAs<CharacterAccount>()
}

/** 누적 포인트 구간은 결과 정산의 레벨 규칙과 일치시킵니다. */
internal data class CharacterProgress(val lower: Long, val upper: Long, val fraction: Float, val remaining: Long)
internal fun characterProgress(points: Int, level: Int): CharacterProgress {
    val lower = when { level <= 1 -> 0L; level == 2 -> 10L; else -> 50L + (level.toLong() - 3) * 50 }
    val upper = when { level <= 1 -> 10L; level == 2 -> 50L; else -> lower + 50 }
    return CharacterProgress(lower, upper, ((points.toLong() - lower).toFloat() / (upper - lower)).coerceIn(0f, 1f),
        (upper - points).coerceAtLeast(0))
}
