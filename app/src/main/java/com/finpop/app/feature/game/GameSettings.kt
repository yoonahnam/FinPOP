package com.finpop.app.feature.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.LocalGameAudio
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage
import kotlin.math.roundToInt

@Composable
internal fun rememberMenuOpener(onLogout: (() -> Unit)? = null): () -> Unit {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) TicketDialog("메뉴", onClose = { open = false }) {
        SoundAndRules()
        if (onLogout != null) {
            HorizontalDivider(color = C.Line)
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    open = false
                    onLogout()
                },
            ) {
                Text("로그아웃", color = C.Muted, fontWeight = FontWeight.Bold)
            }
        }
    }
    return { open = true }
}

@Composable
internal fun SoundAndRules() {
    var rules by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(Modifier.weight(1f), color = C.Line)
        Text("소리 설정", color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        HorizontalDivider(Modifier.weight(1f), color = C.Line)
    }
    SoundControl(true)
    SoundControl(false)
    Surface(onClick = { rules = true }, color = C.LightBlue, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(34.dp).background(Color.White, RoundedCornerShape(7.dp)).padding(7.dp)) {
                val w = size.width
                val h = size.height
                for (side in listOf(-1f, 1f)) {
                    drawPath(Path().apply {
                        moveTo(w / 2, h * .24f)
                        relativeLineTo(side * w * .45f, -h * .12f)
                        relativeLineTo(0f, h * .66f)
                        relativeLineTo(-side * w * .45f, h * .12f)
                        close()
                    }, C.Blue, style = Stroke(1.6.dp.toPx()))
                }
            }
            Column(Modifier.weight(1f)) {
                Text("금융 보드게임 규칙서", color = C.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("진행 방법과 승리 조건", color = C.Muted, fontSize = 13.sp)
            }
            Text("→", color = C.DeepBlue, fontSize = 20.sp)
        }
    }
    if (rules) RuleBook { rules = false }
}

@Composable
private fun SoundControl(bgm: Boolean) {
    val audio = LocalGameAudio.current
    val label = if (bgm) "배경음악 (BGM)" else "효과음 (SFX)"
    val level = if (bgm) audio.music else audio.effects
    val muted = level == 0f || if (bgm) audio.musicMuted else audio.effectsMuted
    val accent = if (bgm) C.Blue else Color(0xFF007C88)
    Column(Modifier.fillMaxWidth().background(C.PaleBlue, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = C.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("${(level * 100).roundToInt()}%", color = accent, fontWeight = FontWeight.Bold)
            IconButton(onClick = { audio.toggle(bgm) }, modifier = Modifier.semantics {
                contentDescription = if (muted) "$label 켜기" else "$label 음소거"
            }) {
                Canvas(Modifier.size(32.dp).background(C.LightBlue, RoundedCornerShape(8.dp)).padding(7.dp)) {
                    val u = size.width / 20
                    val color = if (muted) C.Muted else accent
                    drawPath(Path().apply {
                        moveTo(u, 7*u); lineTo(5*u, 7*u); lineTo(10*u, 3*u)
                        lineTo(10*u, 17*u); lineTo(5*u, 13*u); lineTo(u, 13*u); close()
                    }, color)
                    if (muted) {
                        drawLine(color, Offset(13*u, 7*u), Offset(19*u, 13*u), 2*u)
                        drawLine(color, Offset(13*u, 13*u), Offset(19*u, 7*u), 2*u)
                    } else {
                        for (r in listOf(5*u, 9*u)) drawArc(color, -48f, 96f, false,
                            Offset(10*u-r, 10*u-r), Size(2*r, 2*r), style = Stroke(1.8f*u))
                    }
                }
            }
        }
        Slider(value = level, onValueChange = { audio.volume(bgm, it) },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            onValueChangeFinished = {
                audio.save()
                if (!bgm) audio.roll()
            },
            colors = SliderDefaults.colors(thumbColor = if (muted) C.Muted else accent,
                activeTrackColor = if (muted) C.Muted else accent, inactiveTrackColor = C.Line))
    }
}

