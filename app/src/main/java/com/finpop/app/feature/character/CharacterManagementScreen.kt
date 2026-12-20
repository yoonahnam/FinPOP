package com.finpop.app.feature.character

import androidx.activity.compose.BackHandler
import com.finpop.app.ui.component.MainAppBar
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.character.*
import com.finpop.app.feature.home.playerCharacterPortrait
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

/** 마이페이지에서도 이 경로를 재사용할 수 있도록 독립된 화면으로 구성합니다. */
@Composable
fun CharacterManagementRoute(onBack: () -> Unit, onAccountChanged: (String?) -> Unit = {}) {
    var account by remember { mutableStateOf<CharacterAccount?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun accept(value: CharacterAccount) {
        account = value
        if (selected == null) selected = value.selectedId ?: value.characters.firstOrNull()?.id
        onAccountChanged(value.selectedId)
    }
    // 응답 유실 때 동일한 요청 키와 기대 레벨로 재시도해 중복 강화를 막습니다.
    fun submit(command: String) {
        if (busy) return
        pending = command
        busy = true
        error = null
        scope.launch {
            try {
                val p = command.split('|')
                val result = CharacterRepository.act(p[0], p[1], p[2].toInt(), p[3])
                accept(result)
                pending = null
                notice = if (p[0] == "UPGRADE") "강화가 반영되었습니다. 새 게임부터 적용돼요." else "출전 캐릭터를 저장했습니다."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val known = listOf("INSUFFICIENT_GOLD", "MAX_LEVEL", "CHARACTER_LOCKED", "STATE_CONFLICT", "INVALID_REQUEST", "IDEMPOTENCY_CONFLICT", "AUTH_REQUIRED")
                val code = known.firstOrNull { e.message.orEmpty().contains(it) }
                if (code != null) pending = null
                error = when (code) {
                    "INSUFFICIENT_GOLD" -> "강화할 G가 부족합니다. 새로고침 후 확인해 주세요."
                    "MAX_LEVEL" -> "이미 최대 레벨입니다. 새로고침해 주세요."
                    "CHARACTER_LOCKED" -> "보유한 캐릭터만 선택하거나 강화할 수 있어요."
                    "STATE_CONFLICT" -> "다른 요청으로 레벨이 변경되었습니다. 새로고침해 주세요."
                    "AUTH_REQUIRED" -> "로그인 상태를 확인해 주세요."
                    else -> "결과를 확인하지 못했어요. 다시 확인해 주세요."
                }
            } finally { busy = false }
        }
    }
    LaunchedEffect(reload) {
        busy = true
        error = null
        try { accept(CharacterRepository.load()) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "관리방을 불러오지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요." }
        finally { busy = false }
    }
    BackHandler(enabled = busy) {}
    CharacterManagementScreen(account, selected, busy, pending != null, error, notice,
        onBack = { if (!busy) onBack() },
        onRetry = { pending?.let(::submit) ?: run { reload++ } },
        onInspect = { selected = it; notice = null },
        onAction = { operation, c ->
            if (!busy && pending == null && c.level != null) {
                submit("$operation|${c.id}|${c.level}|${UUID.randomUUID()}")
            }
        })
}

private val Shape = RoundedCornerShape(8.dp)

@Composable
private fun LedgerCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)
        .drawBehind { drawRoundRect(C.Ink, topLeft = Offset(4.dp.toPx(), 4.dp.toPx())) }
        .clip(Shape).background(C.Cream).border(2.dp, C.Ink, Shape)) {
        Text(title, Modifier.fillMaxWidth().background(C.Blue).padding(12.dp),
            color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun CharacterManagementScreen(
    account: CharacterAccount?, inspectedId: String?, busy: Boolean, unresolved: Boolean,
    error: String?, notice: String?, onBack: () -> Unit, onRetry: () -> Unit,
    onInspect: (String) -> Unit, onAction: (String, ManagedCharacter) -> Unit,
) {
    var confirmId by rememberSaveable { mutableStateOf<String?>(null) }
    val current = account?.characters?.firstOrNull { it.id == inspectedId } ?: account?.characters?.firstOrNull()
    val enabled = !busy && !unresolved && error == null
    Column(Modifier.fillMaxSize().background(C.Cream).safeDrawingPadding()) {
        MainAppBar("Character Page", onMenuClick = null, onBack = onBack, backEnabled = !busy)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error)
                Button(onRetry, enabled = !busy) { Text(if (unresolved) "결과 다시 확인" else "다시 불러오기") }
            }
            if (unresolved && error == null && !busy) {
                Text("결과를 확인하지 못했어요. 다시 확인해 주세요.", color = C.Muted)
                Button(onRetry) { Text("결과 다시 확인") }
            }
            if (notice != null) Text(notice, color = C.DeepBlue)
            if (account != null) {
                val progress = characterProgress(account.points, account.userLevel)
                LedgerCard("✧  FINPOP IDENTITY TICKET") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccountMetric("USER GROWTH", "Lv.${account.userLevel}", "${account.points} P", Modifier.weight(1f))
                        AccountMetric("ACCOUNT VAULT", "%,d G".format(account.gold), "강화에 사용할 보유 G", Modifier.weight(1f))
                    }
                    Text("다음 유저 레벨 Lv.${account.userLevel + 1}까지 ${progress.remaining} P", fontWeight = FontWeight.Bold, color = C.DeepBlue)
                    LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
                }
                if (current != null) {
                    val c = current
                    val owned = c.level != null && account.userLevel >= c.unlockLevel
                    val max = c.level != null && c.level >= c.maxLevel
                    LedgerCard("SELECTED POPCORN  ·  ${c.level?.let { "Lv.$it / Max ${c.maxLevel}" } ?: "미보유"}") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(playerCharacterPortrait(c.id)), null, Modifier.size(72.dp).clip(Shape).background(C.LightBlue))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                                Text(if (account.selectedId == c.id) "출전 중" else if (owned) "보유 캐릭터" else "유저 Lv.${c.unlockLevel} 해금", color = C.Blue)
                            }
                        }
                        Column(Modifier.fillMaxWidth().border(1.dp, C.Ink, Shape).background(C.PaleBlue).padding(12.dp)) {
                            Text("✧ ${c.abilityName}", fontWeight = FontWeight.Bold, color = C.Blue)
                            Text(c.description, Modifier.padding(top = 8.dp), color = C.Ink)
                            Text("자동 발동 · ${c.limit}", Modifier.padding(top = 6.dp), color = C.Muted, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AbilityMetric("현재 능력", c.currentAmount, c.id, Modifier.weight(1f))
                            AbilityMetric(if (max) "MAX LEVEL" else "강화 후 능력", c.nextAmount, c.id, Modifier.weight(1f))
                        }
                        Text(when {
                            !owned -> "잠긴 캐릭터입니다. 유저 Lv.${c.unlockLevel}에서 해금됩니다."
                            max -> "최대 레벨에 도달했습니다."
                            else -> "강화 비용: ${c.upgradeCost} G  (보유 ${account.gold} G)"
                        }, color = C.Ink, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton({ onAction("SELECT", c) }, Modifier.weight(1f), enabled = enabled && owned && account.selectedId != c.id) {
                                Text(if (account.selectedId == c.id) "출전 중" else "출전 선택")
                            }
                            Button({ confirmId = c.id }, Modifier.weight(1f), enabled = enabled && owned && !max && c.upgradeCost != null && account.gold >= c.upgradeCost) {
                                Text(if (max) "MAX" else "↑ ${c.upgradeCost ?: "—"}G 강화")
                            }
                        }
                    }
                }
                Text("팝콘 덱 보관함  ${account.characters.size}종", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    account.characters.forEach { c ->
                        Column(Modifier.width(140.dp).clip(Shape)
                            .background(if (current?.id == c.id) C.LightBlue else Color.White)
                            .border(if (current?.id == c.id) 2.dp else 1.dp, C.Ink, Shape)
                            .clickable(enabled = !busy && !unresolved, role = Role.Button) { onInspect(c.id) }.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(c.level?.let { "Lv.$it" } ?: "잠금", color = C.Muted)
                            Image(painterResource(playerCharacterPortrait(c.id)), null, Modifier.size(76.dp))
                            Text(c.name, fontWeight = FontWeight.Bold, color = C.Ink)
                            Text(if (account.selectedId == c.id) "출전 중" else if (c.level == null) "Lv.${c.unlockLevel} 해금" else "상세 보기", color = C.Blue)
                        }
                    }
                }
                HorizontalDivider()
                Text("▥  FIN-GAME                         FINPOP CHARACTER", color = C.Muted, fontSize = 10.sp)
            }
        }
    }
    val target = account?.characters?.firstOrNull { it.id == confirmId }
    if (target != null) {
        TicketDialog("캐릭터 강화", onClose = { if (!busy) confirmId = null }) {
            TicketMessage("${target.name}을 Lv.${target.level?.plus(1)}로 강화할까요?\n${target.upgradeCost}G를 사용하며, 새 게임부터 적용됩니다.")
            TicketAction("강화하기", primary = true, enabled = enabled && target.upgradeCost != null && (account?.gold ?: 0) >= target.upgradeCost,
                onClick = { confirmId = null; onAction("UPGRADE", target) })
            TicketAction("취소", enabled = !busy, onClick = { confirmId = null })
        }
    }
}

