package com.finpop.app.feature.game

import com.finpop.app.feature.home.playerCharacterPortrait
import com.finpop.app.ui.FinPopColors
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.finpop.app.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.finpop.app.ui.component.MainAppBar
import com.finpop.app.ui.component.MainBottomNavigationBar
import com.finpop.app.ui.component.MainTab
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.random.Random

private val Ink = FinPopColors.Ink
private val Blue = FinPopColors.Blue
private val AiRed = Color(0xFFDC2626)
private val Paper = FinPopColors.PaleBlue
private val Muted = FinPopColors.Muted

/** UI adapter IDs: map core.model.PlayerId explicitly when the domain module is merged. */
enum class GameBoardPlayerId { P1, P2 }

internal const val PawnHopMillis = 260

data class TilePurchaseUiEvent(
    val eventId: String,
    val tileId: Int,
    val ownerId: GameBoardPlayerId,
)

/** UI data only. The game owner supplies balances, turns, ownership and dice results. */
data class GameBoardUiState(
    val playerGold: Int = 2400,
    val aiGold: Int = 1850,
    val playerTurnsRemaining: Int = 4,
    val aiTurnsRemaining: Int = 5,
    val currentPlayerId: GameBoardPlayerId = GameBoardPlayerId.P1,
    // Keep the result's roller for game state. The idle dice uses the current turn color.
    val dicePlayerId: GameBoardPlayerId = currentPlayerId,
    // Set from TURN_READY, remaining turns and island wait status in the game owner.
    val canRollDice: Boolean = true,
    val diceValue: Int = 4,
    val isRolling: Boolean = false,
    val movingPlayerId: GameBoardPlayerId? = null,
    val playerPosition: Int = 1,
    val aiPosition: Int = 4,
    val playerOwnedTiles: Set<Int> = emptySet(),
    val aiOwnedTiles: Set<Int> = emptySet(),
    val pendingPurchases: List<TilePurchaseUiEvent> = emptyList(),
    val receivedPurchaseIds: Set<String> = emptySet(),
    val isPlayerResting: Boolean = false,
    val playerCharacterId: String = "CHEESE",
    val aiPurchasedTileId: Int? = null,
) {
    val isPlayerTurn: Boolean get() = currentPlayerId == GameBoardPlayerId.P1

    /** Call only after purchase success, with IDs mapped to this board. Reset for a new game. */
    fun withPurchase(event: TilePurchaseUiEvent): GameBoardUiState {
        require(event.eventId.isNotBlank())
        require(quizTile(event.tileId) != null)
        if (event.eventId in receivedPurchaseIds) return this
        return copy(
            playerOwnedTiles = if (event.ownerId == GameBoardPlayerId.P1) playerOwnedTiles + event.tileId else playerOwnedTiles - event.tileId,
            aiOwnedTiles = if (event.ownerId == GameBoardPlayerId.P2) aiOwnedTiles + event.tileId else aiOwnedTiles - event.tileId,
            pendingPurchases = pendingPurchases + event,
            receivedPurchaseIds = receivedPurchaseIds + event.eventId,
        )
    }

    fun purchaseAnimationFinished(eventId: String): GameBoardUiState =
        if (pendingPurchases.firstOrNull()?.eventId == eventId)
            copy(pendingPurchases = pendingPurchases.drop(1)) else this
}

/**
 * Full-screen entry point, with reusable chrome. When a parent already owns the Scaffold,
 * use MainGameBoardContent in its content slot to avoid duplicating app bars.
 * Tile IDs run clockwise from island (0) through dividend (13).
 * Display numbers start at departure (00), skipping golden keys and the island.
 */
@Composable
fun MainGameBoardScreen(
    onMenuClick: () -> Unit,
    onTabSelected: (MainTab) -> Unit,
    onRollDice: (GameBoardPlayerId) -> Unit,
    onTileClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: GameBoardUiState = GameBoardUiState(),
    onPurchaseAnimationFinished: (String) -> Unit = {},
    blurBoard: Boolean = false,
    overlay: (@Composable () -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize().background(Paper).safeDrawingPadding(),
        containerColor = Paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MainAppBar("Game Board", onMenuClick)
        },
        bottomBar = { MainBottomNavigationBar(MainTab.Board, onTabSelected) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            MainGameBoardContent(
                state, onRollDice, onTileClick,
                when {
                    blurBoard -> Modifier.blur(3.dp).clearAndSetSemantics {}
                    overlay != null -> Modifier.clearAndSetSemantics {}
                    else -> Modifier
                },
                onPurchaseAnimationFinished,
            )
            overlay?.invoke()
        }
    }
}

