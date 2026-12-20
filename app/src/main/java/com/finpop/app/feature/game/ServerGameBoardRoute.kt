package com.finpop.app.feature.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.finpop.app.ui.FinPopColors
import com.finpop.app.feature.quiz.*
import com.finpop.app.ui.component.ErrorNoticePopup
import com.finpop.app.ui.component.FinPopLoadingScreen
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage
import kotlinx.coroutines.delay

@Composable
private fun ReceiptLine(label: String, gold: Int, change: Boolean = false, total: Boolean = false) {
    val color = when {
        change && gold < 0 -> Color(0xFFB91C1C)
        change -> Color(0xFF047857)
        total -> FinPopColors.DeepBlue
        else -> FinPopColors.Ink
    }
    val amount = (if (change && gold > 0) "+%,d G" else "%,d G").format(java.util.Locale.KOREA, gold)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = if (total) FinPopColors.DeepBlue else FinPopColors.Muted,
            fontWeight = if (total) FontWeight.Bold else FontWeight.Medium)
        Text(amount, color = color, fontWeight = FontWeight.Bold,
            style = if (total) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
    }
}

/** 팀원이 만든 보드와 티켓 팝업에 서버 상태·콜백만 연결합니다. */
@Composable
fun ServerGameBoardRoute(store: GameSessionStore, onExit: () -> Unit, onMessage: (String) -> Unit, onLogout: (() -> Unit)? = null,
    preparingMatch: Boolean = false,
    goldenKeyOverlay: (@Composable (GameGoldenKeyUiState, GameGoldenKeyActions) -> Unit)? = null,
    onNewGame: () -> Unit = { store.startNewGame() },
    onTabSelected: ((com.finpop.app.ui.component.MainTab) -> Unit)? = null) {
    val audio = com.finpop.app.LocalGameAudio.current
    val lifecycle = (LocalContext.current as? LifecycleOwner)?.lifecycle
    DisposableEffect(store, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> store.setForeground(false)
                Lifecycle.Event.ON_START -> store.setForeground(true)
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        if (lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) store.setForeground(true)
        onDispose { lifecycle?.removeObserver(observer); store.setForeground(false) }
    }
    val ui by store.state.collectAsState()
    if (preparingMatch) {
        // Keep the lifecycle observer active for abandonment and recovery, but never advance the previous board.
        BackHandler(onBack = onExit)
        FinPopLoadingScreen(message = "새 대결을 준비하고 있어요.", onExit = onExit)
        SessionError(ui, store, onExit)
        return
    }
    val game = ui.game
    var goldenNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val goldenEvent = game?.pendingEvent
    LaunchedEffect(goldenEvent?.eventInstanceId, goldenEvent?.deadlineAt, ui.foreground, ui.busy, ui.error, game?.status) {
        if (goldenEvent != null && game.currentPlayerId == "P1" && game.status == "ACTIVE" && ui.foreground) {
            while (true) {
                goldenNow = System.currentTimeMillis()
                val seconds = ui.goldenKeyUiState(goldenNow)?.secondsRemaining
                if (seconds == 0) {
                    if (!ui.busy && ui.error == null && ui.pending == null) store.timeoutGoldenEvent()
                    break
                }
                delay(200)
            }
        }
    }
    var collapsed by remember(game?.pendingQuiz?.attemptId ?: game?.lastQuizResult?.attemptId) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmAbandon by remember { mutableStateOf(false) }
    var hideFinished by remember(game?.gameId) { mutableStateOf(false) }
    var confirmedPayment by rememberSaveable(game?.gameId) { mutableStateOf<String?>(null) }
    val quiz = game?.pendingQuiz
    var seconds by remember(quiz?.attemptId) { mutableIntStateOf(20) }
    var timeoutSent by remember(quiz?.attemptId) { mutableStateOf(false) }
    LaunchedEffect(quiz?.attemptId, quiz?.deadlineAt, game?.status, ui.foreground, ui.clockOffsetMillis, ui.busy, ui.error) {
        if (ui.error != null) timeoutSent = false
        if (quiz != null && game.currentPlayerId == "P1" && game.status == "ACTIVE" && ui.foreground) {
            while (true) {
                seconds = quizSecondsRemaining(quiz.deadlineAt, ui.clockOffsetMillis, System.currentTimeMillis())
                if (seconds <= 0) {
                    if (!ui.busy && ui.error == null && ui.pending == null && !timeoutSent) {
                        timeoutSent = true
                        store.timeout()
                    }
                    break
                }
                delay(200)
            }
        }
    }
    LaunchedEffect(game?.gameId, game?.stateVersion, ui.busy, ui.error,
        ui.acknowledgedAiResult, ui.finishAfterPurchase, ui.foreground, ui.initiativeResult, ui.acknowledgedGoldenEvent, ui.startReward,
        ui.aiPurchasedTileId, showMenu) {
        if (game?.currentPlayerId == "P2" && game.phase == "TURN_REVIEW") {
            if (showMenu) return@LaunchedEffect
            delay(ui.aiReviewMillis())
        }
        store.advance()
    }
    LaunchedEffect(ui.initiativeResult, ui.initiativeSecondsRemaining, ui.foreground, ui.busy, ui.error, game?.status) {
        if (ui.initiativeResult != null && ui.foreground && !ui.busy && ui.error == null && game?.status == "ACTIVE") {
            delay(1000)
            store.tickInitiative()
        }
    }
    if (game?.phase == "FINISHED" && !hideFinished && !ui.busy && ui.error == null) {
        GameResultScreen(
            game = game,
            onLobby = { hideFinished = true; onNewGame() },
            onBoard = { hideFinished = true },
        )
        return
    }
    BackHandler {
        if (game?.phase == "FINISHED") hideFinished = false else showMenu = true
    }
    if (game == null) {
        if (ui.error == null) {
            FinPopLoadingScreen(
                message = if (ui.recovering) "저장된 대결을 확인하고 있어요." else "AI 대결을 준비하고 있어요.",
                onExit = onExit,
            )
        }
    } else {
        val result = game.lastQuizResult
        val waitingForMovement = ui.rolling || ui.animatedPosition != null || ui.recovering || game.status != "ACTIVE"
        val startReward = ui.startReward?.takeIf { !waitingForMovement && !ui.busy && ui.error == null && !showMenu }
        val userQuestion = quiz?.takeIf { game.currentPlayerId == "P1" && game.phase == "QUIZ_OPEN" && !waitingForMovement }
        val userResult = result?.takeIf { it.playerId == "P1" && game.currentPlayerId == "P1" &&
            game.phase in setOf("PURCHASE_PENDING", "TURN_REVIEW") && !waitingForMovement }
        val aiResult = result?.takeIf { it.playerId == "P2" &&
            game.phase in setOf("PURCHASE_PENDING", "TURN_REVIEW") &&
            it.attemptId != ui.acknowledgedAiResult && !waitingForMovement }
        val tile = when {
            userQuestion != null -> quizTile(toBoardTileId(userQuestion.tileId))
            userResult != null -> quizTile(toBoardTileId(game.player("P1").position))
            else -> null
        }
        val aiTile = if (aiResult != null) quizTile(toBoardTileId(game.player("P2").position)) else null
        val paymentResult = (userResult ?: aiResult)?.takeIf {
            it.attemptId != confirmedPayment && (it.payment?.amount ?: 0) > 0
        }
        val payment = paymentResult?.payment
        val showPayment = payment != null && ui.startReward == null && !ui.busy && ui.error == null && !showMenu
        val card = when {
            userQuestion != null -> TileQuizUiState(userQuestion.attemptId, userQuestion.question,
                userQuestion.choices, userQuestion.stage, QuizPage.Question, secondsRemaining = seconds,
                hint = userQuestion.hint)
            userResult != null -> TileQuizUiState(userResult.attemptId, userResult.question,
                userResult.choices, game.quizStage,
                if (userResult.resolution == "CORRECT") QuizPage.Correct else QuizPage.Incorrect,
                selectedChoiceId = userResult.selectedChoiceId, correctChoiceId = userResult.correctChoiceId,
                explanation = userResult.explanation, timedOut = userResult.resolution == "TIMEOUT",
                purchaseAvailable = game.phase == "PURCHASE_PENDING",
                purchasePrice = game.pendingPurchase?.price,
                abilityText = abilityRewardText(userResult.abilityEvents))
            else -> null
        }
        val initiativeOpen = !ui.recovering && game.status == "ACTIVE" && (game.phase == "INITIATIVE_PENDING" || ui.initiativeResult != null)
        val goldenState = ui.goldenKeyUiState(goldenNow)
        val aiIsland = ui.islandPopupStage("P2") == IslandPopupStage.Arrival
        val islandStage = if (aiIsland) IslandPopupStage.Arrival else ui.islandPopupStage()
        val hasPopup = payment != null || ui.startReward != null || islandStage != null || goldenState != null || initiativeOpen || card != null || aiResult != null || ui.error != null || showMenu
        MainGameBoardScreen(
            state = game.toFinalBoardState(ui).copy(canRollDice = game.toFinalBoardState(ui).canRollDice && !hasPopup),
            onMenuClick = {
                if (game.phase == "FINISHED") hideFinished = false else showMenu = true
            },
            onTabSelected = { tab ->
                if (!hasPopup && tab != com.finpop.app.ui.component.MainTab.Board) {
                    onTabSelected?.invoke(tab) ?: onMessage("해당 화면은 준비 중입니다.")
                }
            },
            onRollDice = { audio.roll(); store.roll() },
            onTileClick = { if (!hasPopup) onMessage("칸 상세 화면은 준비 중입니다.") },
            onPurchaseAnimationFinished = store::purchaseAnimationFinished,
            blurBoard = goldenState != null || ui.error != null || showMenu || game.status == "PAUSED" || startReward != null || showPayment || islandStage != null || initiativeOpen || ((card != null || aiResult != null) && !collapsed),
            overlay = {
                if (islandStage != null && ui.startReward == null && ui.error == null && !showMenu && !confirmAbandon) {
                    val enabled = !ui.busy && ui.foreground && ui.pending == null
                    val resting = islandStage == IslandPopupStage.Rest
                    val willRest = game.player(if (aiIsland) "P2" else "P1").islandWaitTurns > 0
                    val confirm = {
                        if (enabled) {
                            when {
                                aiIsland -> store.confirmAiIslandArrival()
                                resting -> store.skipIsland()
                                else -> store.finishUserResult()
                            }
                        }
                    }
                    SpecialTilePopup(SpecialTileEvent.Island, onConfirm = confirm, onClose = {},
                        enabled = enabled, dismissible = false, ai = aiIsland,
                        islandStatus = if (resting || willRest) "1턴 대기" else "무인도 도착",
                        islandDescription = when {
                            aiIsland && willRest -> "AI가 무인도에 도착해 다음 차례에 한 턴 쉬어요."
                            aiIsland -> "AI가 무인도에 도착했어요. 남은 차례가 없어 추가 휴식은 없어요."
                            resting -> "이번 차례는 이동 없이 1턴을 소비합니다."
                            willRest -> "무인도에 도착했습니다. 현재 차례를 마치고 다음 내 차례에 1턴 쉽니다."
                            else -> "무인도에 도착했습니다. 남은 차례가 없어 추가 휴식은 없습니다."
                        },
                        confirmLabel = if (aiIsland) "확인하고 계속하기" else if (resting) "휴식 확인하고 턴 넘기기" else "도착 확인하고 차례 마치기")
                }
                // 팀원 티켓 디자인에 서버 상태와 콜백을 전달합니다.
                if (goldenState != null && ui.startReward == null && ui.error == null && !showMenu) {
                    val actions = GameGoldenKeyActions(store::chooseGoldenTarget, store::acknowledgeGoldenEvent)
                    if (goldenKeyOverlay != null) goldenKeyOverlay(goldenState, actions)
                    else ServerGoldenKeyPopup(goldenState, actions)
                }
                when {
                    ui.startReward != null || payment != null -> Unit
                    card != null && tile != null -> TileQuizPopup(
                        tile = tile, card = card, gold = game.player("P1").gameGold,
                        canAcquire = game.pendingPurchase != null, collapsed = collapsed,
                        onToggleCollapsed = { collapsed = !collapsed }, onSubmit = store::answer,
                        onAcquire = store::buy, onFinish = store::finishUserResult, busy = ui.busy || ui.pending != null || ui.error != null)
                    aiResult != null && aiTile != null -> AiQuizResultPopup(aiTile,
                        aiResult.resolution == "CORRECT", store::acknowledgeAiResult,
                        busy = ui.busy || ui.error != null, timedOut = aiResult.resolution == "TIMEOUT")
                }
                if (ui.busy && card == null && aiResult == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            },
        )
        if (showPayment) {
            val paying = payment.fromPlayerId == "P1"
            val territory = (if (paying) tile else aiTile)?.title
            val message = if (paying) "AI 뱅커의 영토에 도착해 통행료를 지불했어요."
                else "AI 뱅커가 내 영토에 도착해 통행료를 받았어요."
            val currentGold = game.player("P1").gameGold
            val toll = if (paying) -payment.amount else payment.amount
            val bonus = paymentResult.abilityEvents.filter { it.playerId == "P1" }.sumOf { it.amount }
            val previousGold = currentGold - toll - bonus
            val title = if (paying) "통행료 지불" else "통행료 수령"
            TicketDialog(if (territory.isNullOrBlank()) title else "$title - $territory") {
                TicketMessage(message)
                ReceiptLine("이전 잔액", previousGold)
                ReceiptLine(title, toll, change = true)
                if (bonus != 0) ReceiptLine("캐릭터 보상", bonus, change = true)
                HorizontalDivider(color = FinPopColors.Line)
                ReceiptLine("현재 잔액", currentGold, total = true)
                TicketAction("확인", { confirmedPayment = paymentResult.attemptId }, primary = true)
            }
        }
        if (startReward != null) {
            LaunchedEffect(startReward) {
                delay(3000)
                store.dismissStartReward()
            }
            RewardTicket(
                goldenKey = false, ai = startReward.playerId == "P2",
                amount = startReward.amount, onConfirm = store::dismissStartReward,
            )
        }
        if (initiativeOpen && ui.error == null) {
            GameInitiativePopup(result = ui.initiativeResult, seconds = ui.initiativeSecondsRemaining,
                enabled = !ui.busy && ui.foreground && ui.pending == null, onStart = store::enterBoard)
        }
        if (ui.startReward == null && !waitingForMovement && !game.isOwnTileArrival() && islandStage == null && game.phase == "TURN_REVIEW" && game.currentPlayerId == "P1" && result == null && game.lastEventResult == null && ui.error == null && game.status == "ACTIVE") {
            if (ui.foreground && !ui.busy && ui.pending == null && !ui.finishAfterPurchase) {
                LaunchedEffect(game.gameId, game.currentTurnId) {
                    store.finishUserResult()
                }
            }
        }
    }
    val canControl = !ui.busy && ui.foreground && ui.pending == null && ui.error == null
    if (game?.status == "PAUSED" && !confirmAbandon && ui.error == null) {
        val resume = { showMenu = false; store.resumeGame() }
        TicketDialog("대결 일시정지", onClose = resume.takeIf { canControl }) {
            SoundAndRules()
            Text("상단의 ×를 누르면 대결이 재개돼요.", color = FinPopColors.Muted,
                style = MaterialTheme.typography.bodySmall)
            MatchMenuActions(
                showLogout = onLogout != null,
                onLogout = onLogout,
                onAbandon = { confirmAbandon = true },
                onLobby = onExit,
                enabled = canControl,
            )
        }
    }
    if (game?.status == "ABANDONED" && ui.error == null) {
        TicketDialog("대결을 포기했습니다") {
            TicketMessage("이 대결의 보상과 완료 횟수는 지급되지 않습니다.")
            TicketAction("새 대결", store::startNewGame, primary = true, enabled = canControl)
            TicketAction("대기방으로", onExit, enabled = canControl)
        }
    }
    if (showMenu && game?.status != "PAUSED" && !confirmAbandon) {
        GameMenuPopup(
            onClose = { showMenu = false },
            onPause = if (canControl && game?.status == "ACTIVE") ({
                showMenu = false
                store.pauseGame()
            }) else null,
            onAbandon = if (canControl && game?.status == "ACTIVE") ({ confirmAbandon = true }) else null,
            onLogout = if (canControl && onLogout != null) ({
                showMenu = false
                onLogout()
            }) else null,
            showLogout = onLogout != null,
        )
    }
    if (confirmAbandon) {
        TicketDialog("대결을 포기할까요?", onClose = { confirmAbandon = false }) {
            TicketMessage("포기하면 다시 이어갈 수 없고 대결 보상도 지급되지 않습니다.")
            TicketAction("포기하기", {
                confirmAbandon = false
                showMenu = false
                store.abandonGame()
            }, primary = true, enabled = canControl, danger = true)
            TicketAction("취소", { confirmAbandon = false })
        }
    }
    SessionError(ui, store, onExit)
}

@Composable
private fun SessionError(ui: GameSessionUi, store: GameSessionStore, onExit: () -> Unit) {
    ui.error?.let { message ->
        ErrorNoticePopup(
            title = "게임 요청을 처리하지 못했어요",
            message = message,
            retryLabel = "다시 시도",
            onRetry = store::retry,
            retryEnabled = !ui.busy,
            secondaryLabel = "대기방으로",
            onSecondary = onExit,
        )
    }
}
