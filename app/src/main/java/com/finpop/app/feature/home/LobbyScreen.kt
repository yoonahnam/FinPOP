package com.finpop.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.lobby.LobbyCharacter

private val Paper = Color(0xFFFAF8FF)
private val Ink = Color(0xFF0F172A)
private val Muted = Color(0xFF475569)
private val Accent = Color(0xFF1D4ED8)
private val Line = Color(0xFFE2E8F0)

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
) {
    var confirmNewGame by remember { mutableStateOf(false) }
    val selected = characters.firstOrNull { it.id == selectedCharacterId }
    val canStart = !loading && errorMessage == null && selected?.unlocked == true

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Paper)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text("게임 대기방", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(nickname, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Lv.$userLevel", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        SectionTitle("게임 모드")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            ModeCard(title = "AI봇 대결", subtitle = "각 7턴 · 700G", selected = true, enabled = true, modifier = Modifier.weight(1f))
            ModeCard(title = "1대1 대결", subtitle = "준비 중", selected = false, enabled = false, modifier = Modifier.weight(1f))
        }

        SectionTitle("출전 캐릭터")
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = Accent)
            }
            errorMessage != null -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(errorMessage, color = Color(0xFFDC2626), fontSize = 13.sp)
                TextButton(onClick = onRetry) { Text("다시 시도") }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                characters.forEach { character ->
                    CharacterCard(
                        character = character,
                        selected = character.id == selectedCharacterId,
                        onClick = { if (character.unlocked) onSelectCharacter(character.id) },
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        if (hasActiveGame) {
            Text("진행 중인 대결이 있어요.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onResumeGame,
                enabled = !loading && errorMessage == null,
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("이어하기", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { confirmNewGame = true },
                enabled = canStart,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("새 게임 시작", color = Ink, fontSize = 15.sp) }
        } else {
            Button(
                onClick = onStartGame,
                enabled = canStart,
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("게임 시작", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (confirmNewGame) {
        AlertDialog(
            onDismissRequest = { confirmNewGame = false },
            title = { Text("새 게임 시작") },
            text = { Text("진행 중인 대결을 포기하고 새로 시작할까요?\n포기한 대결은 포인트와 완료 횟수에 반영되지 않아요.") },
            confirmButton = {
                TextButton(onClick = { confirmNewGame = false; onStartGame() }) { Text("포기하고 시작") }
            },
            dismissButton = {
                TextButton(onClick = { confirmNewGame = false }) { Text("취소") }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(24.dp))
    Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ModeCard(title: String, subtitle: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Color(0xFFEFF4FF) else Color.White,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Accent else Line),
        modifier = modifier.alpha(if (enabled) 1f else 0.5f),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CharacterCard(character: LobbyCharacter, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Color(0xFFEFF4FF) else Color.White,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Accent else Line),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (character.unlocked) 1f else 0.5f)
            .clickable(enabled = character.unlocked, onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(character.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    when {
                        !character.unlocked -> "Lv.${character.unlockUserLevel} 해금"
                        selected -> "선택됨"
                        else -> "Lv.${character.characterLevel}"
                    },
                    color = if (selected) Accent else Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(character.abilityName, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(character.abilityDescription, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LobbyScreenPreview() {
    LobbyScreen(
        nickname = "팝콘초보",
        userLevel = 1,
        characters = listOf(
            LobbyCharacter("CHEESE", "치즈 팝콘", "골든 팝", "일반 주사위 이동 시 30~50G 획득.", 1, 1),
            LobbyCharacter("CARAMEL", "카라멜 팝콘", "달콤한 정답", "퀴즈 정답 판정 후 30~50G 획득.", 2, null),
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
