package com.finpop.app.navigation

import androidx.compose.foundation.layout.fillMaxSize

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
import com.finpop.app.data.lobby.LobbyCharacter
import com.finpop.app.data.lobby.LobbyRepository
import com.finpop.app.data.user.UserProfile
import com.finpop.app.feature.home.LobbyScreen
import com.finpop.app.data.user.UserRepository
import com.finpop.app.feature.auth.LoginAction
import com.finpop.app.feature.auth.LoginScreen
import com.finpop.app.feature.game.GameSessionStore
import com.finpop.app.feature.game.ServerGameBoardRoute
import com.finpop.app.feature.splash.SplashScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

/** 팀원 NavHost 구조에서 인증 세션과 서버 게임을 연결합니다. */
@Composable
fun Navigation(
    onMessage: (String) -> Unit,
    gameStore: GameSessionStore,
    splashSession: Int = 0,
) {
    val navController = rememberNavController()
    var shownSplashSession by remember { mutableIntStateOf(0) }
    var selectedCharacter by rememberSaveable { mutableStateOf("CHEESE") }
    var startMode by rememberSaveable { mutableStateOf("resume") }

    fun backToLobby() {
        if (!navController.popBackStack("lobby", inclusive = false)) {
            navController.navigate("lobby") {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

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
                hasSession = try { AuthRepository.hasSession() }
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
            SplashScreen(onEnter = { splashFinished = true })
        }
        composable("login") {
            // 로그인 진행 상태 (로딩 중인 버튼, 에러 메시지)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var loadingAction by remember { mutableStateOf<LoginAction?>(null) }
            var errorMessage by remember { mutableStateOf<String?>(null) }

            LoginScreen(
                onGoogleLogin = {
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
                        } catch (e: Exception) {
                            errorMessage = "로그인에 실패했어요: ${e.message}"
                        } finally {
                            loadingAction = null
                        }
                    }
                },
                onGuestLogin = {
                    scope.launch {
                        loadingAction = LoginAction.Guest
                        errorMessage = null
                        try {
                            AuthRepository.signInAsGuest()
                            onMessage("게스트로 시작합니다")
                            navController.navigate("lobby") { popUpTo("login") { inclusive = true }; launchSingleTop = true }
                        } catch (e: Exception) {
                            errorMessage = "게스트 입장에 실패했어요: ${e.message}"
                        } finally {
                            loadingAction = null
                        }
                    }
                },
                onTermsClick = { onMessage("이용약관 화면 연결 예정") },
                onPrivacyClick = { onMessage("개인정보 처리방침 화면 연결 예정") },
                loadingAction = loadingAction,
                errorMessage = errorMessage,
            )
        }
        composable("lobby") {
            var profile by remember { mutableStateOf<UserProfile?>(null) }
            var characters by remember { mutableStateOf<List<LobbyCharacter>>(emptyList()) }
            var hasActiveGame by remember { mutableStateOf(false) }
            var loading by remember { mutableStateOf(true) }
            var loadError by remember { mutableStateOf<String?>(null) }
            var reload by remember { mutableIntStateOf(0) }
            LaunchedEffect(reload) {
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
            LobbyScreen(
                nickname = profile?.nickname.orEmpty(),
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
            )
        }
        composable("game-board") {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var showLogoutDialog by remember { mutableStateOf(false) }
            var signingOut by remember { mutableStateOf(false) }
            var logoutError by remember { mutableStateOf<String?>(null) }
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
            LaunchedEffect(ready, startMode, gameUi.game?.status, gameUi.busy, gameUi.pending) {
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
                        startMode = "resume"
                        gameStore.startNewGame()
                    }
                    else -> Unit
                }
            }
            if (ready && gameUi.boundUserId != null) ServerGameBoardRoute(gameStore, onExit = {
                backToLobby()
            }, onMessage = onMessage, onLogout = {
                logoutError = null
                showLogoutDialog = true
            })
            if (!ready) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    if (entryError == null) androidx.compose.material3.CircularProgressIndicator()
                    else AlertDialog(onDismissRequest = {}, title = { Text("게임 연결") },
                        text = { Text(entryError.orEmpty()) },
                        confirmButton = { TextButton(onClick = { entryError = null; attempt++ }) { Text("재시도") } },
                        dismissButton = { TextButton(onClick = { backToLobby() }) { Text("대기방으로") } })
                }
            }
            if (showLogoutDialog) {
                AlertDialog(
                    onDismissRequest = { if (!signingOut) showLogoutDialog = false },
                    title = { Text("로그아웃") },
                    text = { Text(logoutError ?: "로그아웃할까요?\n게스트 계정은 로그아웃 후 다시 접근하지 못할 수 있습니다.") },
                    confirmButton = {
                        TextButton(enabled = !signingOut, onClick = {
                            signingOut = true
                            logoutError = null
                            scope.launch {
                                try {
                                    AuthRepository.signOut(context)
                                    gameStore.clearUser()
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
                        }) { Text(if (signingOut) "로그아웃 중…" else "로그아웃") }
                    },
                    dismissButton = {
                        TextButton(enabled = !signingOut, onClick = { showLogoutDialog = false }) { Text("취소") }
                    },
                )
            }
        }
    }

    LaunchedEffect(splashSession) {
        if (shownSplashSession != splashSession) {
            shownSplashSession = splashSession
            navController.navigate("splash") {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }
}