@Composable
internal fun RuleBook(firstVisit: Boolean = false, close: () -> Unit) {
    TicketDialog("금융 보드게임 규칙서", onClose = close) {
        if (firstVisit) {
            TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) {
                Text("건너뛰기 · 메뉴에서 다시 보기")
            }
        }
        Text("FINPOP 게임 가이드", color = C.DeepBlue, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
        TicketMessage("시작 자산 700G   ·   진행 제한 7턴\n출발 보상 +200G   ·   승리 리워드 +10P")
        RuleHeading("게임 진행 순서")
        RuleLine("1", "각자 700G와 7턴으로 시작해요.")
        RuleLine("2", "주사위 숫자가 높은 플레이어가 먼저 시작해요. 동점일 경우 재대결을 진행합니다.")
        RuleLine("3", "내 차례마다 주사위 1개를 굴려 나온 눈금(1~6)만큼 전진해요.")
        RuleLine("4", "도착한 칸의 퀴즈·구매·이벤트를 완결하면 정확히 1턴이 종료돼요.")
        RuleHeading("도착한 칸 규칙")
        RuleItem("주인 없는 칸", "금융 퀴즈를 맞히면 소유권을 구매할 수 있어요. 구매 금액이 충분해야 거래가 성사됩니다.")
        RuleItem("상대방의 칸 · 통행료 부과", "퀴즈를 맞히면 방문 금액의 절반(50%)만 결제해요! 오답이거나 제한시간 초과 시 전액을 지급합니다.")
        RuleItem("내 소유 칸", "추가 지출이나 필수 퀴즈 없이 안전하게 휴식하며 차례를 마쳐요.")
        TicketMessage("잔액이 마이너스가 되어도 파산하지 않아요! 방문 금액은 잔액이 부족해도 전액 자동 지급됩니다. 잔액이 음수여도 게임은 계속되며, 보상금과 통행료 수취로 역전이 가능해요.")
        RuleHeading("특별한 칸 규칙")
        RuleItem("출발점 (START)", "지나가거나 멈출 때마다 +200G 지급 (초기 배치 시 미지급)")
        RuleItem("무인도 (ISLAND)", "다음 내 턴 1회 강제 휴식 (휴식 차례도 보유 턴 수 1개 소모)")
        RuleItem("황금열쇠 (CHANCE)", "총 6가지 서프라이즈 이벤트 카드 중 1장이 무작위로 발동")
        RuleHeading("황금열쇠 이벤트 6종")
        RuleItem("01  상대 칸 빼앗기", "상대 일반 칸 1개를 무료로 내 소유 전환")
        RuleItem("02  300G 받기", "특별 배당금 즉시 +300G 지급")
        RuleItem("03  200G 받기", "금융 장려금 즉시 +200G 수령")
        RuleItem("04  무인도로 이동", "즉시 표류하며 다음 턴 대기 (출발보상 없음)")
        RuleItem("05  내 칸 반납", "내 칸 1개 반납 (구매금액 환급 불가)")
        RuleItem("06  출발로 워프", "출발칸으로 이동하며 +200G 획득")
        TicketMessage("빼앗거나 반납할 칸이 없으면 효과 없이 턴이 종료되며, 이벤트로 인한 추가 턴은 발생하지 않아요.")
        RuleHeading("최종 승리 조건")
        Text("양쪽 모두 7턴을 마치면 정산에 돌입해요.", color = C.Ink)
        TicketMessage("총자산 = 잔액 + 내 칸 구매가 합\n※ 마이너스 잔액도 차감 계산에 정확히 반영돼요!")
        RuleItem("승리 · 10P 획득", "자산이 더 많은 사람")
        RuleItem("무승부 / 패배 · 0P", "완료 판수에는 누적 집계")
        TicketAction("확인 완료 (닫기)", close, primary = true)
    }
}

@Composable
private fun RuleHeading(title: String) {
    Text(title, Modifier.fillMaxWidth().background(C.LightBlue, RoundedCornerShape(6.dp)).padding(10.dp),
        color = C.DeepBlue, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
}

@Composable
private fun RuleLine(number: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(number, color = C.Blue, fontWeight = FontWeight.ExtraBold)
        Text(body, color = C.Ink, lineHeight = 22.sp)
    }
}

@Composable
private fun RuleItem(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = C.Blue, fontWeight = FontWeight.Bold)
        Text(body, color = C.Ink, fontSize = 15.sp, lineHeight = 22.sp)
    }
}
