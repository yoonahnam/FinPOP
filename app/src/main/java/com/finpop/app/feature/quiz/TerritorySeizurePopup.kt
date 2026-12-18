package com.finpop.app.feature.quiz

import com.finpop.app.ui.FinPopColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.feature.game.QuizTile
import com.finpop.app.feature.game.quizTile

private val Blue = FinPopColors.Blue
private val Ink = FinPopColors.Ink
private val Muted = FinPopColors.Muted
private val Coral = Color(0xFFB91C1C)
private val Line = FinPopColors.Line
private val CardShape = RoundedCornerShape(5.dp)
private const val TerritoriesPerPage = 3

@Composable
internal fun TerritorySeizurePopup(
    territories: List<QuizTile>,
    onSeize: (Int) -> Unit,
    onClose: () -> Unit,
    enabled: Boolean = true,
    returning: Boolean = false,
    seconds: Int? = null,
    allowClose: Boolean = true,
) {
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val selection = territories.firstOrNull { it.id == selectedId }
    val pages = territories.chunked(TerritoriesPerPage)
    EventTicket(
        title = "황금열쇠",
        subtitle = "SPECIAL SEIZURE PASS NO. 704",
        stamp = "*GOLD-SEIZE-2026*",
        onClose = onClose,
        showClose = allowClose && territories.isNotEmpty(),
        stampCaption = "FINPOP AUTHENTIC STAMP // 1-USE ONLY",
    ) {
        Text(if (returning) "내 영토 반납" else "상대 영토 강제 인수", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(if (returning) "내 금융 거점 중 1곳을 선택하여 환급 없이 반납합니다." else "황금열쇠 찬스! 상대방이 소유한 금융 거점 중 1곳을 선택하여 무료로 내 소유로 전환합니다.",
            color = Muted, fontSize = 15.sp)
        if (seconds != null) Text("남은 시간: ${seconds}초 · 시간이 지나면 자동 선택돼요", color = Muted, fontSize = 14.sp)
        if (pages.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 110.dp)
                    .background(FinPopColors.PaleBlue, CardShape).border(1.dp, Line, CardShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("영토 없음", color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            val pager = rememberPagerState { pages.size }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("인수 가능한 거점 (SELECT 1)", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (pages.size > 1) {
                    Text("↔ ${pager.currentPage + 1} / ${pages.size}", color = Blue, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                userScrollEnabled = pages.size > 1,
            ) { page ->
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pages[page].forEach { tile ->
                        TerritoryCard(tile, tile.id == selectedId, { if (enabled) selectedId = tile.id }, Modifier.weight(1f), enabled, returning)
                    }
                    repeat(TerritoriesPerPage - pages[page].size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (pages.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                    repeat(pages.size) { index ->
                        val current = index == pager.currentPage
                        Box(Modifier.width(if (current) 14.dp else 6.dp).height(6.dp)
                            .background(if (current) Blue else Line, CircleShape))
                    }
                }
            }
            QuizButton(if (returning) "선택한 영토 반납하기" else "선택한 영토 인수하기 (TAKE OVER)", filled = true, enabled = enabled && selection != null,
                onClick = { selection?.let { onSeize(it.id) } })
        }
        if (allowClose) QuizButton(if (pages.isEmpty()) "보드판으로 복귀" else "보드판으로 복귀 (CANCEL)",
            filled = false, onClick = onClose)
    }
}

@Composable
private fun TerritoryCard(tile: QuizTile, selected: Boolean, onSelect: () -> Unit, modifier: Modifier, enabled: Boolean, returning: Boolean) {
    val accent = if (selected) Blue else Ink
    Column(
        modifier.shadow(3.dp, CardShape).background(if (selected) FinPopColors.LightBlue else FinPopColors.Cream, CardShape)
            .border(2.dp, accent, CardShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("#${tile.number}", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(if (returning) "나" else "AI", color = Coral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(if (selected) "✓ 선택됨" else "ASSET DEED",
            color = if (selected) Blue else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(tile.title, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        TerritoryAmount("통행료", tile.toll, Coral)
        TerritoryAmount("매입가", tile.price, Ink)
    }
}

@Composable
private fun TerritoryAmount(label: String, amount: Int, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 11.sp)
        Text("${amount}G", color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Preview(name = "황금열쇠 영토 인수", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun TerritorySeizurePreview() {
    TerritorySeizurePopup(listOf(4, 5, 6, 9).mapNotNull(::quizTile), onSeize = {}, onClose = {})
}

@Preview(name = "황금열쇠 영토 없음", showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun NoTerritoriesPreview() {
    TerritorySeizurePopup(emptyList(), onSeize = {}, onClose = {})
}