@Composable
fun MainGameBoardContent(
    state: GameBoardUiState,
    onRollDice: (GameBoardPlayerId) -> Unit,
    onTileClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onPurchaseAnimationFinished: (String) -> Unit = {},
) {
    FitBoardViewport(modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()
            .padding(start = 12.dp, end = 15.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayerCard(
                    "나", state.playerGold, state.playerTurnsRemaining, state.isPlayerTurn,
                    playerCharacterPortrait(state.playerCharacterId), Blue, Modifier.weight(1f),
                )
                PlayerCard(
                    "AI", state.aiGold, state.aiTurnsRemaining, !state.isPlayerTurn,
                    R.drawable.popbot_idle, AiRed, Modifier.weight(1f),
                )
            }
            Board(state, onRollDice, onTileClick, Modifier.weight(1f).fillMaxWidth(), onPurchaseAnimationFinished)
        }
    }
}

/** Measure the entire body before scaling, so drawing, layout and hit targets agree.
 * Small windows fit the full board instead of clipping fixed-size icons and text.
 * Scaffold has already excluded app bars and system insets from these constraints.
 */
@Composable
private fun FitBoardViewport(modifier: Modifier, content: @Composable () -> Unit) {
    val textScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val fit = minOf(1f, width / (360.dp.toPx() * textScale),
            height / (650.dp.toPx() * textScale)).coerceAtLeast(0.001f)
        val body = measurables.single().measure(Constraints.fixed(
            (width / fit).roundToInt(), (height / fit).roundToInt(),
        ))
        layout(width, height) {
            body.placeWithLayer(0, 0) {
                scaleX = fit
                scaleY = fit
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
private fun PlayerCard(
    name: String, gold: Int, turns: Int, active: Boolean, portrait: Int, accent: Color, modifier: Modifier,
) {
    val cardShape = RoundedCornerShape(4.dp)
    Row(
        modifier.heightIn(min = 84.dp).hardShadow(2f).background(FinPopColors.Cream, cardShape)
            .border(2.dp, if (active) accent else FinPopColors.Line, cardShape).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painterResource(portrait), contentDescription = null,
            modifier = Modifier.size(48.dp).background(FinPopColors.LightBlue, RoundedCornerShape(10.dp)).padding(3.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                if (active) {
                    Text("✓", Modifier.clearAndSetSemantics { contentDescription = "현재 턴" }
                        .background(accent, CircleShape).padding(horizontal = 4.dp),
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Text("${NumberFormat.getIntegerInstance(Locale.US).format(gold)} G", color = Ink,
                fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text("${turns.coerceAtLeast(0)}턴 남음",
                color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class BoardTile(val id: Int, val column: Int, val row: Int, val number: String,
    val title: String, val footer: String, val icon: String, val arrow: String, val color: Color = Color.White)

private val GoldenKeyPaper = Color(0xFFFFF2A8)
private val IslandPaper = Color(0xFFD3F1E2)
private val AlternateTilePaper = Color(0xFFD3E8F7)

internal data class QuizTile(
    val id: Int,
    val number: String,
    val title: String,
    val icon: String,
    val price: Int,
) {
    val toll: Int get() = price / 2
}

internal fun gameBoardDestination(position: Int, roll: Int): Int = (position + roll) % Tiles.size

internal fun quizTile(id: Int): QuizTile? {
    val tile = Tiles.getOrNull(id) ?: return null
    val price = tile.footer.removeSuffix("G").toIntOrNull()?.takeIf { it > 0 } ?: return null
    if (tile.id == 7) return null
    return QuizTile(tile.id, tile.number, tile.title, tile.icon, price)
}

private val Tiles = listOf(
    BoardTile(0, 0, 0, "휴식", "무인도", "1턴 대기", "island", "→", IslandPaper),
    BoardTile(1, 1, 0, "06", "예금", "120G", "deposit", "→", AlternateTilePaper),
    BoardTile(2, 2, 0, "07", "적금", "150G", "savings", "→"),
    BoardTile(3, 3, 0, "", "황금열쇠", "이벤트", "key", "↓", GoldenKeyPaper),
    BoardTile(4, 3, 1, "08", "금리", "180G", "rate", "↓"),
    BoardTile(5, 3, 2, "09", "자산", "210G", "asset", "↓", AlternateTilePaper),
    BoardTile(6, 3, 3, "10", "펀드", "170G", "fund", "↓"),
    BoardTile(7, 3, 4, "00", "출발", "+200G", "flag", "←"),
    BoardTile(8, 2, 4, "01", "주식", "190G", "stock", "←", AlternateTilePaper),
    BoardTile(9, 1, 4, "02", "채권", "160G", "bond", "←"),
    BoardTile(10, 0, 4, "", "황금열쇠", "이벤트", "key", "↑", GoldenKeyPaper),
    BoardTile(11, 0, 3, "03", "만기", "200G", "hourglass", "↑"),
    BoardTile(12, 0, 2, "04", "복리", "220G", "chart", "↑", AlternateTilePaper),
    BoardTile(13, 0, 1, "05", "배당", "240G", "coin", "↑"),
)

@Composable
private fun Board(state: GameBoardUiState, onRollDice: (GameBoardPlayerId) -> Unit, onTileClick: (Int) -> Unit,
    modifier: Modifier = Modifier, onPurchaseAnimationFinished: (String) -> Unit = {}) {
    val activePurchase = state.pendingPurchases.firstOrNull()
    BoxWithConstraints(modifier.hardShadow().background(FinPopColors.LightBlue)
        .border(2.dp, Ink).padding(7.dp)) {
        val gap = 4.dp
        val tileWidth = (this@BoxWithConstraints.maxWidth - gap * 3) / 4
        val tileHeight = ((this@BoxWithConstraints.maxHeight - gap * 4) / 5).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxWidth().height(tileHeight * 5 + gap * 4)) {
            Box(Modifier.offset(x = tileWidth + gap, y = tileHeight + gap)
                .size(tileWidth * 2 + gap, tileHeight * 3 + gap * 2)
                .background(Paper, RoundedCornerShape(3.dp)).border(2.dp, Ink, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center) {
                Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    RollingDice(state, onRollDice)
                    Spacer(Modifier.height(12.dp))
                    Text(if (state.isRolling) "ROLLING…" else "DICE ${state.diceValue.coerceIn(1, 6)}", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    val purchased = state.aiPurchasedTileId?.let { id -> Tiles.find { it.id == id } }
                    Text(when {
                        purchased != null -> "AI가 ${purchased.title} 칸을 구매했어요."
                        state.isRolling -> "주사위 굴리는 중"
                        state.movingPlayerId != null -> if (state.isPlayerTurn) "내 말 이동 중" else "AI 말 이동 중"
                        state.isPlayerResting -> "무인도에서 1턴 휴식"
                        state.playerTurnsRemaining <= 0 && state.aiTurnsRemaining <= 0 -> "게임 종료"
                        !state.isPlayerTurn -> "AI 턴 진행 중"
                        !state.canRollDice -> "이벤트 처리 중"
                        else -> "주사위를 눌러 굴려보세요"
                    },
                        color = if (purchased != null) AiRed else Ink, fontSize = 15.sp, lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
            Tiles.forEach { tile ->
                Tile(tile, state, { onTileClick(tile.id) },
                    Modifier.offset(x = (tileWidth + gap) * tile.column, y = (tileHeight + gap) * tile.row).size(tileWidth, tileHeight),
                    activePurchase?.takeIf { it.tileId == tile.id }, onPurchaseAnimationFinished)
            }
            val sameTile = state.playerPosition == state.aiPosition
            BoardPawn(state.playerPosition, ai = false, sameTile, tileWidth, tileHeight, gap,
                moving = state.movingPlayerId == GameBoardPlayerId.P1,
                portrait = playerCharacterPortrait(state.playerCharacterId))
            BoardPawn(state.aiPosition, ai = true, sameTile, tileWidth, tileHeight, gap,
                moving = state.movingPlayerId == GameBoardPlayerId.P2, portrait = R.drawable.popbot_idle)
        }
    }
}

@Composable
private fun Tile(tile: BoardTile, state: GameBoardUiState, onClick: () -> Unit, modifier: Modifier,
    purchase: TilePurchaseUiEvent?, onPurchaseAnimationFinished: (String) -> Unit) {
    val owned = when (tile.id) { in state.playerOwnedTiles -> Blue; in state.aiOwnedTiles -> AiRed; else -> null }
    Box(modifier.background(tile.color).border(2.dp, Ink)
        .clickable(role = Role.Button, onClickLabel = "${tile.title} 상세 보기", onClick = onClick)
        .semantics { contentDescription = "${tile.title}, ${tile.footer}" }.padding(4.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(tile.arrow, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                BoardIcon(
                    tile.icon, Blue,
                    Modifier.weight(1f, fill = false).sizeIn(maxWidth = 38.dp, maxHeight = 38.dp).aspectRatio(1f),
                    monochrome = true,
                )
                Text(tile.title, color = Ink, fontSize = if (tile.icon == "key") 13.sp else 14.sp,
                    lineHeight = 17.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false)
            }
        }
        // Queued purchases wait their turn instead of showing the new stamp prematurely.
        val waiting = state.pendingPurchases.any { it.tileId == tile.id }
        if (purchase != null || (owned != null && !waiting)) {
            OwnershipStamp(purchase, owned ?: Blue, onPurchaseAnimationFinished,
                Modifier.matchParentSize())
        }
    }
}

@Composable
private fun OwnershipStamp(event: TilePurchaseUiEvent?, settledColor: Color,
    onFinished: (String) -> Unit, modifier: Modifier) {
    val progress = remember(event?.eventId) { Animatable(if (event == null) 1f else 0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(event?.eventId) {
        if (event != null) {
            progress.animateTo(1f, tween(650))
            latestOnFinished(event.eventId)
        }
    }
    val p = progress.value
    val stampScale = when {
        p < .55f -> 1.28f - .43f * (p / .55f)
        p < .75f -> .85f + .3f * ((p - .55f) / .2f)
        else -> 1.15f - .15f * ((p - .75f) / .25f)
    }
    val tint = when (event?.ownerId) {
        GameBoardPlayerId.P1 -> Blue
        GameBoardPlayerId.P2 -> AiRed
        null -> settledColor
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        // At 12 degrees the rotated square spans 1.186 times its side.
        val side = minOf(42.dp, minOf(maxWidth, maxHeight) * .60f)
        Image(
            painter = painterResource(R.drawable.popcorn_ownership_stamp),
            contentDescription = if (tint == Blue) "플레이어 소유 도장" else "AI 소유 도장",
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(side).graphicsLayer {
                scaleX = stampScale
                scaleY = stampScale
                val inset = size.width * (1.19f * stampScale - 1f) / 2f
                translationX = inset
                translationY = inset
                rotationZ = -12f
                alpha = .45f + p * .55f
            },
        )
    }
}

@Composable
private fun BoardPawn(
    position: Int, ai: Boolean, sameTile: Boolean,
    tileWidth: Dp, tileHeight: Dp, gap: Dp, moving: Boolean, portrait: Int,
) {
    val tile = Tiles.getOrNull(position) ?: return
    val availableWidth = if (sameTile) (tileWidth - 6.dp) / 2 else tileWidth - 4.dp
    val pawnSize = minOf(42.dp, availableWidth, tileHeight - 4.dp).coerceAtLeast(0.dp)
    val halfSeparation = (pawnSize + 2.dp) / 2
    val spacing = if (sameTile) (if (ai) halfSeparation else -halfSeparation) else 0.dp
    val x by animateDpAsState(
        (tileWidth + gap) * tile.column + (tileWidth - pawnSize) / 2 + spacing,
        tween(PawnHopMillis, easing = FastOutSlowInEasing), label = "Pawn X",
    )
    val y by animateDpAsState(
        (tileHeight + gap) * tile.row + (tileHeight - pawnSize) / 2,
        tween(PawnHopMillis, easing = FastOutSlowInEasing), label = "Pawn Y",
    )
    val lift = remember { Animatable(0f) }
    LaunchedEffect(position, moving) {
        lift.snapTo(0f)
        if (moving) {
            lift.animateTo(1f, tween(PawnHopMillis / 2))
            lift.animateTo(0f, tween(PawnHopMillis / 2))
        }
    }
    Box(Modifier.zIndex(if (moving) 2f else 1f)
        .offset { IntOffset(x.roundToPx(), (y - 12.dp * lift.value).roundToPx()) }
        .size(pawnSize).background(FinPopColors.Cream, CircleShape)
        .border(3.dp, if (ai) AiRed else FinPopColors.DeepBlue, CircleShape).semantics { contentDescription = if (ai) "AI 현재 위치" else "내 현재 위치" },
        contentAlignment = Alignment.Center) {
        Image(painterResource(portrait), contentDescription = null, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
private fun RollingDice(state: GameBoardUiState, onRollDice: (GameBoardPlayerId) -> Unit) {
    val rolling = state.isRolling
    val progress = remember(rolling, state.dicePlayerId) { Animatable(0f) }
    LaunchedEffect(progress) {
        if (rolling) progress.animateTo(1f, tween(900, easing = LinearOutSlowInEasing))
    }
    val colorOwner = if (rolling) state.dicePlayerId else state.currentPlayerId
    val rollerName = if (state.dicePlayerId == GameBoardPlayerId.P1) "플레이어" else "AI"
    val dotColor = if (colorOwner == GameBoardPlayerId.P1) Blue else AiRed
    val phase = progress.value
    val face = if (rolling) (phase * 24).toInt() % 6 + 1 else state.diceValue
    Box(Modifier.size(80.dp)
        .graphicsLayer {
            rotationZ = if (rolling) phase * 720f else 0f
            translationY = if (rolling) (-kotlin.math.abs(kotlin.math.sin(phase * Math.PI * 3)) * 16.dp.toPx()).toFloat() else 0f
        }
        .hardShadow(4f).background(FinPopColors.Cream, RoundedCornerShape(8.dp))
        .border(2.dp, Ink, RoundedCornerShape(8.dp))
        .clickable(enabled = state.canRollDice && state.isPlayerTurn && !rolling && state.playerTurnsRemaining > 0,
            role = Role.Button, onClickLabel = "주사위 굴리기", onClick = { onRollDice(state.currentPlayerId) })
        .semantics { contentDescription = if (rolling) "$rollerName 주사위 굴리는 중" else "$rollerName 주사위 ${state.diceValue}" }
        .padding(13.dp)) {
        DiceFace(face, Modifier.fillMaxSize(), dotColor = dotColor)
    }
}

@Composable
internal fun DiceFace(value: Int, modifier: Modifier, dotColor: Color = Blue, background: Color = Color.Transparent) {
    val face = value.coerceIn(1, 6)
    Canvas(modifier.semantics { contentDescription = "주사위 $face" }) {
        drawRect(background)
        val points = buildList {
            if (face % 2 == 1) add(.5f to .5f)
            if (face >= 2) { add(.2f to .2f); add(.8f to .8f) }
            if (face >= 4) { add(.8f to .2f); add(.2f to .8f) }
            if (face == 6) { add(.2f to .5f); add(.8f to .5f) }
        }
        points.forEach { (x, y) -> drawCircle(dotColor, size.minDimension * .13f, Offset(size.width * x, size.height * y)) }
    }
}

private fun Modifier.hardShadow(offset: Float = 3f) = drawBehind {
    drawRoundRect(Ink, Offset(offset.dp.toPx(), offset.dp.toPx()), size, CornerRadius(3.dp.toPx()))
}

private val IconPaths = mapOf(
    "person" to "M9 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M5 21v-4q0-5 7-5t7 5v4z",
    "robot" to "M4 7h16v14H4zM12 3v4M9 3h6M1 11v6M23 11v6M8 11v3M16 11v3M9 17h6",
    "island" to "M1 4l6 3 5-3 5 3 6-3v16l-6 3-5-3-5 3-6-3zM7 7v16M12 4v16M17 7v16",
    "deposit" to "M3 4h18v16H3zM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M12 10v4M10 12h4",
    "savings" to "M5 7h14v3H5zM5 13h14v3H5zM5 19h14v3H5zM9 3h6v3H9z",
    "key" to "M3 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0M13 12h9M18 12v4M21 12v3M7 12h2",
    "rate" to "M5 19L19 5M4 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M16 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
    "asset" to "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20M12 2v20M2 12h20",
    "fund" to "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20M12 2v10l7 5",
    "flag" to "M4 23V2M4 4h17l-3 6 3 5H4",
    "stock" to "M2 20l6-7 5 3 8-12M15 4h6v6",
    "bond" to "M4 2h16v20H4zM7 6h10M7 10h10M11 16a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    "hourglass" to "M5 2h14M5 22h14M6 2v5l6 5-6 5v5M18 2v5l-6 5 6 5v5",
    "chart" to "M1 22h22M3 21v-5h4v5M9 21V11h4v10M15 21V6h4v15M21 21V2",
    "coin" to "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20M15 7h-5q-4 4 2 5t-2 5h-2M12 5v14",
).mapValues { (_, path) -> PathParser().parsePathString(path).toPath() }

@Composable
internal fun BoardIcon(kind: String, tint: Color, modifier: Modifier = Modifier, monochrome: Boolean = false) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val path = IconPaths[kind] ?: return@scale
            if (kind == "island") drawPath(path, if (monochrome) tint.copy(alpha = .3f) else Color(0xFF10B981))
            if (kind == "flag") drawPath(path, Blue.copy(alpha = .3f))
            drawPath(path, tint, style = Stroke(1.8f))
        }
    }
}

@Preview(name = "Board · reference", showBackground = true, widthDp = 390, heightDp = 912)
@Preview(name = "Board · compact", showBackground = true, widthDp = 360, heightDp = 640)
@Preview(name = "Board · short", showBackground = true, widthDp = 320, heightDp = 480)
@Preview(name = "Board · landscape", showBackground = true, widthDp = 800, heightDp = 400)
@Preview(name = "Board · large text", showBackground = true, widthDp = 390, heightDp = 844, fontScale = 1.5f)
@Composable
private fun MainGameBoardPreview() {
    // Interactive preview only; production dice results come from the game owner.
    var dice by remember { mutableIntStateOf(4) }
    var rolling by remember { mutableStateOf(false) }
    LaunchedEffect(rolling) {
        if (rolling) {
            delay(900)
            dice = Random.nextInt(1, 7)
            rolling = false
        }
    }
    MaterialTheme {
        MainGameBoardScreen({}, {}, { if (!rolling) rolling = true }, {},
            state = GameBoardUiState(diceValue = dice, isRolling = rolling))
    }
}

@Preview(name = "Board · AI dice", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun AiDicePreview() {
    MaterialTheme {
        MainGameBoardScreen({}, {}, {}, {}, state = GameBoardUiState(
            currentPlayerId = GameBoardPlayerId.P2, dicePlayerId = GameBoardPlayerId.P2,
            diceValue = 6,
        ))
    }
}

/** Interactive Preview: tapping a purchasable tile simulates a confirmed purchase. */
@Preview(name = "Board · purchase stamp demo", showBackground = true, widthDp = 390, heightDp = 912)
@Composable
private fun PurchaseStampPreview() {
    var state by remember { mutableStateOf(GameBoardUiState()) }
    var sequence by remember { mutableIntStateOf(0) }
    MaterialTheme {
        MainGameBoardScreen({}, {}, {}, { tileId ->
            if (tileId in setOf(1, 2, 4, 5, 6, 8, 9, 11, 12, 13)) {
                sequence++
                state = state.withPurchase(TilePurchaseUiEvent("preview-$sequence", tileId,
                    if (sequence % 2 == 1) GameBoardPlayerId.P1 else GameBoardPlayerId.P2))
            }
        }, state = state, onPurchaseAnimationFinished = { eventId ->
            state = state.purchaseAnimationFinished(eventId)
        })
    }
}
