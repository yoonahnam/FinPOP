package com.finpop.app.feature.mypage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.finpop.app.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.user.UserProfile
import com.finpop.app.data.user.UserRepository
import com.finpop.app.data.character.characterProgress
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.feature.game.rememberMenuOpener
import com.finpop.app.ui.component.MainAppBar
import com.finpop.app.ui.component.MainChromeIcon
import com.finpop.app.ui.component.MainBottomNavigationBar
import com.finpop.app.ui.component.MainTab
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemporaryMyPageRoute(
    reloadKey: Int = 0,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onProfileChanged: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSupport: () -> Unit,
    onLogout: () -> Unit,
    onOpenCharacterManagement: () -> Unit,
    onTabSelected: (MainTab) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var avatar by remember { mutableStateOf("CHEESE") }
    var profile by remember { mutableStateOf<UserProfile?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey, retry) {
        loading = true
        error = null
        try {
            val me = UserRepository.getMyProfile()
            avatar = profileAvatar(context, me.id) // 기기 캐시로 먼저 표시
            profile = me
            // 서버에 저장된 프로필로 갱신 (실패해도 캐시로 계속 표시)
            try {
                avatar = UserRepository.getMyAvatar().also { cacheAvatar(context, me.id, it) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "계정 정보를 불러오지 못했습니다." }
        finally {
            loading = false
            refreshing = false
        }
    }
    if (editing) profile?.let { me ->
        EditProfileDialog(me, avatar, onDismiss = { onEditingChange(false) }) { updated, chosen ->
            profile = updated
            avatar = chosen
            onEditingChange(false)
            if (updated.nickname != me.nickname) onProfileChanged()
        }
    }
    Scaffold(
        modifier = Modifier.safeDrawingPadding(), containerColor = C.LightBlue,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { MainAppBar("My Page", onMenuClick = rememberMenuOpener(onLogout),
            leadingIcon = { MainChromeIcon("person", C.Blue, Modifier.size(32.dp)) }) },
        bottomBar = { MainBottomNavigationBar(MainTab.MyPage, onTabSelected) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!loading && !refreshing) {
                    refreshing = true
                    retry++
                }
            },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (loading && !refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    Button({ retry++ }, enabled = !loading) { Text("다시 시도") }
                }
                profile?.let { me ->
                    MyPageCard {
                        Row(Modifier.fillMaxWidth().clickable(enabled = !loading, role = Role.Button,
                            onClickLabel = "프로필 편집") { onEditingChange(true) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileAvatar(avatar, Modifier.size(64.dp))
                            Column(Modifier.weight(1f)) {
                                Text(me.nickname, color = C.Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                Text("Lv.${me.userLevel}  ·  금융 지식 성장 중", color = C.Blue)
                            }
                            Text("편집", Modifier.background(C.LightBlue, RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp), color = C.DeepBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        val progress = characterProgress(me.totalPoints, me.userLevel)
                        Column(Modifier.fillMaxWidth().background(C.PaleBlue, RoundedCornerShape(12.dp))
                            .padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Lv.${me.userLevel + 1}까지 ${progress.remaining} P 남음",
                                    Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Ink)
                                Text("${(progress.fraction * 100).toInt()}%", color = C.Blue, fontWeight = FontWeight.ExtraBold)
                            }
                            LinearProgressIndicator(progress = { progress.fraction },
                                modifier = Modifier.fillMaxWidth().height(8.dp), color = C.Blue, trackColor = C.Line)
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccountValue("누적 포인트", "%,d P".format(me.totalPoints), C.Blue, Modifier.weight(1f))
                        AccountValue("보유 골드", "%,d G".format(me.walletGold), Color(0xFF865400), Modifier.weight(1f))
                    }
                }
                MyPageCard(menu = true) {
                    MenuRow("♙", "캐릭터 관리", "보유 캐릭터 선택과 능력 강화", onOpenCharacterManagement)
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = C.LightBlue)
                    MenuRow("▣", "퀴즈 카드 보관함", "주제별 퀴즈와 오답 복습", onOpenArchive)
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = C.LightBlue)
                    MenuRow("▤", "금융 뉴스", "경제 뉴스와 시장 지표 확인") { onTabSelected(MainTab.News) }
                    HorizontalDivider(Modifier.padding(start = 52.dp), color = C.LightBlue)
                    MenuRow("?", "고객 문의", "문의와 건의사항 보내기", onOpenSupport)
                }
                NewsPromotion { onTabSelected(MainTab.News) }
            }
        }
    }
}

@Composable
private fun NewsPromotion(onClick: () -> Unit) {
    val lemon = Color(0xFFFFE679)
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = C.DeepBlue) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(C.DeepBlue, C.Blue)))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("광고  ·  FinPOP", color = lemon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("오늘의 경제 한입", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("주요 뉴스부터 환율까지 한눈에!", color = C.Cream, fontSize = 13.sp)
                Text("뉴스 보러 가기  →",
                    Modifier.background(lemon, RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = C.DeepBlue, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
            Image(painterResource(R.drawable.popbot_happy), contentDescription = null,
                modifier = Modifier.size(80.dp).background(C.Cream, RoundedCornerShape(50)).padding(5.dp))
        }
    }
}

@Composable
private fun MyPageCard(menu: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (menu) 4.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (menu) 0.dp else 12.dp), content = content)
    }
}

@Composable
private fun AccountValue(label: String, value: String, tint: Color, modifier: Modifier) {
    Surface(modifier.fillMaxHeight(), shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Text(label, color = C.Muted, fontSize = 14.sp)
            Text(value, color = tint, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun MenuRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(C.LightBlue, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Text(icon, color = C.Blue, fontSize = 24.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = C.Ink)
            Text(subtitle, fontSize = 13.sp, color = C.Muted)
        }
        Text("›", color = C.Muted, fontSize = 25.sp)
    }
}
