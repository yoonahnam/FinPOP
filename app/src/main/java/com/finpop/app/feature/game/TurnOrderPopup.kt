package com.finpop.app.feature.game

import com.finpop.app.ui.FinPopColors
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.feature.quiz.Barcode
import com.finpop.app.feature.quiz.QuizTicket
import kotlinx.coroutines.delay
import kotlin.random.Random

private val Blue = FinPopColors.Blue
private val Red = Color(0xFFDC2626)
private val Ink = FinPopColors.Ink
private val Muted = FinPopColors.Muted

@Composable
internal fun TurnOrderPopup(onStart: (GameBoardPlayerId) -> Unit) {
    var playerDie by remember { mutableIntStateOf(1) }
    var aiDie by remember { mutableIntStateOf(1) }
    var rolling by remember { mutableStateOf(true) }
    var tied by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<GameBoardPlayerId?>(null) }
    BackHandler { /* Resolve and confirm the starting turn before opening the board. */ }

    LaunchedEffect(Unit) {
        do {
            rolling = true
            tied = false
            val playerRoll = Random.nextInt(1, 7)
            val aiRoll = Random.nextInt(1, 7)
            repeat(12) { frame ->
                playerDie = if (frame < 9) Random.nextInt(1, 7) else playerRoll
                aiDie = if (frame < 11) Random.nextInt(1, 7) else aiRoll
                delay(85)
            }
            rolling = false
            tied = playerRoll == aiRoll
            if (tied) delay(950)
        } while (tied)
        winner = if (playerDie > aiDie) GameBoardPlayerId.P1 else GameBoardPlayerId.P2
    }

    TurnOrderTicket(playerDie, aiDie, rolling, winner, tied) {
        winner?.let(onStart)
    }
}

@Composable
internal fun TurnOrderTicket(
    playerDie: Int,
    aiDie: Int,
    rolling: Boolean,
    winner: GameBoardPlayerId?,
    tied: Boolean,
    enabled: Boolean = true,
    seconds: Int? = null,
    rerolls: Int = 0,
    onStart: () -> Unit,
) {
    val title = when (winner) {
        GameBoardPlayerId.P1 -> "플레이어 선공!"
        GameBoardPlayerId.P2 -> "AI 뱅커 선공!"
        null -> if (tied) "동점!" else "선공을 결정하는 중"
    }
    QuizTicket("선공 결정") {
        Row(
            Modifier.fillMaxWidth().background(Blue).padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            DiceFace(5, Modifier.size(37.dp).background(FinPopColors.Cream, RoundedCornerShape(5.dp)).padding(7.dp), Blue)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("선공 결정", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("TURN ORDER PASS // NO. 01", color = Color(0xFFDBEAFE), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Text("✂   – – – – – – – – – – – – – – – –   ✂", color = Color(0xFF94A3B8), fontSize = 13.sp)
            Text(title, color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(
                when {
                    tied -> "두 주사위를 다시 굴립니다."
                    winner != null -> "더 높은 눈이 나온 쪽이 첫 턴을 시작합니다."
                    else -> "플레이어와 AI의 주사위를 굴리고 있어요."
                },
                color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().background(FinPopColors.PaleBlue, RoundedCornerShape(8.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TurnOrderCard("나", playerDie, Blue, rolling, winner?.let { it == GameBoardPlayerId.P1 }, Modifier.weight(1f))
                Text("VS", Modifier.background(Ink, CircleShape).padding(7.dp),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                TurnOrderCard("AI 뱅커", aiDie, Red, rolling, winner?.let { it == GameBoardPlayerId.P2 }, Modifier.weight(1f))
            }
            if (winner != null && rerolls > 0) Text("동률로 ${rerolls}회 다시 굴렸습니다.", color = Muted, fontSize = 14.sp)
            if (winner != null && seconds != null) Text("${seconds}초 후 자동으로 시작합니다.", color = Muted, fontSize = 14.sp)
            Button(
                onClick = onStart,
                enabled = winner != null && enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue),
            ) {
                Text(if (winner == null) "선공 판별 중…" else "게임 시작", fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.fillMaxWidth().background(FinPopColors.PaleBlue).padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Barcode(Modifier.width(190.dp).height(26.dp))
            if (winner != null) Text("STATUS: CONFIRMED", color = Color(0xFF047857), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TurnOrderCard(
    name: String, face: Int, accent: Color, rolling: Boolean, won: Boolean?, modifier: Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val lift by animateDpAsState(if (won == true) (-5).dp else 0.dp, label = "Winner lift")
    Column(
        modifier.offset(y = lift)
            .shadow(if (won == true) 9.dp else 0.dp, shape)
            .background(if (won == true) Color.White else accent.copy(alpha = 0.06f), shape)
            .border(if (won == true) 2.dp else 0.dp, if (won == true) accent else Color.Transparent, shape)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, color = Ink, fontWeight = FontWeight.Black, fontSize = 16.sp)
        DiceFace(
            face,
            Modifier.size(56.dp).graphicsLayer { rotationZ = if (rolling) (face - 3) * 6f else 0f }
                .shadow(3.dp, shape).background(FinPopColors.Cream, shape).padding(5.dp),
            dotColor = accent,
        )
        Text(
            when (won) {
                true -> "${face}점 (WIN)"
                false -> "${face}점 (LOSE)"
                null -> if (rolling) "굴리는 중" else "${face}점"
            },
            Modifier.background(if (won == true) accent else Muted, shape).padding(horizontal = 6.dp, vertical = 4.dp),
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Preview(name = "플레이어 선공", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun PlayerTurnOrderPreview() = TurnOrderPreview(GameBoardPlayerId.P1)

@Preview(name = "AI 선공", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun AiTurnOrderPreview() = TurnOrderPreview(GameBoardPlayerId.P2)

@Composable
private fun TurnOrderPreview(winner: GameBoardPlayerId) {
    val playerWins = winner == GameBoardPlayerId.P1
    MaterialTheme {
        MainGameBoardScreen(
            onMenuClick = {}, onTabSelected = {}, onRollDice = {}, onTileClick = {},
            state = GameBoardUiState(canRollDice = false),
            blurBoard = true,
            overlay = { TurnOrderTicket(if (playerWins) 5 else 3, if (playerWins) 3 else 5, false, winner, false) {} },
        )
    }
}
