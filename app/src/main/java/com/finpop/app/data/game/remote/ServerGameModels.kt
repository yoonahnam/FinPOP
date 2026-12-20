package com.finpop.app.data.game.remote

import kotlinx.serialization.Serializable

/** 원격 API 전용 모델입니다. 로컬 메모리 게임 모델과 별도로 관리합니다. */
@Serializable
data class ServerGame(
    val gameId: String,
    val phase: String,
    val stateVersion: Int,
    val status: String = "ACTIVE",
    val pausedAt: String? = null,
    val abandonedAt: String? = null,
    val remainingQuizMs: Int? = null,
    val quizStage: Int = 1,
    val abilityRulesVersion: String? = null,
    val abilityEvents: List<ServerAbilityReward> = emptyList(),
    val result: ServerGameResult? = null,
    val rewardGranted: Boolean = false,
    val completedCountIncremented: Boolean = false,
    val currentPlayerId: String? = null,
    val currentTurnId: String? = null,
    val players: List<ServerPlayer>,
    val tiles: List<ServerTile>,
    val pendingQuiz: ServerQuiz? = null,
    val pendingPurchase: ServerPurchase? = null,
    val lastQuizResult: ServerQuizResult? = null,
    val pendingEvent: ServerGoldenEvent? = null,
    val lastEventResult: ServerGoldenEventResult? = null,
) {
    fun player(id: String) = players.single { it.playerId == id }
}

@Serializable
data class ServerPlayer(
    val playerId: String,
    val gameGold: Int,
    val remainingTurns: Int,
    val position: Int,
    val islandWaitTurns: Int = 0,
    val characterId: String = "CHEESE",
    val characterLevel: Int = 1,
    val abilityState: ServerAbilityState = ServerAbilityState(),
)

@Serializable
data class ServerTile(val tileId: Int, val ownerPlayerId: String? = null)

@Serializable
data class ServerChoice(val id: Int, val text: String)

@Serializable
data class ServerQuiz(
    val attemptId: String,
    val tileId: Int,
    val question: String,
    val choices: List<ServerChoice>,
    val deadlineAt: String,
    val hint: String? = null,
    val stage: Int = 1,
)

@Serializable
data class ServerQuizResult(
    val attemptId: String,
    val playerId: String,
    val resolution: String,
    val question: String,
    val choices: List<ServerChoice>,
    val correctChoiceId: Int,
    val selectedChoiceId: Int? = null,
    val explanation: String,
    val payment: ServerVisitPayment? = null,
    val abilityEvents: List<ServerAbilityReward> = emptyList(),
)

@Serializable
data class ServerPurchase(val tileId: Int, val price: Int)

@Serializable
data class ServerPurchaseEvent(
    val eventId: String, val playerId: String, val tileId: Int, val action: String,
)

@Serializable
data class ServerInitiativeRoll(
    @kotlinx.serialization.SerialName("P1") val playerDice: Int,
    @kotlinx.serialization.SerialName("P2") val aiDice: Int,
)

@Serializable
data class ServerInitiativeResult(
    val gameId: String,
    val turnId: String,
    val rolls: List<ServerInitiativeRoll>,
    val firstPlayerId: String,
) {
    fun belongsTo(game: ServerGame): Boolean = game.gameId == gameId && game.currentTurnId == turnId &&
        game.phase == "TURN_READY" && game.currentPlayerId == firstPlayerId && game.status in setOf("ACTIVE", "PAUSED")
}

@Serializable
data class ServerStartReward(val playerId: String, val amount: Int)

data class ServerGameReply(
    val game: ServerGame,
    val diceValue: Int? = null,
    val movementPath: List<Int> = emptyList(),
    val purchaseEvent: ServerPurchaseEvent? = null,
    val serverTime: String? = null,
    val initiativeResult: ServerInitiativeResult? = null,
    val startReward: ServerStartReward? = null,
)

@Serializable
data class ServerGoldenCandidate(val tileId: Int, val price: Int, val ownerPlayerId: String)

@Serializable
data class ServerGoldenEvent(
    val eventInstanceId: String, val eventType: String, val playerId: String, val turnId: String,
    val sourceTileId: Int, val candidateTiles: List<ServerGoldenCandidate>, val deadlineAt: String,
    val remainingMs: Int? = null,
)

@Serializable
data class ServerGoldenEventResult(
    val eventInstanceId: String, val eventType: String, val playerId: String, val turnId: String,
    val sourceTileId: Int, val amount: Int, val positionBefore: Int, val positionAfter: Int,
    val selectionMode: String, val targetTileId: Int? = null,
    val previousOwnerPlayerId: String? = null, val ownerPlayerId: String? = null,
)

enum class GameOperation(val suffix: String) {
    EVENT_DECISION("/event-decisions"), EVENT_TIMEOUT("/event-timeouts"), AI_EVENT_DECISION("/ai/event-decisions"),
    PAUSE("/pause"), RESUME("/resume"), ABANDON("/abandon"),
    CREATE(""), GET(""), INITIATIVE("/initiative"), ROLL("/rolls"),
    ANSWER("/quiz-answers"), TIMEOUT("/quiz-timeouts"), PURCHASE("/purchases"),
    COMPLETE("/turn-completions"), SKIP_ISLAND("/island-skips"),
    AI_ROLL("/ai/rolls"), AI_ANSWER("/ai/quiz-answers"), AI_PURCHASE("/ai/purchases"),
    AI_COMPLETE("/ai/turn-completions"), AI_SKIP_ISLAND("/ai/island-skips"),
}

@Serializable
data class ServerAbilityState(val triggerCount: Int = 0)

@Serializable
data class ServerVisitPayment(val fromPlayerId: String, val toPlayerId: String, val amount: Int)

@Serializable
data class ServerAbilityReward(
    val eventId: String, val playerId: String, val characterId: String, val characterLevel: Int,
    val abilityId: String, val triggerKind: String, val triggerId: String, val amount: Int,
)

/** 서버가 한 번만 확정한 결과·보상입니다. 화면에서는 재계산하지 않습니다. */
@Serializable
data class ServerGameResult(
    val gameId: String, val status: String, val winnerPlayerId: String? = null,
    val myResult: String, val players: List<ServerResultPlayer>, val reward: ServerResultReward,
    val account: ServerResultAccount, val newlyUnlockedCharacters: List<String> = emptyList(),
    val finishedAt: String, val rewardRulesVersion: String,
)
@Serializable
data class ServerResultPlayer(val playerId: String, val gameGold: Long, val ownedTileValue: Long, val totalAssets: Long)
@Serializable
data class ServerResultReward(val pointsGranted: Int, val goldGranted: Long, val goldStatus: String)
@Serializable
data class ServerResultAccount(val totalPoints: Int, val userLevel: Int, val walletGold: Long,
    val completedGameCount: Int, val nextQuizStage: Int)
