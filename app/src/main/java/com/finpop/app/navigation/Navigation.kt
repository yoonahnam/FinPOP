package com.finpop.app.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.navigation.compose.currentBackStackEntryAsState
import com.finpop.app.LocalGameAudio
import android.util.Log
import androidx.compose.ui.draw.drawWithContent
import com.finpop.app.BuildConfig

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.finpop.app.data.auth.AuthRepository
import com.finpop.app.data.user.OwnedCharacter
import com.finpop.app.data.user.UserProfile
import com.finpop.app.data.lobby.LobbyCharacter
import com.finpop.app.data.lobby.LobbyRepository
import com.finpop.app.feature.character.CharacterManagementRoute
import com.finpop.app.feature.mypage.TemporaryMyPageRoute
import com.finpop.app.feature.archive.QuizArchiveRoute
import com.finpop.app.feature.mypage.SupportRoute
import com.finpop.app.ui.component.MainTab
import com.finpop.app.ui.component.MainBottomNavigationBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import com.finpop.app.feature.home.LobbyScreen
import com.finpop.app.feature.news.NewsRoute
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import com.finpop.app.data.user.UserRepository
import com.finpop.app.feature.auth.LoginAction
import com.finpop.app.feature.auth.LoginScreen
import com.finpop.app.feature.game.GameSessionStore
import com.finpop.app.feature.game.RuleBook
import com.finpop.app.feature.game.ServerGameBoardRoute
import com.finpop.app.feature.splash.SplashScreen
import com.finpop.app.ui.component.ErrorNoticePopup
import com.finpop.app.ui.component.FinPopLoadingScreen
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 팀원 NavHost 구조에서 인증 세션과 서버 게임을 연결합니다. */
@Composable
fun Navigation(
    onMessage: (String) -> Unit,
    gameStore: GameSessionStore,
    splashSession: Int = 0,
) {
    val navController = rememberNavController()
    val audio = LocalGameAudio.current
    val currentEntry by navController.currentBackStackEntryAsState()
    val inMatch = if (currentEntry?.destination?.route == "game-board") {
        val session by gameStore.state.collectAsState()
        session.game?.status in setOf("ACTIVE", "PAUSED")
    } else false
    LaunchedEffect(audio, inMatch) { audio.select(inMatch) }
    if (BuildConfig.DEBUG) {
        LaunchedEffect(navController) {
            navController.currentBackStackEntryFlow.collect { entry ->
                Log.d("FinPopStartup", "Destination: ${entry.destination.route}")
            }
        }
    }
    var profileEditorOpen by rememberSaveable { mutableStateOf(false) }
    var shownSplashSession by remember { mutableIntStateOf(0) }
    var selectedCharacter by rememberSaveable { mutableStateOf("CHEESE") }
    var startMode by rememberSaveable { mutableStateOf("resume") }
    var characterRevision by remember { mutableIntStateOf(0) }
    val rulesScope = rememberCoroutineScope()
    var dismissedRulesFor by rememberSaveable { mutableStateOf<String?>(null) }

    fun backToLobby() {
        if (!navController.popBackStack("lobby", inclusive = false)) {
            navController.navigate("lobby") {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    fun inBackStack(route: String) = runCatching { navController.getBackStackEntry(route) }.isSuccess

    // 하단 탭(보드·뉴스·마이페이지) 이동.
    // 게임 중에 뉴스로 가면 게임 화면을 백스택에 남겨 두고, 보드 탭을 누르면 대기방을 거치지 않고 진행 중인 게임으로 바로 돌아온다.
    fun selectTab(tab: MainTab) {
        when (tab) {
            MainTab.Board -> {
                if (inBackStack("game-board")) navController.popBackStack("game-board", inclusive = false)
                else backToLobby()
            }
            MainTab.News -> navController.navigate("news") {
                launchSingleTop = true
                if (inBackStack("game-board")) popUpTo("game-board")
                else popUpTo("lobby")
            }
            MainTab.MyPage -> navController.navigate("mypage") {
                launchSingleTop = true
                if (inBackStack("game-board")) popUpTo("game-board")
                else popUpTo("lobby")
            }
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }
    val requestLogout = { showLogoutDialog = true }

    NavHost(
        navController = navController,
        startDestination = "splash",
        enterTransition = { fadeIn(tween(350)) },
        exitTransition = { fadeOut(tween(350)) },
    ) {
        composable("splash") { entry ->
            var hasSession by remember { mutableStateOf<Boolean?>(null) }
            var splashFinished by remember { mutableStateOf(false) }
            LaunchedEffect(entry) {
                hasSession = try {
                    withContext(Dispatchers.IO) { AuthRepository.hasSession() }
                }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { false }
            }
            LaunchedEffect(splashFinished, hasSession) {
                if (splashFinished && hasSession != null && navController.currentBackStackEntry == entry) {
                    navController.navigate(if (hasSession == true) "lobby" else "login") {
                        popUpTo("splash") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            if (BuildConfig.DEBUG) LaunchedEffect(splashFinished, hasSession) {
                Log.d("FinPopStartup", "Intro finished=$splashFinished, session check finished=${hasSession != null}")
            }
            if (!splashFinished) SplashScreen(onEnter = { splashFinished = true }, modifier = startupTrace("intro"))
            else FinPopLoadingScreen("로그인 상태를 확인하고 있어요.")
        }
        composable("login") {
            // 로그인 진행 상태 (로딩 중인 버튼, 에러 메시지)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var loadingAction by remember { mutableStateOf<LoginAction?>(null) }
            var errorMessage by remember { mutableStateOf<String?>(null) }

            var failedAction by remember { mutableStateOf<LoginAction?>(null) }
            val googleLogin: () -> Unit = {
                scope.launch {
                    loadingAction = LoginAction.Google
                    errorMessage = null
                    try {
                        AuthRepository.signInWithGoogle(context)
                        val me = UserRepository.getMyProfile()
                        onMessage("${me.nickname}님 환영해요! (Lv.${me.userLevel})")
                        navController.navigate("lobby") { popUpTo("login") { inclusive = true }; launchSingleTop = true }
                    } catch (e: GetCredentialCancellationException) {
                        // 사용자가 계정 선택 창을 닫음 → 아무것도 안 함
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failedAction = LoginAction.Google
                        errorMessage = "Google 로그인에 실패했어요. 계정과 연결 상태를 확인한 뒤 다시 시도해 주세요."
                    } finally {
                        loadingAction = null
                    }
                }
            }
            val guestLogin: () -> Unit = {
                scope.launch {
                    loadingAction = LoginAction.Guest
                    errorMessage = null
                    try {
                        AuthRepository.signInAsGuest()
                        onMessage("게스트로 시작합니다")
                        navController.navigate("lobby") { popUpTo("login") { inclusive = true }; launchSingleTop = true }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failedAction = LoginAction.Guest
                        errorMessage = "게스트 입장에 실패했어요. 연결 상태를 확인한 뒤 다시 시도해 주세요."
                    } finally {
                        loadingAction = null
                    }
                }
            }
            LoginScreen(
                onGoogleLogin = googleLogin,
                onGuestLogin = guestLogin,
                onTermsClick = { onMessage("이용약관 화면 연결 예정") },
                onPrivacyClick = { onMessage("개인정보 처리방침 화면 연결 예정") },
                loadingAction = loadingAction,
            )
            errorMessage?.let { message ->
                ErrorNoticePopup(
                    title = "로그인하지 못했어요",
                    message = message,
                    retryLabel = "다시 시도하기",
                    onRetry = if (failedAction == LoginAction.Google) googleLogin else guestLogin,
                    secondaryLabel = "로그인 방법 다시 선택",
                    onSecondary = { errorMessage = null },
                    onClose = { errorMessage = null },
                )
            }
        }
        composable("lobby") {
            val rulesFor = remember { AuthRepository.pendingRulesUserId() }
            var profile by remember { mutableStateOf<UserProfile?>(null) }
            var characters by remember { mutableStateOf<List<LobbyCharacter>>(emptyList()) }
            var hasActiveGame by remember { mutableStateOf(false) }
            var loading by remember { mutableStateOf(true) }
            var loadError by remember { mutableStateOf<String?>(null) }
            var reload by remember { mutableIntStateOf(0) }
            LaunchedEffect(reload, characterRevision) {
                loading = true
                loadError = null
                try {
                    val me = UserRepository.getMyProfile()
                    val list = LobbyRepository.characters()
                    profile = me
                    characters = list
                    hasActiveGame = LobbyRepository.activeGame() != null
                    if (list.none { it.id == selectedCharacter && it.unlocked }) {
                        selectedCharacter = me.selectedCharacterId?.takeIf { id -> list.any { it.id == id && it.unlocked } }
                            ?: list.firstOrNull { it.unlocked }?.id ?: "CHEESE"
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { loadError = "대기방 정보를 불러오지 못했어요." }
                finally { loading = false }
            }
            if (BuildConfig.DEBUG) LaunchedEffect(loading, loadError) {
                Log.d("FinPopStartup", "Lobby loading=$loading, error=${loadError != null}")
            }
            rulesFor?.takeUnless { it == dismissedRulesFor }?.let { id ->
                RuleBook(firstVisit = true) {
                    dismissedRulesFor = id
                    rulesScope.launch {
                        try {
                            AuthRepository.markRulesSeen(id)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            onMessage("규칙서 확인 기록을 저장하지 못했어요.")
                        }
                    }
                }
            }
            MainTabLayout(MainTab.Board, ::selectTab) { LobbyScreen(
                nickname = profile?.nickname.orEmpty(),
                walletGold = profile?.walletGold,
                userLevel = profile?.userLevel ?: 1,
                characters = characters,
                selectedCharacterId = selectedCharacter,
                hasActiveGame = hasActiveGame,
                loading = loading,
                errorMessage = loadError,
                onSelectCharacter = { selectedCharacter = it },
                onStartGame = {
                    startMode = if (hasActiveGame) "replace" else "new"
                    navController.navigate("game-board") { launchSingleTop = true }
                },
                onResumeGame = {
                    startMode = "resume"
                    navController.navigate("game-board") { launchSingleTop = true }
                },
                onRetry = { reload++ },
            ) }
        }
        composable("mypage") {
            TemporaryMyPageRoute(
                onLogout = requestLogout,
                reloadKey = characterRevision,
                editing = profileEditorOpen,
                onEditingChange = { profileEditorOpen = it },
                onProfileChanged = { characterRevision++ },
                onOpenArchive = { navController.navigate("quiz-archive") { launchSingleTop = true } },
                onOpenSupport = { navController.navigate("support") { launchSingleTop = true } },
                onOpenCharacterManagement = {
                    navController.navigate("character-management") { launchSingleTop = true }
                },
                onTabSelected = ::selectTab,
            )
        }
        composable("quiz-archive") {
            QuizArchiveRoute { navController.popBackStack() }
        }
        composable("support") {
            SupportRoute { navController.popBackStack() }
        }
        composable("character-management") {
            CharacterManagementRoute(
                onBack = { navController.popBackStack() },
                onAccountChanged = { id ->
                    if (id != null) selectedCharacter = id
                    characterRevision++
                },
            )
        }
        composable("news") {
            NewsRoute(bottomBar = {
                MainBottomNavigationBar(MainTab.News, ::selectTab, Modifier.navigationBarsPadding())
            })
        }
        composable("game-board") {
            var ready by remember { mutableStateOf(false) }
            var entryError by remember { mutableStateOf<String?>(null) }
            var attempt by remember { mutableIntStateOf(0) }
            LaunchedEffect(attempt) {
                try {
                    val me = UserRepository.getMyProfile()
                    gameStore.bindUser(me.id)
                    gameStore.start(selectedCharacter)
                    ready = true
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { entryError = "사용자 정보를 불러오지 못했습니다. 다시 시도해 주세요." }
            }
            val gameUi by gameStore.state.collectAsState()
            LaunchedEffect(ready, startMode, gameUi.game?.status, gameUi.busy, gameUi.pending,
                gameUi.foreground, gameUi.error) {
                if (!gameUi.foreground || gameUi.error != null) return@LaunchedEffect
                if (!ready || startMode == "resume" || gameUi.busy || gameUi.pending != null) return@LaunchedEffect
                when (gameUi.game?.status) {
                    "ACTIVE", "PAUSED" -> {
                        if (startMode == "replace") {
                            gameStore.abandonGame()
                        } else {
                            startMode = "resume"
                        }
                    }
                    "FINISHED", "ABANDONED" -> {
                        // Keep the board hidden until the server returns the new session.
                        startMode = "new"
                        gameStore.startNewGame(selectedCharacter)
                    }
                    else -> Unit
                }
            }
            if (ready && gameUi.boundUserId != null) ServerGameBoardRoute(gameStore, preparingMatch = startMode != "resume", onExit = {
                backToLobby()
            }, onMessage = onMessage, onLogout = requestLogout, onNewGame = {
                backToLobby()
            }, onTabSelected = ::selectTab)
            if (!ready) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    if (entryError == null) FinPopLoadingScreen("대결을 준비하고 있어요.")
                    else ErrorNoticePopup(
                        title = "대결을 불러오지 못했어요",
                        message = entryError.orEmpty(),
                        retryLabel = "다시 시도하기",
                        onRetry = { entryError = null; attempt++ },
                        secondaryLabel = "대기방으로",
                        onSecondary = { backToLobby() },
                    )
                }
            }

        }
    }

    if (showLogoutDialog) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var signingOut by remember { mutableStateOf(false) }
        var logoutError by remember { mutableStateOf<String?>(null) }
        val signOut: () -> Unit = signOut@{
            if (signingOut) return@signOut
            signingOut = true
            logoutError = null
            scope.launch {
                try {
                    AuthRepository.signOut(context)
                    gameStore.clearUser()
                    selectedCharacter = "CHEESE"
                    startMode = "resume"
                    profileEditorOpen = false
                    showLogoutDialog = false
                    navController.navigate("login") {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                    onMessage("로그아웃했어요")
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { logoutError = "로그아웃에 실패했습니다. 다시 시도해 주세요." }
                finally { signingOut = false }
            }
        }
        val error = logoutError
        if (error != null) {
            ErrorNoticePopup(
                title = "로그아웃하지 못했어요",
                message = error,
                retryLabel = "로그아웃 다시 시도",
                onRetry = signOut,
                secondaryLabel = "취소",
                onSecondary = { showLogoutDialog = false },
                onClose = { showLogoutDialog = false },
            )
        } else {
            val close = { showLogoutDialog = false }
            TicketDialog("로그아웃", onClose = close.takeUnless { signingOut }) {
                TicketMessage("로그아웃할까요?\n게스트 계정은 로그아웃 후 다시 접근하지 못할 수 있습니다.")
                TicketAction(if (signingOut) "로그아웃 중…" else "로그아웃", signOut,
                    primary = true, enabled = !signingOut)
                TicketAction("취소", close, enabled = !signingOut)
            }
        }
    }

    LaunchedEffect(splashSession) {
        if (shownSplashSession != splashSession) {
            shownSplashSession = splashSession
            // Returning from the system photo picker must preserve the profile draft.
            if (profileEditorOpen && navController.currentDestination?.route == "mypage") return@LaunchedEffect
            navController.navigate("splash") {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }
}

/** 하단 탭이 있는 화면용 틀. 화면 자체의 safeDrawingPadding 이 내비게이션 바 여백을 중복 적용하지 않게 한다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainTabLayout(selected: MainTab, onTabSelected: (MainTab) -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars).then(startupTrace(selected.name))) { content() }
        MainBottomNavigationBar(selected, onTabSelected, Modifier.navigationBarsPadding())
    }
}

@Composable
private fun startupTrace(screen: String): Modifier {
    if (!BuildConfig.DEBUG) return Modifier
    val drawn = remember(screen) { java.util.concurrent.atomic.AtomicBoolean() }
    return Modifier.drawWithContent {
        drawContent()
        if (!drawn.getAndSet(true)) Log.d("FinPopStartup", "Drawn: $screen size=$size")
    }
}
