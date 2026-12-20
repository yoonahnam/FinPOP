package com.finpop.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.lobby.LobbyCharacter
import com.finpop.app.R
import com.finpop.app.ui.FinPopColors
import com.finpop.app.feature.game.rememberMenuOpener
import com.finpop.app.ui.component.MainAppBar
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage

private val Ink = FinPopColors.Ink
private val Muted = FinPopColors.Muted
private val Accent = FinPopColors.Blue

internal fun playerCharacterPortrait(characterId: String): Int = when (characterId) {
    "CARAMEL" -> R.drawable.lobby_caramel
    "ONION" -> R.drawable.lobby_onion
    else -> R.drawable.lobby_cheese
}

@Composable
fun LobbyScreen(
    nickname: String,
    userLevel: Int,
    characters: List<LobbyCharacter>,
    selectedCharacterId: String,
    hasActiveGame: Boolean,
    loading: Boolean,
    errorMessage: String?,
    onSelectCharacter: (String) -> Unit,
    onStartGame: () -> Unit,
    onResumeGame: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    walletGold: Int? = null,
) {
    var confirmNewGame by remember { mutableStateOf(false) }
    val selected = characters.firstOrNull { it.id == selectedCharacterId }
    val canStart = !loading && errorMessage == null && selected?.unlocked == true

    Column(modifier.fillMaxSize().background(FinPopColors.Cream).safeDrawingPadding()) {
        MainAppBar("Game Lobby", onMenuClick = rememberMenuOpener())
        Column(
            Modifier.weight(1f).fillMaxWidth().background(FinPopColors.LightBlue)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(14.dp))
                .padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lv.$userLevel", Modifier.background(FinPopColors.LightBlue, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp), color = Accent,
                    fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text(nickname, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (walletGold != null) {
                    Text("%,d G".format(walletGold), Modifier.background(Color(0xFFFFF1BB), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp), color = Color(0xFF714600),
                        fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            SectionTitle("1", "대전 모드")
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1.65f).fillMaxHeight().background(
                    Brush.horizontalGradient(listOf(FinPopColors.DeepBlue, Accent)), RoundedCornerShape(16.dp)
                ).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AI봇 대결", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Text("각 7턴 · 700G", color = FinPopColors.LightBlue, fontSize = 13.sp)
                    }
                    Image(painterResource(R.drawable.popbot_happy), null, Modifier.size(52.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(FinPopColors.PaleBlue, RoundedCornerShape(16.dp))
                    .padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    Text("1대1 대결", color = Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("준비 중", color = Muted, fontSize = 13.sp)
                }
            }

            SectionTitle("2", "출전 캐릭터")
            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Accent)
                }
                errorMessage != null -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(errorMessage, color = Color(0xFFDC2626), fontSize = 13.sp)
                    TextButton(onClick = onRetry) { Text("다시 시도") }
                }
                else -> Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    characters.chunked(3).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { character ->
                                CharacterCard(
                                    character = character,
                                    selected = character.id == selectedCharacterId,
                                    onClick = { if (character.unlocked) onSelectCharacter(character.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    selected?.let { character ->
                        Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                Spacer(Modifier.width(5.dp).fillMaxHeight().background(Accent))
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(character.abilityName, color = Accent, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    Text(character.abilityDescription, color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().background(FinPopColors.Cream)
            .padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (hasActiveGame) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { confirmNewGame = true }, enabled = canStart,
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text("새 게임 시작", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onResumeGame, enabled = !loading && errorMessage == null,
                        shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text("이어하기", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = onStartGame,
                    enabled = canStart,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("게임 시작", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
            }
        }
    }

    if (confirmNewGame) {
        TicketDialog("새 게임 시작", onClose = { confirmNewGame = false }, dismissOnClickOutside = true) {
            TicketMessage("진행 중인 대결을 포기하고 새로 시작할까요?\n포기한 대결은 포인트와 완료 횟수에 반영되지 않아요.")
            TicketAction("포기하고 시작", primary = true, onClick = {
                confirmNewGame = false
                onStartGame()
            })
            TicketAction("취소", onClick = { confirmNewGame = false })
        }
    }
}

@Composable
private fun SectionTitle(number: String, text: String) {
    Row(Modifier.padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(24.dp).background(FinPopColors.DeepBlue, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Text(number, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(text, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun CharacterCard(character: LobbyCharacter, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val tint = when (character.id) {
        "ONION" -> Color(0xFFE1F3EA)
        "CARAMEL" -> Color(0xFFFFE7D5)
        else -> Color(0xFFFFF3C8)
    }
    Surface(
        shape = shape, color = if (selected) FinPopColors.PaleBlue else Color.White,
        border = if (selected) BorderStroke(2.dp, Accent) else null,
        shadowElevation = if (selected) 3.dp else 1.dp,
        modifier = modifier,
    ) {
        Column(Modifier.selectable(selected, enabled = character.unlocked, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(playerCharacterPortrait(character.id)), contentDescription = null,
                modifier = Modifier.size(68.dp).alpha(if (character.unlocked) 1f else 0.5f)
                    .background(tint, CircleShape).padding(4.dp))
            Text(character.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(character.abilityName, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            Text(
                when {
                    !character.unlocked -> "Lv.${character.unlockUserLevel} 해금"
                    selected -> "✓ 출전"
                    else -> "Lv.${character.characterLevel}"
                },
                Modifier.background(if (selected) Accent else FinPopColors.PaleBlue, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                color = if (selected) Color.White else Muted,
                fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LobbyScreenPreview() {
    LobbyScreen(
        nickname = "팝콘초보",
        walletGold = 2400,
        userLevel = 1,
        characters = listOf(
            LobbyCharacter("CHEESE", "치즈 팝콘", "골든 팝", "일반 주사위 이동 시 30~50G 획득.", 1, 1),
            LobbyCharacter("CARAMEL", "카라멜 팝콘", "달콤한 정답", "퀴즈를 맞히면 30~50G 획득.", 2, 1),
            LobbyCharacter("ONION", "어니언 팝콘", "보너스", "", 3, null),
        ),
        selectedCharacterId = "CHEESE",
        hasActiveGame = true,
        loading = false,
        errorMessage = null,
        onSelectCharacter = {},
        onStartGame = {},
        onResumeGame = {},
        onRetry = {},
    )
}
