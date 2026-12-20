package com.finpop.app.feature.game

import com.finpop.app.ui.FinPopColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.finpop.app.feature.quiz.EventTicket
import com.finpop.app.feature.quiz.AiPopcornPortrait
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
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
    if (pending == null && result != null && result.amount > 0 && type in setOf("GAIN_200", "GAIN_300")) {
        RewardTicket(
            goldenKey = true, ai = result.playerId == "P2", amount = result.amount,
            enabled = state.canConfirm, onConfirm = confirm,
        )
        return
    }
    EventTicket(title = "황금열쇠", subtitle = "SPECIAL MARKET PASS NO. 704",
        stamp = "*GOLD-KEY-2026*", onClose = confirm, showClose = state.canConfirm) {
        if ((pending?.playerId ?: result?.playerId) == "P2") {
            val noTarget = result?.selectionMode == "NO_TARGET"
            val target = result?.targetTileId?.let { quizTile(toBoardTileId(it))?.title }
            val message = when {
                pending != null -> "AI가 대상 칸을 고르고 있어요."
                noTarget -> "대상 칸이 없어 소유권이 바뀌지 않았어요."
                type == "STEAL_TILE" -> "AI가 ${target ?: "상대"} 칸을 빼앗았어요."
                type == "RETURN_TILE" -> "AI가 ${target ?: "보유"} 칸을 반납했어요."
                type == "MOVE_ISLAND" -> "AI가 무인도로 이동했어요."
                type == "MOVE_START" -> "AI가 출발점으로 이동했어요."
                else -> "AI가 황금열쇠를 뽑았어요."
            }
            AiGoldenPortrait(title, happy = type == "STEAL_TILE" || type == "MOVE_START",
                neutral = pending != null || noTarget)
            Text(message, Modifier.fillMaxWidth().background(FinPopColors.PaleBlue, RoundedCornerShape(6.dp))
                .padding(12.dp), color = FinPopColors.Ink, textAlign = TextAlign.Center)
            if (result != null) {
                if (result.amount > 0) Text("+${result.amount}G", Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center, color = FinPopColors.Blue, fontSize = 28.sp, fontWeight = FontWeight.Black)
                QuizButton("확인하고 계속하기", filled = true, enabled = state.canConfirm, onClick = confirm)
            }
            return@EventTicket
        }
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text("나의 이벤트")
        if (pending != null) {
            state.secondsRemaining?.let { Text("남은 시간: ${it}초") }
        } else if (result != null) {
            when {
                result.selectionMode == "NO_TARGET" -> Text("대상 칸이 없어 변경 없이 종료됐습니다.")
                result.eventType in setOf("STEAL_TILE", "RETURN_TILE") ->
                    result.targetTileId?.let { Text("대상: 보드 ${toBoardTileId(it)}번 칸") }
                result.eventType == "MOVE_ISLAND" -> Text("무인도로 이동했습니다.")
                result.eventType == "MOVE_START" -> Text("출발로 이동했습니다.")
            }
            if (result.amount != 0) Text("+${result.amount}G", color = FinPopColors.Blue,
                fontSize = 32.sp, fontWeight = FontWeight.Black)
            QuizButton("확인하고 계속하기", filled = true, enabled = state.canConfirm, onClick = confirm)
        }
    }
}

@Composable
private fun AiGoldenPortrait(title: String, happy: Boolean, neutral: Boolean = false) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AiPopcornPortrait(happy, Color(0xFFFFF2C9), FinPopColors.Blue, neutral)
        Text("AI · $title", color = FinPopColors.Blue, fontSize = 22.sp,
            fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RewardTicket(
    goldenKey: Boolean, ai: Boolean, amount: Int, enabled: Boolean = true, onConfirm: () -> Unit,
) {
    val colors = FinPopColors
    EventTicket(
        title = if (goldenKey) "황금열쇠" else "출발지 완주",
        subtitle = if (goldenKey) "SPECIAL MARKET PASS NO. 704" else "CIRCUIT PASS / ROUND CLEAR",
        stamp = if (goldenKey) "*GOLD-KEY-2026*" else "*START-PASS-2026*",
        icon = if (goldenKey) "key" else "flag",
        iconBackground = if (goldenKey) com.finpop.app.feature.quiz.TicketGold else colors.DeepBlue,
        iconColor = colors.Cream,
        showClose = enabled, onClose = { if (enabled) onConfirm() },
    ) {
        if (ai && goldenKey) AiGoldenPortrait("황금열쇠 보상", happy = true)
        Column(
            Modifier.fillMaxWidth().background(colors.PaleBlue, RoundedCornerShape(6.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (goldenKey) "IMMEDIATE BONUS" else "CIRCUIT BONUS",
                    color = colors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (ai) "AI 보상" else if (goldenKey) "INSTANT PAYOUT" else "START / PASS",
                    color = colors.Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("+${amount}G", color = colors.Blue, fontSize = 32.sp, fontWeight = FontWeight.Black)
                Text(" (골드)", color = colors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.Line))
            if (!goldenKey) Text(
                if (ai) "AI가 출발지를 지나 완주 보너스를 받았어요."
                else "출발지에 도착하거나 통과해 완주 보너스를 받았어요.",
                color = colors.Ink, fontSize = 14.sp,
            )
        }
        QuizButton(
            if (ai) "AI 보상 확인" else if (goldenKey) "이벤트 혜택 받기" else "완주 보상 수령 (+${amount}G)",
            filled = true, enabled = enabled, onClick = onConfirm,
        )
        QuizButton("보드판으로 복귀", filled = false, enabled = enabled, onClick = onConfirm)
    }
}
