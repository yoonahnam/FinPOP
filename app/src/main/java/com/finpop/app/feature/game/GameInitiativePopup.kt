package com.finpop.app.feature.game

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import com.finpop.app.data.game.remote.ServerInitiativeResult

/** 팀원 티켓 디자인에 서버 확정 선공 결과와 시작 콜백만 전달합니다. */
@Composable
internal fun GameInitiativePopup(result: ServerInitiativeResult?, seconds: Int, enabled: Boolean, onStart: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "선공 주사위")
    val progress by transition.animateFloat(0f, 1f,
        infiniteRepeatable(tween(700, easing = LinearEasing)), label = "굴림 연출")
    val preview = (progress * 6).toInt().coerceIn(0, 5) + 1
    val finalRoll = result?.rolls?.lastOrNull()
    TurnOrderTicket(
        playerDie = finalRoll?.playerDice ?: preview,
        aiDie = finalRoll?.aiDice ?: (preview % 6 + 1),
        rolling = result == null,
        winner = result?.let { if (it.firstPlayerId == "P1") GameBoardPlayerId.P1 else GameBoardPlayerId.P2 },
        tied = false,
        enabled = enabled,
        seconds = seconds,
        rerolls = (result?.rolls?.size ?: 1) - 1,
        onStart = onStart,
    )
}