@Composable
private fun AccountMetric(label: String, value: String, caption: String, modifier: Modifier) {
    Column(modifier.border(1.dp, C.Ink, Shape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 10.sp, color = C.Muted)
        Text(value, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
        Text(caption, fontSize = 12.sp, color = C.Blue)
    }
}

@Composable
private fun AbilityMetric(label: String, amount: Int?, id: String, modifier: Modifier) {
    Column(modifier.border(1.dp, C.Ink, Shape).background(C.PaleBlue).padding(10.dp)) {
        Text(label, color = C.Muted, fontSize = 12.sp)
        Text(amount?.let { if (id == "ONION") "최대 ${it}G" else "+${it}G" } ?: "—", Modifier.padding(vertical = 8.dp),
            fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = C.Blue)
    }
}


/** 서버 접속 없이 디자인만 확인하는 Preview입니다. */
@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun CharacterManagementPreview() {
    MaterialTheme(colorScheme = C.Scheme) {
        CharacterManagementScreen(
            CharacterAccount("preview", 170, 5, 450, "CHEESE", listOf(
                ManagedCharacter("CHEESE", "치즈 팝콘", 1, 2, 5, "골든 팝", "일반 주사위 이동을 완료하면 추가 G를 받아요.", "게임당 최대 7회", 35, 40, 200),
                ManagedCharacter("CARAMEL", "카라멜 팝콘", 2, 1, 5, "달콤한 정답", "퀴즈 정답 시 추가 G를 받아요.", "게임당 최대 7회", 30, 35, 100),
                ManagedCharacter("ONION", "어니언 팝콘", 3, 1, 5, "겹겹 안전망", "지불한 통행료 일부를 돌려받아요.", "게임당 최대 3회", 40, 50, 100),
            )), "CHEESE", false, false, null, null, {}, {}, {}, { _, _ -> },
        )
    }
}
