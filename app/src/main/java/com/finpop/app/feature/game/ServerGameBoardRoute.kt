package com.finpop.app.feature.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.finpop.app.feature.quiz.*
import kotlinx.coroutines.delay

/** 팀원이 만든 보드와 티켓 팝업에 서버 상태·콜백만 연결합니다. */
@Composable
fun ServerGameBoardRoute(store: GameSessionStore, onExit: () -> Unit, onMessage: (String) -> Unit, onLogout: (() -> Unit)? = null,
    goldenKeyOverlay: (@Composable (GameGoldenKeyUiState, GameGoldenKeyActions) -> Unit)? = null) {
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
        ui.acknowledgedAiResult, ui.finishAfterPurchase, ui.foreground, ui.initiativeResult, ui.acknowledgedGoldenEvent) {
        store.advance()
    }
    LaunchedEffect(ui.initiativeResult, ui.initiativeSecondsRemaining, ui.foreground, ui.busy, ui.error, game?.status) {
        if (ui.initiativeResult != null && ui.foreground && !ui.busy && ui.error == null && game?.status == "ACTIVE") {
            delay(1000)
            store.tickInitiative()
        }
    }
    BackHandler { showMenu = true }
    if (game == null) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                if (ui.busy) CircularProgressIndicator()
                Text(if (ui.recovering) "진행 중인 대결을 복원하고 있습니다." else "AI 대결을 불러오고 있습니다.")
                TextButton(onClick = onExit) { Text("로그인 화면으로") }
            }
        }
    } else {
        val result = game.lastQuizResult
        val waitingForMovement = ui.rolling || ui.animatedPosition != null || ui.recovering || game.status != "ACTIVE"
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
                abilityText = abilityRewardText(userResult.abilityEvents),
                settlementText = "서버 판정과 정산 결과를 잔액에 반영했습니다. 확인 후 차례를 마칩니다.")
            else -> null
        }
        val initiativeOpen = !ui.recovering && game.status == "ACTIVE" && (game.phase == "INITIATIVE_PENDING" || ui.initiativeResult != null)
        val goldenState = ui.goldenKeyUiState(goldenNow)
        val islandStage = ui.islandPopupStage()
        val hasPopup = islandStage != null || goldenState != null || initiativeOpen || card != null || aiResult != null || ui.error != null || showMenu
        MainGameBoardScreen(
            state = game.toFinalBoardState(ui).copy(canRollDice = game.toFinalBoardState(ui).canRollDice && !hasPopup),
            onMenuClick = { showMenu = true },
            onTabSelected = { if (!hasPopup) onMessage("해당 화면은 연결 준비 중입니다.") },
            onRollDice = { store.roll() },
            onTileClick = { if (!hasPopup) onMessage("칸 상세 화면은 연결 준비 중입니다.") },
            onPurchaseAnimationFinished = store::purchaseAnimationFinished,
            blurBoard = islandStage != null || initiativeOpen || ((card != null || aiResult != null) && !collapsed),
            overlay = {
                if (islandStage != null && ui.error == null && !showMenu && !confirmAbandon) {
                    val enabled = !ui.busy && ui.foreground && ui.pending == null
                    val resting = islandStage == IslandPopupStage.Rest
                    val willRest = game.player("P1").islandWaitTurns > 0
                    val confirm = {
                        if (enabled) {
                            if (resting) store.skipIsland() else store.finishUserResult()
                        }
                    }
                    SpecialTilePopup(SpecialTileEvent.Island, onConfirm = confirm, onClose = confirm,
                        enabled = enabled,
                        islandStatus = if (resting || willRest) "1턴 대기" else "무인도 도착",
                        islandDescription = when {
                            resting -> "이번 차례는 이동 없이 1턴을 소비합니다."
                            willRest -> "무인도에 도착했습니다. 현재 차례를 마치고 다음 내 차례에 1턴 쉽니다."
                            else -> "무인도에 도착했습니다. 남은 차례가 없어 추가 휴식은 없습니다."
                        },
                        confirmLabel = if (resting) "휴식 확인하고 턴 넘기기" else "도착 확인하고 차례 마치기")
                }
                // 팀원 티켓 디자인에 서버 상태와 콜백을 전달합니다.
                if (goldenState != null && ui.error == null && !showMenu) {
                    val actions = GameGoldenKeyActions(store::chooseGoldenTarget, store::acknowledgeGoldenEvent)
                    if (goldenKeyOverlay != null) goldenKeyOverlay(goldenState, actions)
                    else ServerGoldenKeyPopup(goldenState, actions)
                }
                when {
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
        if (initiativeOpen && ui.error == null) {
            GameInitiativePopup(result = ui.initiativeResult, seconds = ui.initiativeSecondsRemaining,
                enabled = !ui.busy && ui.foreground && ui.pending == null, onStart = store::enterBoard)
        }
        if (islandStage == null && game.phase == "TURN_REVIEW" && game.currentPlayerId == "P1" && result == null && game.lastEventResult == null && ui.error == null && game.status == "ACTIVE") {
            AlertDialog(onDismissRequest = {}, title = { Text("이동 완료") },
                text = { Text("도착 칸 처리를 마쳤습니다. 차례를 종료하세요.") },
                confirmButton = { TextButton(enabled = !ui.busy, onClick = store::finishUserResult) { Text("차례 종료") } })
        }
        val completed = ui.gameResultUiState()
        if (completed != null && !hideFinished) {
            AlertDialog(onDismissRequest = { hideFinished = true }, title = { Text("대결 종료") },
                text = { Text(completed.result?.let { result ->
                    val outcome = when (result.myResult) { "WIN" -> "승리"; "LOSE" -> "패배"; else -> "무승부" }
                    outcome + " · " + result.reward.pointsGranted + "P · 강화 G +" + result.reward.goldGranted +
                        "\n완료 횟수: " + result.account.completedGameCount
                } ?: "대결이 종료됐습니다. 보상 기능 적용 전 게임은 정산 결과가 없습니다.") },
                confirmButton = { TextButton(enabled = completed.canStartNewGame, onClick = { hideFinished = true; store.startNewGame() }) { Text("새 대결") } },
                dismissButton = { TextButton(onClick = { hideFinished = true }) { Text("보드 확인") } })
        }
    }
    val canControl = !ui.busy && ui.foreground && ui.pending == null && ui.error == null
    if (game?.status == "PAUSED" && !confirmAbandon && ui.error == null) {
        AlertDialog(onDismissRequest = {}, title = { Text("대결 일시정지") },
            text = { Column {
                Text("퀴즈·황금열쇠 선택의 남은 시간과 진행 상태를 저장했습니다. 나중에 재개하면 이어서 진행합니다.")
                TextButton(enabled = canControl, onClick = { confirmAbandon = true }) { Text("대결 포기") }
                if (onLogout != null) TextButton(enabled = canControl, onClick = onLogout) { Text("로그아웃") }
                TextButton(enabled = canControl, onClick = onExit) { Text("로그인 화면으로") }
            } },
            confirmButton = { TextButton(enabled = canControl, onClick = { showMenu = false; store.resumeGame() }) { Text("대결 재개") } })
    }
    if (game?.status == "ABANDONED" && ui.error == null) {
        AlertDialog(onDismissRequest = {}, title = { Text("대결을 포기했습니다") },
            text = { Text("이 대결의 보상과 완료 횟수는 지급되지 않습니다.") },
            confirmButton = { TextButton(enabled = canControl, onClick = store::startNewGame) { Text("새 대결") } },
            dismissButton = { TextButton(enabled = canControl, onClick = onExit) { Text("로그인 화면으로") } })
    }
    if (showMenu && game?.status != "PAUSED" && !confirmAbandon) {
        AlertDialog(onDismissRequest = { showMenu = false }, title = { Text("대결 메뉴") },
            text = { Column {
                Text("이어하려면 먼저 대결을 일시정지해 주세요. 퀴즈·황금열쇠 선택의 남은 시간이 보존됩니다. 앱만 닫으면 제한 시간은 계속 흐르며, 포기하면 보상 없이 종료됩니다.")
                TextButton(enabled = canControl && game?.status == "ACTIVE", onClick = {
                    showMenu = false; store.pauseGame()
                }) { Text("대결 일시정지") }
                TextButton(enabled = canControl && game?.status in setOf("ACTIVE", "PAUSED"), onClick = {
                    confirmAbandon = true
                }) { Text("대결 포기") }
            } },
            confirmButton = { TextButton(enabled = canControl, onClick = {
                showMenu = false; store.refresh()
            }) { Text("상태 새로고침") } },
            dismissButton = { Column {
                if (onLogout != null) TextButton(enabled = canControl, onClick = {
                    showMenu = false; onLogout()
                }) { Text("로그아웃") }
                TextButton(onClick = { showMenu = false }) { Text("계속하기") }
            } })
    }
    if (confirmAbandon) {
        AlertDialog(onDismissRequest = { confirmAbandon = false }, title = { Text("대결을 포기할까요?") },
            text = { Text("포기하면 다시 이어할 수 없으며 보상과 완료 횟수도 지급되지 않습니다.") },
            confirmButton = { TextButton(enabled = canControl, onClick = {
                confirmAbandon = false; showMenu = false; store.abandonGame()
            }) { Text("포기하기") } },
            dismissButton = { TextButton(onClick = { confirmAbandon = false }) { Text("취소") } })
    }
    ui.error?.let { message ->
        AlertDialog(onDismissRequest = {}, title = { Text("요청을 확인해 주세요") }, text = { Text(message) },
            confirmButton = { TextButton(enabled = !ui.busy, onClick = store::retry) {
                Text(if (ui.pending != null) "같은 요청 재시도" else "상태 확인 후 재시도")
            } },
            dismissButton = { TextButton(onClick = onExit) { Text("로그인 화면으로") } })
    }
}
