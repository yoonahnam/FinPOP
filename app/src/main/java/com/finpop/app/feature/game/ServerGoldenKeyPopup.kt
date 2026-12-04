package com.finpop.app.feature.game

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.finpop.app.feature.quiz.EventTicket
import com.finpop.app.feature.quiz.QuizButton
import com.finpop.app.feature.quiz.TerritorySeizurePopup

/** 서버 후보·결과를 팀원 티켓에 표시합니다. 잔액·소유권은 클라이언트에서 변경하지 않습니다. */
@Composable
internal fun ServerGoldenKeyPopup(state: GameGoldenKeyUiState, actions: GameGoldenKeyActions) {
    val pending = state.pending
    val result = state.result
    if (pending != null && pending.playerId == "P1" && state.candidates.isNotEmpty()) {
        key(pending.eventInstanceId) {
            TerritorySeizurePopup(
                territories = state.candidates.mapNotNull { candidate ->
                    quizTile(candidate.boardTileId)?.copy(price = candidate.price)
                },
                onSeize = { boardId ->
                    state.candidates.firstOrNull { it.boardTileId == boardId }?.let { actions.chooseServerTile(it.serverTileId) }
                },
                onClose = {},
                enabled = state.canSelect,
                returning = pending.eventType == "RETURN_TILE",
                seconds = state.secondsRemaining,
                allowClose = false,
            )
        }
        return
    }
    val type = pending?.eventType ?: result?.eventType
    val title = when (type) {
        "STEAL_TILE" -> "상대 칸 빼앗기"
        "RETURN_TILE" -> "내 칸 반납"
        "GAIN_200" -> "200G 지급"
        "GAIN_300" -> "300G 지급"
        "MOVE_ISLAND" -> "무인도로 이동"
        "MOVE_START" -> "출발로 이동"
        else -> "황금열쇠"
    }
    val confirm = { if (state.canConfirm) actions.confirmResult() }
    EventTicket(title = "황금열쇠", subtitle = "SPECIAL MARKET PASS NO. 704",
        stamp = "*GOLD-KEY-2026*", onClose = confirm, showClose = state.canConfirm) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(if ((pending?.playerId ?: result?.playerId) == "P2") "AI의 이벤트" else "나의 이벤트")
        if (pending != null) {
            Text("서버가 이벤트를 처리하고 있습니다.")
            state.secondsRemaining?.let { Text("남은 시간: ${it}초") }
        } else if (result != null) {
            when {
                result.selectionMode == "NO_TARGET" -> Text("대상 칸이 없어 변경 없이 종료됐습니다.")
                result.eventType in setOf("STEAL_TILE", "RETURN_TILE") ->
                    result.targetTileId?.let { Text("대상: 보드 ${toBoardTileId(it)}번 칸") }
                result.eventType == "MOVE_ISLAND" -> Text("무인도로 이동했습니다.")
                result.eventType == "MOVE_START" -> Text("출발로 이동했습니다.")
            }
            if (result.amount != 0) Text("+${result.amount}G", color = Color(0xFF1D4ED8),
                fontSize = 30.sp, fontWeight = FontWeight.Black)
            QuizButton("확인하고 계속하기", filled = true, enabled = state.canConfirm, onClick = confirm)
        }
    }
}
