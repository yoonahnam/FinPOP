package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.ServerGame
import java.time.Instant
import kotlin.math.ceil

internal fun toBoardTileId(serverId: Int): Int {
    require(serverId in 0..13)
    return (serverId + 7) % 14
}

/** 서버 마감 시각을 기준으로 표시하며 최종 시간 초과 판정은 서버에 맡깁니다. */
internal fun quizSecondsRemaining(deadline: String, clockOffsetMillis: Long, nowMillis: Long): Int =
    ceil((Instant.parse(deadline).toEpochMilli() - nowMillis - clockOffsetMillis)
        .coerceAtLeast(0) / 1000.0).toInt().coerceAtMost(20)

internal fun ServerGame.toFinalBoardState(ui: GameSessionUi): GameBoardUiState {
    val p1 = player("P1")
    val p2 = player("P2")
    fun position(id: String, actual: Int) = toBoardTileId(
        if (ui.roller == id) ui.animatedPosition ?: actual else actual)
    fun owns(id: String) = tiles.filter { it.ownerPlayerId == id }.map { toBoardTileId(it.tileId) }.toSet()
    return GameBoardUiState(
        playerGold = p1.gameGold, aiGold = p2.gameGold,
        playerCharacterId = p1.characterId,
        aiPurchasedTileId = ui.aiPurchasedTileId?.let(::toBoardTileId),
        playerTurnsRemaining = p1.remainingTurns, aiTurnsRemaining = p2.remainingTurns,
        currentPlayerId = if (currentPlayerId == "P2") GameBoardPlayerId.P2 else GameBoardPlayerId.P1,
        dicePlayerId = if (ui.roller == "P2") GameBoardPlayerId.P2 else GameBoardPlayerId.P1,
        diceValue = ui.dice, isRolling = ui.rolling,
        canRollDice = status == "ACTIVE" && phase == "TURN_READY" && currentPlayerId == "P1" &&
            p1.remainingTurns > 0 && p1.islandWaitTurns == 0 &&
            !ui.busy && ui.foreground && ui.initiativeResult == null && ui.pending == null && ui.error == null,
        playerPosition = position("P1", p1.position), aiPosition = position("P2", p2.position),
        playerOwnedTiles = owns("P1"), aiOwnedTiles = owns("P2"),
        pendingPurchases = ui.purchaseEvents.map { event ->
            TilePurchaseUiEvent(event.eventId, toBoardTileId(event.tileId),
                if (event.playerId == "P2") GameBoardPlayerId.P2 else GameBoardPlayerId.P1)
        },
    )
}

/** 잔액은 서버 상태를 사용하고 지급 문구만 구성합니다. */
internal fun abilityRewardText(events: List<com.finpop.app.data.game.remote.ServerAbilityReward>): String? =
    events.takeIf { it.isNotEmpty() }?.joinToString("\n") { event ->
        val name = when (event.abilityId) {
            "GOLDEN_POP" -> "치즈 이동 보너스"
            "SWEET_CORRECT" -> "카라멜 정답 보너스"
            "LAYERED_SAFETY" -> "어니언 방문 금액 보전"
            else -> "능력 보너스"
        }
        name + " +" + event.amount + "G"
    }

/** 자기 소유 일반 칸은 판정할 퀴즈·이벤트가 없을 때 확인 없이 차례를 마칩니다. */
internal fun ServerGame.isOwnTileArrival(): Boolean {
    if (status != "ACTIVE" || phase != "TURN_REVIEW" || currentPlayerId != "P1" || currentTurnId == null ||
        pendingQuiz != null || pendingPurchase != null || pendingEvent != null ||
        lastQuizResult != null || lastEventResult != null) return false
    val position = player("P1").position
    return position !in setOf(0, 3, 7, 10) && tiles.any { it.tileId == position && it.ownerPlayerId == "P1" }
}
