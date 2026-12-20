package com.finpop.app.data.lobby

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class CharacterRow(
    val id: String,
    val name: String,
    @SerialName("unlock_user_level") val unlockUserLevel: Int,
    @SerialName("ability_name") val abilityName: String,
    @SerialName("ability_description") val abilityDescription: String,
)

@Serializable
private data class OwnedCharacterRow(
    @SerialName("character_id") val characterId: String,
    @SerialName("character_level") val characterLevel: Int,
)

@Serializable
data class ActiveGameSummary(
    val id: String,
    val status: String,
    val phase: String,
)

data class LobbyCharacter(
    val id: String,
    val name: String,
    val abilityName: String,
    val abilityDescription: String,
    val unlockUserLevel: Int,
    val characterLevel: Int?,
) {
    val unlocked: Boolean get() = characterLevel != null
}

object LobbyRepository {

    suspend fun characters(): List<LobbyCharacter> {
        val client = SupabaseProvider.client
        val all = client.from("characters")
            .select(Columns.list("id", "name", "unlock_user_level", "ability_name", "ability_description"))
            .decodeList<CharacterRow>()
        val owned = client.from("user_characters")
            .select(Columns.list("character_id", "character_level"))
            .decodeList<OwnedCharacterRow>()
            .associateBy { it.characterId }
        return all.sortedBy { it.unlockUserLevel }.map {
            LobbyCharacter(
                id = it.id,
                name = it.name,
                abilityName = it.abilityName,
                abilityDescription = it.abilityDescription,
                unlockUserLevel = it.unlockUserLevel,
                characterLevel = owned[it.id]?.characterLevel,
            )
        }
    }

    suspend fun activeGame(): ActiveGameSummary? =
        SupabaseProvider.client.from("game_sessions")
            .select(Columns.list("id", "status", "phase")) {
                filter { isIn("status", listOf("ACTIVE", "PAUSED")) }
                limit(1)
            }
            .decodeList<ActiveGameSummary>()
            .firstOrNull()
}
