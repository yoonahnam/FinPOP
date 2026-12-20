package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import java.time.Instant
import kotlin.math.ceil

data class GoldenKeyCandidateUi(val serverTileId: Int, val boardTileId: Int, val price: Int, val ownerPlayerId: String)

/** 팝업 구현과 분리된 표시 계약입니다. 서버 칸 ID를 선택 콜백으로 전달합니다. */
data class GameGoldenKeyUiState(
    val pending: ServerGoldenEvent?, val result: ServerGoldenEventResult?,
    val candidates: List<GoldenKeyCandidateUi>, val secondsRemaining: Int?,
    val busy: Boolean, val canSelect: Boolean, val canConfirm: Boolean,
)

data class GameGoldenKeyActions(val chooseServerTile: (Int) -> Unit, val confirmResult: () -> Unit)

fun GameSessionUi.goldenKeyUiState(nowMillis: Long = System.currentTimeMillis()): GameGoldenKeyUiState? {
    val current = game ?: return null
    if (rolling || animatedPosition != null || recovering || current.status != "ACTIVE") return null
    val pending = current.pendingEvent
    val result = current.lastEventResult?.takeUnless { it.eventInstanceId == acknowledgedGoldenEvent }
    if (pending == null && result == null) return null
    val seconds = pending?.let {
        ceil((Instant.parse(it.deadlineAt).toEpochMilli() - nowMillis - clockOffsetMillis).coerceAtLeast(0) / 1000.0)
            .toInt().coerceAtMost(30)
    }
    val available = !busy && foreground && error == null && this.pending == null
    return GameGoldenKeyUiState(pending,result,pending?.candidateTiles.orEmpty().map {
        GoldenKeyCandidateUi(it.tileId,toBoardTileId(it.tileId),it.price,it.ownerPlayerId)
    },seconds,busy,
        available && pending?.playerId == "P1" && current.phase == "EVENT_PENDING" && (seconds ?: 0) > 0,
        available && result != null && current.phase == "TURN_REVIEW")
}
