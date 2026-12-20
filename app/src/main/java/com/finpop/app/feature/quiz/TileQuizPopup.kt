package com.finpop.app.feature.quiz

import com.finpop.app.ui.FinPopColors
import com.finpop.app.ui.component.PopupTicketFrame
import com.finpop.app.ui.component.TicketBlue
import com.finpop.app.ui.component.TicketInk
import com.finpop.app.ui.component.TicketLine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import com.finpop.app.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.feature.game.BoardIcon
import com.finpop.app.feature.game.GameBoardUiState
import com.finpop.app.feature.game.MainGameBoardScreen
import com.finpop.app.feature.game.QuizTile
import com.finpop.app.feature.game.quizTile
import com.finpop.app.data.game.remote.ServerChoice
import java.text.NumberFormat
import java.util.Locale

private val Blue = FinPopColors.Blue
private val Ink = FinPopColors.Ink
private val Muted = FinPopColors.Muted
private val Paper = FinPopColors.PaleBlue
private val Tint = FinPopColors.PaleBlue
private val Line = FinPopColors.Line
private val Red = Color(0xFFB91C1C)
private val IncorrectInk = Color(0xFF884739)
private val IncorrectPaper = Color(0xFFF5E5DE)
private val IncorrectLine = Color(0xFFCEA193)
private val Green = Color(0xFF047857)
internal val TicketGold = Color(0xFFFFB51B)
private val Corners = RoundedCornerShape(5.dp)

// Preview 전용 예시입니다. 실제 게임에서는 서버 상태를 전달합니다.
private const val PreviewQuestion = "정기예금을 만기 전에 해지하면 일반적으로 어떻게 될까?"
private val PreviewAnswers = listOf(
    "약정 이자보다 낮은 이자를 받는다",
    "약정 이자의 두 배를 받는다",
    "원금을 받을 수 없다",
    "다음 달에 자동으로 재가입된다",
)
private const val PreviewHint = "예금 해지에는 만기 해지와 중도 해지가 있으며, 만기 해지 시 약정했던 이율과 기간에 따른 전체 이자가 지급됩니다. 중도 해지 시에는 약정한 금리보다 낮은 중도해지이율이 적용되어 이자 수익이 크게 줄어듭니다. 보통 가입 기간을 오래 채울수록 높은 비율의 중도해지 이율이 적용됩니다."
private const val PreviewExplanation = "정기예금을 만기 전에 중도해지하면 원래 약정했던 정상 이율 대신 중도해지 이율(패널티 금리)이 적용되어 이자 수익이 대폭 감소합니다. 따라서 정기예금은 계획된 만기까지 유지하는 것이 가장 유리합니다."

internal enum class QuizPage { Question, Correct, Incorrect }

