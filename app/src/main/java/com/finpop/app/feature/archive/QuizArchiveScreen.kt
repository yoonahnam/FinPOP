package com.finpop.app.feature.archive

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.quiz.QuizCard
import com.finpop.app.data.quiz.QuizCardRepository
import com.finpop.app.feature.game.BoardIcon
import com.finpop.app.feature.game.quizTile
import com.finpop.app.feature.game.toBoardTileId
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.MainAppBar
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun QuizArchiveRoute(onBack: () -> Unit) {
    var cards by remember { mutableStateOf<List<QuizCard>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        failed = false
        try { cards = QuizCardRepository.getMyCards() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    Column(Modifier.fillMaxSize().background(C.PaleBlue).safeDrawingPadding()) {
        MainAppBar("Storage", onMenuClick = null, onBack = onBack)
        val all = cards
        when {
            all != null && all.isNotEmpty() -> CardBinder(all)
            else -> Column(Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                when {
                    failed -> {
                        Text("퀴즈 카드를 불러오지 못했어요.", color = C.Ink)
                        Button(onClick = { retry++ }) { Text("다시 시도") }
                    }
                    all == null -> CircularProgressIndicator()
                    else -> {
                        BoardIcon("deposit", C.Blue, Modifier.size(48.dp))
                        Text("아직 보관한 카드가 없어요.", fontWeight = FontWeight.Bold)
                        Text("게임에서 푼 퀴즈가 여기에 모여요.", color = C.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardBinder(all: List<QuizCard>) {
    val tabs = remember(all) {
        buildMap {
            put("전체", all)
            put("오답", all.filterNot { it.isCorrect })
            putAll(all.groupBy { it.boardTitle() })
        }
    }
    var selected by rememberSaveable { mutableStateOf("전체") }
    val filter = selected.takeIf { it in tabs } ?: "전체"
    val deck = tabs.getValue(filter)
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            tabs.forEach { (topic, group) ->
                FilterChip(selected = filter == topic, onClick = { selected = topic },
                    label = { Text("$topic (${group.size})", fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(5.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.Blue, selectedLabelColor = C.Cream))
            }
        }
        Column(Modifier.fillMaxWidth().background(C.Cream, RoundedCornerShape(8.dp))
            .border(1.dp, C.Line, RoundedCornerShape(8.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (filter == "전체") "퀴즈 카드 보관함" else "$filter 카드",
                    Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Text("${deck.size}장", color = C.Blue, fontWeight = FontWeight.Bold)
            }
            val stats = if (filter == "오답") all else deck
            val hits = stats.count { it.isCorrect }
            val rate = hits.toFloat() / stats.size
            Row(Modifier.fillMaxWidth().background(C.LightBlue, RoundedCornerShape(6.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (filter == "오답") "전체 정답률" else "퀴즈 정답률", color = C.Muted, fontSize = 13.sp)
                    Text("${(rate * 100).roundToInt()}%", color = C.DeepBlue, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("$hits / ${stats.size} 정답", color = C.Ink, fontSize = 13.sp)
                    LinearProgressIndicator(progress = { rate }, modifier = Modifier.fillMaxWidth(), color = C.Blue, trackColor = C.Cream)
                }
            }
            if (deck.isEmpty()) Text("다시 풀 오답이 없어요.", color = C.Muted)
            else key(filter) {
                val pager = rememberPagerState { deck.size }
                val scope = rememberCoroutineScope()
                HorizontalPager(state = pager, pageSpacing = 10.dp,
                    contentPadding = PaddingValues(end = if (deck.size > 1) 22.dp else 0.dp),
                    key = { deck[it].attemptId }) { index ->
                    val card = deck[index]
                    val icon = card.boardTile()?.icon ?: "deposit"
                    Surface(onClick = { opened = card.attemptId }, color = C.PaleBlue, shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, C.Blue)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${card.stage}단계", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Blue)
                                Text(card.outcome(), color = if (card.isCorrect) C.Blue else MaterialTheme.colorScheme.error,
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.size(68.dp).background(C.LightBlue, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                BoardIcon(icon, C.Blue, Modifier.size(40.dp))
                            }
                            Text(card.boardTitle(), color = C.Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
                            Text(card.question, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis, color = C.Ink)
                            HorizontalDivider(color = C.Line)
                            Text("카드 열기  ›", Modifier.align(Alignment.End), color = C.Blue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${pager.currentPage + 1} / ${deck.size}", Modifier.weight(1f), color = C.DeepBlue, fontWeight = FontWeight.Bold)
                    TextButton(enabled = pager.currentPage > 0, onClick = {
                        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                    }) { Text("‹ 이전") }
                    TextButton(enabled = pager.currentPage < deck.lastIndex, onClick = {
                        scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    }) { Text("다음 ›") }
                }
            }
        }
    }
    opened?.let { id -> all.find { it.attemptId == id }?.let { CardDetails(it) { opened = null } } }
}

private fun QuizCard.boardTile() = tileId.takeIf { it in 0..13 }?.let { quizTile(toBoardTileId(it)) }

private fun QuizCard.boardTitle() = boardTile()?.title ?: when (topic.uppercase()) {
    "STOCK" -> "주식"
    "BOND" -> "채권"
    "MATURITY" -> "만기"
    "COMPOUND" -> "복리"
    "DIVIDEND" -> "배당"
    "DEPOSIT" -> "예금"
    "SAVINGS", "INSTALLMENT" -> "적금"
    "LOAN" -> "금리"
    "ASSET" -> "자산"
    "FUND" -> "펀드"
    else -> topic
}

private fun QuizCard.outcome() = when {
    isCorrect -> "정답"
    isTimeout -> "시간 초과"
    else -> "오답"
}

@Composable
private fun CardDetails(card: QuizCard, close: () -> Unit) {
    TicketDialog("${card.boardTitle()}  ·  ${card.outcome()}", onClose = close, dismissOnClickOutside = true) {
        Text(card.question, fontWeight = FontWeight.Bold, color = C.Ink, fontSize = 17.sp)
        if (card.selectedChoiceId == null) Text("선택한 답이 없어요.", color = C.Muted)
        card.choices.forEach { choice ->
            val right = choice.id == card.correctChoiceId
            val mine = choice.id == card.selectedChoiceId
            val label = when {
                right && mine -> "정답 · 내 선택"
                right -> "정답"
                mine -> "내 선택"
                else -> ""
            }
            Column(Modifier.fillMaxWidth().background(when {
                right -> C.LightBlue
                mine -> MaterialTheme.colorScheme.errorContainer
                else -> C.PaleBlue
            }, RoundedCornerShape(5.dp))
                .then(if (right) Modifier.border(2.dp, C.DeepBlue, RoundedCornerShape(5.dp)) else Modifier)
                .padding(10.dp)) {
                if (label.isNotEmpty()) Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = if (right) C.Blue else MaterialTheme.colorScheme.error)
                Text(choice.text, color = C.Ink)
            }
        }
        Text("핵심 금융 해설", color = C.Blue, fontWeight = FontWeight.Bold)
        Text(card.explanation, color = C.Ink)
        TicketAction("닫기", close, primary = true)
    }
}
