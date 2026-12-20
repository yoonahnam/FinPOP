package com.finpop.app.data.quiz

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class QuizChoice(
    val id: Int,
    val text: String,
)

@Serializable
data class QuizCard(
    @SerialName("attempt_id") val attemptId: String,
    @SerialName("game_id") val gameId: String,
    @SerialName("tile_id") val tileId: Int,
    val topic: String,
    @SerialName("source_type") val sourceType: String,
    val stage: Int,
    val question: String,
    val choices: List<QuizChoice>,
    @SerialName("selected_choice_id") val selectedChoiceId: Int? = null,
    @SerialName("correct_choice_id") val correctChoiceId: Int,
    val resolution: String,
    val explanation: String,
    val sources: JsonElement? = null,
    @SerialName("resolved_at") val resolvedAt: String,
) {
    val isCorrect: Boolean get() = resolution == "CORRECT"
    val isTimeout: Boolean get() = resolution == "TIMEOUT"
}

object QuizCardRepository {

    suspend fun getMyCards(): List<QuizCard> =
        SupabaseProvider.client.postgrest
            .rpc("my_quiz_cards")
            .decodeList<QuizCard>()

    suspend fun getWrongCards(): List<QuizCard> = getMyCards().filterNot { it.isCorrect }

    suspend fun getCardsByTopic(topic: String): List<QuizCard> = getMyCards().filter { it.topic == topic }

    suspend fun getCard(attemptId: String): QuizCard? = getMyCards().firstOrNull { it.attemptId == attemptId }
}