@Composable
internal fun TileQuizPopup(
    tile: QuizTile,
    card: TileQuizUiState,
    gold: Int,
    canAcquire: Boolean,
    collapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    onAcquire: () -> Unit,
    onFinish: () -> Unit,
    onSubmit: (Int) -> Unit,
    busy: Boolean = false,
) {
    val price = card.purchasePrice ?: tile.price
    val page = card.page
    val seconds = card.secondsRemaining
    var selection by rememberSaveable(card.attemptId) { mutableStateOf(card.selectedChoiceId) }
    BackHandler {
        if (collapsed || page == QuizPage.Question) onToggleCollapsed()
        else if (!busy) onFinish()
    }

    val correct = page == QuizPage.Correct
    val failed = page == QuizPage.Incorrect
    val balance = NumberFormat.getIntegerInstance(Locale.KOREA).format(gold)
    QuizTicket("금융 퀴즈", collapsed) {
            Column(Modifier.fillMaxWidth().background(Blue)) {
                if (!collapsed) {
                    Column(Modifier.fillMaxWidth().padding(
                        start = 13.dp, end = 13.dp,
                        top = if (correct) 0.dp else 12.dp,
                        bottom = if (correct) 10.dp else 12.dp,
                    ),
                        verticalArrangement = Arrangement.spacedBy(if (correct) 2.dp else 8.dp)) {
                        if (!correct) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            when (page) {
                                QuizPage.Question -> Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    QuizLabel("STAGE " + card.stage.toString().padStart(2, '0'), Ink, Color(0xFFDDE7FF))
                                    Text("FINANCIAL QUIZ CARD", color = Color.White,
                                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                }
                                QuizPage.Correct -> Unit
                                QuizPage.Incorrect -> QuizLabel("⊗ STAGE " + card.stage.toString().padStart(2, '0') + " // 오답", IncorrectInk, IncorrectPaper)
                            }
                            if (page == QuizPage.Question) {
                                QuizLabel("◴ 00:%02d".format(Locale.ROOT, seconds), Ink, TicketGold, Modifier.clip(CircleShape))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(36.dp).background(FinPopColors.Cream, Corners), contentAlignment = Alignment.Center) {
                                BoardIcon(tile.icon, Blue, Modifier.size(25.dp))
                            }
                            Text(tile.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                            Text(tile.icon.uppercase(Locale.ROOT) + if (page == QuizPage.Question) "" else " // TILE ${tile.number}",
                                modifier = Modifier.weight(1f), maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            if (correct) QuizWindowButton(collapsed = false, onClick = onToggleCollapsed)
                        }
                        if (correct) QuizLabel("●  보유 코인  $balance G", Blue, Color.White, Modifier.clip(CircleShape))
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("퀴즈 결과", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold)
                        QuizWindowButton(collapsed = true, onClick = onToggleCollapsed)
                    }
                }
            }
            if (collapsed) return@QuizTicket

            Row(Modifier.fillMaxWidth().background(Tint).padding(horizontal = 13.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TicketText("SEC: BANK-${tile.number} // ADMIT FIN-POP")
                Barcode(Modifier.weight(1f).height(6.dp))
                TicketText("VALID TICKET")
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failed) {
                    Column(Modifier.fillMaxWidth().background(IncorrectPaper, Corners)
                        .border(1.dp, IncorrectLine, Corners).padding(10.dp)) {
                        Text(if (card.timedOut) "시간이 초과됐어요!" else "⊗  아쉬워요! 오답입니다",
                            color = IncorrectInk, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        Body(if (card.timedOut) "제한 시간 안에 답변을 제출하지 못했습니다." else "선택한 답변이 맞지 않아 타일을 획득하지 못했습니다.")
                    }
                }
                Column(Modifier.fillMaxWidth().background(Tint, Corners).border(1.dp, Line, Corners).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (page == QuizPage.Question) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            QuizLabel("◇ 기초 금융 상식", Blue, Color.White)
                            QuizLabel("난이도 ★☆☆", Muted, Tint)
                        }
                    } else if (correct) {
                        QuizLabel("✓ 정답", Color.White, Blue)
                    }
                    Text("Q. " + card.question, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 21.sp)
                    if (page == QuizPage.Question) {
                        card.hint?.takeIf { it.isNotBlank() }?.let { Body(it) }
                    } else {
                        card.choices.firstOrNull { it.id == card.correctChoiceId }?.let {
                            AnswerRow(it, selected = true, onSelect = null, showCorrectLabel = failed)
                        }
                        if (correct) Box(Modifier.background(Paper, Corners).padding(8.dp)) { Body(card.explanation.orEmpty()) }
                    }
                }

                card.abilityText?.let { Body(it) }
                when (page) {
                    QuizPage.Question -> {
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            card.choices.forEach { choice ->
                                AnswerRow(choice, selection == choice.id,
                                    if (busy || seconds <= 0) null else ({ selection = choice.id }))
                            }
                        }
                        QuizButton(if (busy) "답변 처리 중…" else "정답 제출하기 (SUBMIT)",
                            filled = true, enabled = selection != null && seconds > 0 && !busy) {
                            selection?.let(onSubmit)
                        }
                        QuizButton("⌃  보드 보기 (접기)", filled = false, onClick = onToggleCollapsed)
                    }
                    QuizPage.Correct -> {
                        if (card.purchaseAvailable) {
                        Column(Modifier.fillMaxWidth().background(FinPopColors.Cream, Corners)
                            .border(2.dp, Ink, Corners).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("타일 인수 결정", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Row(Modifier.fillMaxWidth().background(Tint, Corners).padding(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Body("타일 인수 비용")
                                    Text("${price} G", color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                    Body("보유 $balance G")
                                }
                                Column(Modifier.weight(1f)) {
                                    Body("방문 금액")
                                    Text("${tile.price / 2}~${price} G", color = Green, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                }
                            }
                            if (!canAcquire) Body("이미 소유자가 있는 타일입니다.")
                            else if (gold < price) Body("보유 코인이 부족합니다.")
                            QuizButton("인수하기 (${price} G 지불)", filled = true,
                                enabled = canAcquire && gold >= price && !busy, onClick = onAcquire)
                            QuizButton("↪  건너뛰기 (패스)", filled = false, enabled = !busy, onClick = onFinish)
                        }
                        } else {
                            QuizButton("→  확인하고 턴 넘기기", filled = true, enabled = !busy, onClick = onFinish)
                        }
                    }
                    QuizPage.Incorrect -> {
                        Column(Modifier.fillMaxWidth().background(FinPopColors.Cream, Corners)
                            .border(1.dp, Line, Corners).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("💡 핵심 금융 해설", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Body(card.explanation.orEmpty())
                        }
                        QuizButton("→  확인하고 턴 넘기기", filled = true, enabled = !busy, onClick = onFinish)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Barcode(Modifier.width(70.dp).height(12.dp))
                Box(Modifier.weight(1f)) { TicketText(if (correct) "*TILE-DEED*" else "*QUIZ-FINPOP-PASS*") }
                val stamp = when {
                    failed -> "STAMP: INCORRECT"
                    correct && canAcquire -> "LAND STATUS: AVAILABLE"
                    correct -> "LAND STATUS: OWNED"
                    else -> "STAMP: APPROVED"
                }
                TicketText(stamp, if (failed) IncorrectInk else if (correct) Green else Muted)
            }
    }
}

@Composable
internal fun QuizTicket(title: String, collapsed: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(if (collapsed) Color.Transparent else Ink.copy(alpha = 0.58f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = if (collapsed) Alignment.TopCenter else Alignment.Center,
    ) {
        PopupTicketFrame(title, Modifier.widthIn(max = 348.dp).fillMaxWidth(),
            showNotches = !collapsed, content = content)
    }
}

@Composable
internal fun AiPopcornPortrait(happy: Boolean, tint: Color, accent: Color, neutral: Boolean = false) {
    val portrait = when {
        neutral -> R.drawable.popbot_idle
        happy -> R.drawable.popbot_happy
        else -> R.drawable.popbot_sad
    }
    Box(Modifier.size(width = 198.dp, height = 140.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val dot = if (happy) TicketGold else FinPopColors.Sky
            drawCircle(dot, 4.dp.toPx(), Offset(size.width * .10f, size.height * .36f))
            drawCircle(dot, 3.dp.toPx(), Offset(size.width * .91f, size.height * .63f))
            drawCircle(accent.copy(alpha = .32f), 2.dp.toPx(), Offset(size.width * .14f, size.height * .69f))
        }
        if (happy) {
            Text("✦", Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 10.dp),
                color = TicketGold, fontSize = 25.sp)
        }
        Image(
            painter = painterResource(portrait),
            contentDescription = "AI 뱅커",
            modifier = Modifier.size(132.dp).clip(CircleShape).background(tint)
                .border(2.dp, accent.copy(alpha = .25f), CircleShape).padding(8.dp),
        )
    }
}

@Composable
internal fun AiQuizResultPopup(tile: QuizTile, correct: Boolean, onConfirm: () -> Unit, busy: Boolean = false, timedOut: Boolean = false) {
    val success = correct && !timedOut
    val accent = if (success) Green else IncorrectInk
    val tint = if (success) Color(0xFFDCF7EE) else Color(0xFFFFE9E1)
    val message = when {
        timedOut -> "시간 초과"
        success -> "퀴즈 성공!"
        else -> "퀴즈 실패"
    }
    BackHandler { if (!busy) onConfirm() }
    QuizTicket("AI 퀴즈 결과") {
        Row(
            Modifier.fillMaxWidth().background(Blue).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("AI 퀴즈 결과", Modifier.weight(1f), color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold)
            Row(Modifier.background(FinPopColors.Cream, RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                BoardIcon(tile.icon, Blue, Modifier.size(19.dp))
                Text(tile.title, color = Blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AiPopcornPortrait(success, tint, accent)
            Spacer(Modifier.height(8.dp))
            Text(message, color = accent, fontSize = 26.sp, fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            QuizButton("확인", filled = true, enabled = !busy, onClick = onConfirm)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Barcode(Modifier.width(52.dp).height(10.dp))
                TicketText("TILE ${tile.number}")
            }
        }
    }
}

@Preview(name = "04 AI 퀴즈 성공", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun AiQuizSuccessPreview() = AiQuizResultPreview(correct = true)

@Preview(name = "05 AI 퀴즈 실패", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun AiQuizFailurePreview() = AiQuizResultPreview(correct = false)

@Composable
private fun AiQuizResultPreview(correct: Boolean) {
    val tile = checkNotNull(quizTile(1))
    MaterialTheme {
        MainGameBoardScreen(
            onMenuClick = {},
            onTabSelected = {},
            onRollDice = {},
            onTileClick = {},
            state = GameBoardUiState(aiPosition = tile.id, canRollDice = false,
                currentPlayerId = com.finpop.app.feature.game.GameBoardPlayerId.P2),
            blurBoard = true,
            overlay = { AiQuizResultPopup(tile, correct, onConfirm = {}) },
        )
    }
}

@Preview(name = "01 퀴즈 문제", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun QuizQuestionPreview() = QuizBoardPreview(QuizPage.Question)

@Preview(name = "02 정답과 타일 인수", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun QuizCorrectPreview() = QuizBoardPreview(QuizPage.Correct)

@Preview(name = "03 오답과 해설", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun QuizIncorrectPreview() = QuizBoardPreview(QuizPage.Incorrect)

@Composable
private fun QuizBoardPreview(page: QuizPage) {
    val deposit = checkNotNull(quizTile(1))
    val boardState = GameBoardUiState(playerPosition = deposit.id, canRollDice = false)
    var collapsed by remember { mutableStateOf(false) }
    MaterialTheme {
        MainGameBoardScreen(
            onMenuClick = {},
            onTabSelected = {},
            onRollDice = {},
            onTileClick = {},
            state = boardState,
            blurBoard = !collapsed,
            overlay = {
                TileQuizPopup(
                    tile = deposit,
                    gold = boardState.playerGold,
                    canAcquire = true,
                    collapsed = collapsed,
                    onToggleCollapsed = { collapsed = !collapsed },
                    onAcquire = {},
                    onFinish = {},
                    card = TileQuizUiState("preview", PreviewQuestion,
                        PreviewAnswers.mapIndexed { index, text -> ServerChoice(index + 1, text) }, 1, page,
                        hint = PreviewHint, selectedChoiceId = 1,
                        correctChoiceId = if (page == QuizPage.Question) null else 1,
                        explanation = if (page == QuizPage.Question) null else PreviewExplanation,
                        purchaseAvailable = page == QuizPage.Correct),
                    onSubmit = {},
                )
            },
        )
    }
}

@Composable
private fun QuizWindowButton(collapsed: Boolean, onClick: () -> Unit) {
    val label = if (collapsed) "퀴즈 결과 펼치기" else "퀴즈 결과 접고 보드 보기"
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp), contentDescription = label) {
            val stroke = 2.dp.toPx()
            if (collapsed) {
                drawRect(Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            } else {
                drawLine(Color.White, Offset(0f, center.y), Offset(size.width, center.y), stroke)
            }
        }
    }
}

@Composable
private fun QuizLabel(text: String, color: Color, background: Color, modifier: Modifier = Modifier) {
    Text(text, modifier.background(background, Corners).padding(horizontal = 6.dp, vertical = 3.dp),
        color = color, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 14.sp)
}

@Composable
private fun Body(text: String) {
    Text(text, color = Muted, fontSize = 14.sp, lineHeight = 18.sp)
}

@Composable
private fun TicketText(text: String, color: Color = Muted) {
    Text(text, color = color, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp)
}

@Composable
internal fun Barcode(modifier: Modifier) {
    Canvas(modifier) {
        val widths = listOf(2, 1, 3, 1, 2, 4, 1, 2, 3, 1, 2, 1, 4, 2, 1, 3, 2)
        val unit = size.width / (widths.sum() + widths.lastIndex)
        var x = 0f
        widths.forEach { width ->
            drawRect(Ink, Offset(x, 0f), Size(width * unit, size.height))
            x += (width + 1) * unit
        }
    }
}

@Composable
private fun AnswerRow(choice: ServerChoice, selected: Boolean, onSelect: (() -> Unit)?, showCorrectLabel: Boolean = false) {
    val selectionModifier = if (onSelect == null) Modifier else
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)
    Row(Modifier.fillMaxWidth().clip(Corners).background(if (selected) FinPopColors.LightBlue else FinPopColors.Cream)
        .border(1.dp, if (selected) Blue.copy(alpha = 0.55f) else Line, Corners)
        .then(selectionModifier).heightIn(min = if (onSelect == null) 40.dp else 44.dp).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuizLabel(if (showCorrectLabel) "정답" else choice.id.toString(),
            if (selected) Color.White else Ink, if (selected) Blue else Line,
            if (showCorrectLabel) Modifier else Modifier.clip(CircleShape))
        Text(choice.text, Modifier.weight(1f), color = if (selected) Blue else Ink, fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium, lineHeight = 19.sp)
        Text(if (selected) "✓" else "○", color = if (selected) Blue else Line, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun QuizButton(
    text: String, filled: Boolean, enabled: Boolean = true, accent: Color = TicketBlue, onClick: () -> Unit,
) {
    val background = if (filled && enabled) accent else Tint
    Text(text, Modifier.fillMaxWidth().clip(Corners).background(background)
        .border(1.dp, if (filled && enabled) TicketInk else TicketLine, Corners)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = if (filled) 13.dp else 10.dp),
        color = if (filled && enabled) Color.White else Muted,
        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, fontSize = if (filled) 19.sp else 15.sp)
}

internal enum class SpecialTileEvent { GoldenKey, TerritorySeizure, Island }

internal const val GoldenKeyBonus = 350

internal fun specialTileEvent(tileId: Int): SpecialTileEvent? = when (tileId) {
    3 -> SpecialTileEvent.GoldenKey
    10 -> SpecialTileEvent.TerritorySeizure
    0 -> SpecialTileEvent.Island
    else -> null
}

@Composable
internal fun SpecialTilePopup(event: SpecialTileEvent, onConfirm: () -> Unit, onClose: () -> Unit,
    enabled: Boolean = true, islandStatus: String = "1턴 대기", islandDescription: String? = null,
    confirmLabel: String? = null, dismissible: Boolean = true, ai: Boolean = false) {
    val key = event == SpecialTileEvent.GoldenKey
    val title = if (key) "황금열쇠" else "무인도"
    val accent = if (key) Blue else Green
    EventTicket(
        title = title,
        subtitle = if (key) "SPECIAL MARKET PASS NO. 704" else "ISLAND TICKET NO. 01",
        stamp = if (key) "*GOLD-KEY-2026*" else "*ISLAND-REST-2026*",
        headerColor = if (key) Color(0xFF0633A3) else Color(0xFF079669),
        icon = if (key) "key" else "island",
        iconBackground = if (key) TicketGold else Color.White,
        iconColor = if (key) Ink else Green,
        onClose = { if (enabled && dismissible) onClose() },
        showClose = enabled && dismissible,
    ) {
        if (ai) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AiPopcornPortrait(false, Color(0xFFDCF7EE), Green)
                Text("AI 무인도 도착", color = Green, fontSize = 23.sp, fontWeight = FontWeight.Black)
            }
        }
        Column(
            Modifier.fillMaxWidth().background(FinPopColors.PaleBlue, Corners).padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TicketText(if (key) "IMMEDIATE BONUS" else "EVENT STATUS")
                if (key) TicketText("INSTANT PAYOUT", Green)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (key) "+$GoldenKeyBonus" else islandStatus,
                    color = accent, fontSize = 32.sp, fontWeight = FontWeight.Black)
                Text(if (key) "G (골드)" else "(무인도 표류)",
                    color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        }
        if (!key && islandDescription != null) Text(islandDescription, color = Muted, fontSize = 13.sp)
        QuizButton(
            confirmLabel ?: if (key) "이벤트 혜택 받기" else "휴식 확인하고 턴 넘기기",
            filled = true, accent = accent, enabled = enabled, onClick = onConfirm,
        )
        if (dismissible) QuizButton("보드판으로 복귀", filled = false, enabled = enabled, onClick = onClose)
    }
}

@Composable
internal fun EventTicket(
    title: String,
    subtitle: String,
    stamp: String,
    onClose: () -> Unit,
    headerColor: Color = TicketBlue,
    icon: String = "key",
    iconBackground: Color = TicketGold,
    iconColor: Color = Ink,
    showClose: Boolean = true,
    stampCaption: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)

    QuizTicket(title) {
        Row(
            Modifier.fillMaxWidth().background(headerColor)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                Modifier.size(48.dp).background(iconBackground, Corners),
                contentAlignment = Alignment.Center,
            ) {
                BoardIcon(icon, iconColor, Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
                TicketText(subtitle, Color.White)
            }
            if (showClose) Box(
                Modifier.size(42.dp).clickable(role = Role.Button, onClickLabel = "닫기", onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(32.dp).background(FinPopColors.Cream, Corners), contentAlignment = Alignment.Center) {
                    Text("×", color = Ink, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Tint).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.weight(1f).height(2.dp).background(Line))
            TicketText("✂ TEAR HERE ✂")
            Box(Modifier.weight(1f).height(2.dp).background(Line))
        }
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
            if (stampCaption == null) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Barcode(Modifier.width(116.dp).height(22.dp))
                    Spacer(Modifier.weight(1f))
                    TicketText(stamp)
                }
            } else {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                Row(
                    Modifier.fillMaxWidth().background(Tint, Corners).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TicketText(stamp, Ink)
                        TicketText(stampCaption)
                    }
                    Barcode(Modifier.width(74.dp).height(22.dp))
                }
            }
        }
    }
}

@Preview(name = "06 황금열쇠", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun GoldenKeyPreview() = SpecialTilePreview(SpecialTileEvent.GoldenKey, tileId = 3)

@Preview(name = "07 무인도", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun IslandPreview() = SpecialTilePreview(SpecialTileEvent.Island, tileId = 0)

@Composable
private fun SpecialTilePreview(event: SpecialTileEvent, tileId: Int) {
    MaterialTheme {
        MainGameBoardScreen(
            onMenuClick = {}, onTabSelected = {}, onRollDice = {}, onTileClick = {},
            state = GameBoardUiState(playerPosition = tileId, canRollDice = false),
            blurBoard = true,
            overlay = { SpecialTilePopup(event, onConfirm = {}, onClose = {}) },
        )
    }
}
