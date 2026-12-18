package com.finpop.app.feature.game

import com.finpop.app.feature.home.playerCharacterPortrait
import com.finpop.app.ui.FinPopColors
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.R
import com.finpop.app.data.game.remote.ServerGame
import com.finpop.app.ui.component.MainAppBar
import com.finpop.app.ui.component.TicketBlue
import com.finpop.app.ui.component.TicketInk
import com.finpop.app.ui.component.TicketLine

private val ResultShape = RoundedCornerShape(8.dp)
private val ResultRed = Color(0xFFDC2626)
private val ResultGold = Color(0xFFF59E0B)
private val ResultMuted = FinPopColors.Muted
private val DefeatBanner = Color(0xFF626872)
private val DefeatCard = Color(0xFFE8EAED)

private data class ResultAssets(val gold: Long, val territoryValue: Long, val territories: Int) {
    val total = gold + territoryValue
}

private fun ServerGame.resultAssets(playerId: String): ResultAssets {
    val owned = tiles.filter { it.ownerPlayerId == playerId }
    return ResultAssets(
        gold = player(playerId).gameGold.toLong(),
        territoryValue = owned.sumOf { quizTile(toBoardTileId(it.tileId))?.price?.toLong() ?: 0L },
        territories = owned.size,
    )
}

@Composable
internal fun GameResultScreen(game: ServerGame, onLobby: () -> Unit, onBoard: () -> Unit) {
    val player = game.resultAssets("P1")
    val ai = game.resultAssets("P2")
    val outcome = player.total.compareTo(ai.total)
    val banner = when {
        outcome > 0 -> "VICTORY!"
        outcome < 0 -> "DEFEAT"
        else -> "DRAW"
    }
    val bannerColor = when {
        outcome > 0 -> ResultGold
        outcome < 0 -> DefeatBanner
        else -> TicketBlue
    }
    BackHandler(onBack = onBoard)
    Surface(Modifier.fillMaxSize(), color = FinPopColors.Cream) {
        Column(Modifier.safeDrawingPadding()) {
            MainAppBar("Game Result", onMenuClick = null)
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    banner, Modifier.fillMaxWidth().clip(ResultShape).background(bannerColor)
                        .border(2.dp, TicketInk, ResultShape).padding(17.dp),
                    color = if (outcome > 0) TicketInk else Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ResultParticipant(
                        "플레이어", player, outcome, playerCharacterPortrait(game.player("P1").characterId),
                        TicketBlue, Modifier.weight(1f).fillMaxHeight(),
                    )
                    ResultParticipant(
                        "AI 뱅커", ai, -outcome, R.drawable.popbot_idle, ResultRed,
                        Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Surface(shape = ResultShape, color = FinPopColors.Cream, shadowElevation = 3.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        Text("투자 & 영토 정산 명세서", Modifier.fillMaxWidth().background(TicketBlue).padding(15.dp),
                            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ResultAmount("보유 현금", player.gold)
                            HorizontalDivider(color = TicketLine)
                            ResultAmount("영토 평가 가치 (${player.territories}개)", player.territoryValue, Color(0xFF9A5600))
                        }
                        Column(
                            Modifier.fillMaxWidth().background(FinPopColors.LightBlue).padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ResultAmount("최종 정산 총 자산", player.total, TicketBlue)
                            Text("보유 현금 + 보유 영토의 보드 표시 가격", color = ResultMuted, fontSize = 12.sp)
                        }
                    }
                }
                Button(
                    onClick = onLobby, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .border(2.dp, TicketInk, ResultShape),
                    shape = ResultShape, colors = ButtonDefaults.buttonColors(containerColor = FinPopColors.DeepBlue),
                ) {
                    Text("로비로 이동", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                TextButton(onClick = onBoard, modifier = Modifier.fillMaxWidth()) { Text("보드 확인") }
            }
        }
    }
}

@Composable
private fun ResultParticipant(
    name: String, assets: ResultAssets, outcome: Int, portrait: Int, teamColor: Color, modifier: Modifier,
) {
    val won = outcome > 0
    val accent = if (won) teamColor else ResultMuted
    val liftModifier = if (won) {
        val lift by rememberInfiniteTransition(label = "Winner card").animateFloat(
            initialValue = 0f, targetValue = 5f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "Winner lift",
        )
        Modifier.graphicsLayer { translationY = -lift.dp.toPx() }.shadow(5.dp, ResultShape)
    } else Modifier
    Row(
        modifier.then(liftModifier).clip(ResultShape).background(if (outcome < 0) DefeatCard else Color.White)
            .border(if (won) 3.dp else 1.dp, if (won) accent else TicketLine, ResultShape).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(portrait), contentDescription = null,
            modifier = Modifier.size(42.dp)
                .background(if (outcome < 0) Color(0xFFD9DDE2) else FinPopColors.LightBlue, ResultShape).padding(3.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(when { won -> "WINNER"; outcome < 0 -> "DEFEAT"; else -> "DRAW" },
                color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Text(name, fontSize = 15.sp, color = TicketInk, fontWeight = FontWeight.ExtraBold)
            HorizontalDivider(color = TicketLine)
            Text("최종 자산 총액", color = ResultMuted, fontSize = 11.sp)
            Text(formatResultGold(assets.total), color = accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun ResultAmount(label: String, gold: Long, color: Color = TicketInk) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), color = TicketInk, fontSize = 14.sp)
        Text(formatResultGold(gold), color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatResultGold(amount: Long): String = "%,d G".format(amount)
