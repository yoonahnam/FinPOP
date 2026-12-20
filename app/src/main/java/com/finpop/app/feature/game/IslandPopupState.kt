package com.finpop.app.feature.game

/** 도착 확인은 현재 차례 종료, 다음 휴식 차례는 이동 없이 턴 소비로 구분합니다. */
internal enum class IslandPopupStage { Arrival, Rest }

internal fun GameSessionUi.islandPopupStage(playerId: String = "P1"): IslandPopupStage? {
    val current = game ?: return null
    if (current.status != "ACTIVE" || current.currentPlayerId != playerId ||
        current.currentTurnId == null || rolling || animatedPosition != null || recovering ||
        initiativeResult != null || current.pendingEvent != null) return null
    val player = current.player(playerId)
    if (player.position != 7) return null
    return when {
        playerId == "P1" && current.phase == "TURN_READY" && player.islandWaitTurns > 0 -> IslandPopupStage.Rest
        current.phase == "TURN_REVIEW" && current.lastQuizResult == null && current.lastEventResult == null -> IslandPopupStage.Arrival
        else -> null
    }
}
