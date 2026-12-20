package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.ServerGameResult

/** 추후 팀원 결과 화면에 전달할 서버 확정 결과입니다. */
data class GameResultUiState(val result: ServerGameResult?, val canStartNewGame: Boolean)

fun GameSessionUi.gameResultUiState(): GameResultUiState? {
    val current = game ?: return null
    if (current.status != "FINISHED" || current.phase != "FINISHED" || rolling || animatedPosition != null || recovering) return null
    return GameResultUiState(current.result, !busy && foreground && pending == null && error == null)
}
