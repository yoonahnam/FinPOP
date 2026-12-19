package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class IslandPopupTest {
    private fun island(phase: String, waits: Int = 1, turns: Int = 5) = fixtureGame(phase).let { game ->
        game.copy(players = game.players.map {
            if (it.playerId == "P1") it.copy(position = 7, islandWaitTurns = waits, remainingTurns = turns) else it
        })
    }

    @Test fun arrivalAndTheFollowingRestUseDifferentStagesIncludingTheFinalTurn() {
        assertEquals(IslandPopupStage.Arrival, GameSessionUi(game = island("TURN_REVIEW")).islandPopupStage())
        assertEquals(IslandPopupStage.Rest, GameSessionUi(game = island("TURN_READY")).islandPopupStage())
        assertEquals(IslandPopupStage.Arrival,
            GameSessionUi(game = island("TURN_REVIEW", waits = 0, turns = 0)).islandPopupStage())
        assertNull(GameSessionUi(game = island("TURN_READY", waits = 0)).islandPopupStage())
    }

    @Test fun movementRecoveryPausedAndAiStatesDoNotShowTheUserIslandTicket() {
        val ui = GameSessionUi(game = island("TURN_REVIEW"))
        assertNull(ui.copy(rolling = true).islandPopupStage())
        assertNull(ui.copy(animatedPosition = 6).islandPopupStage())
        assertNull(ui.copy(recovering = true).islandPopupStage())
        assertNull(ui.copy(game = ui.game!!.copy(status = "PAUSED")).islandPopupStage())
        assertNull(ui.copy(game = ui.game!!.copy(currentPlayerId = "P2")).islandPopupStage())
        assertNull(GameSessionUi(game = fixtureGame("TURN_REVIEW")).islandPopupStage())
    }

    @Test fun arrivalConfirmationCompletesTheCurrentTurnWithoutConsumingTheFutureRest() {
        val calls = mutableListOf<GameCommand>()
        val game = island("TURN_REVIEW")
        val session = GameSessionStore(GameGateway { calls += it; ServerGameReply(game) },
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), pause = {})
        session.bindUser("user")
        session.start()
        calls.clear()
        session.finishUserResult()
        assertEquals(listOf(GameOperation.COMPLETE), calls.map { it.operation })
        assertEquals(1, session.state.value.game!!.player("P1").islandWaitTurns)
    }

    @Test fun restConfirmationRequestsASkipWithoutRollingTheDiceOrChangingGoldLocally() {
        val calls = mutableListOf<GameCommand>()
        val game = island("TURN_READY")
        val session = GameSessionStore(GameGateway { calls += it; ServerGameReply(game) },
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), pause = {})
        session.bindUser("user")
        session.start()
        calls.clear()
        session.skipIsland()
        assertEquals(listOf(GameOperation.SKIP_ISLAND), calls.map { it.operation })
        assertEquals(700, session.state.value.game!!.player("P1").gameGold)
    }

    @Test fun aiArrivalWaitsForConfirmationAndDoesNotRepeatForGoldenKey() {
        val base = fixtureGame("TURN_REVIEW", "P2")
        val game = base.copy(players = base.players.map {
            if (it.playerId == "P2") it.copy(position = 7, islandWaitTurns = 1) else it
        })
        val calls = mutableListOf<GameOperation>()
        val session = GameSessionStore(GameGateway {
            calls += it.operation
            ServerGameReply(if (it.operation == GameOperation.AI_COMPLETE) fixtureGame(version = 3) else game)
        }, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), pause = {})
        session.start()
        val ui = session.state.value
        assertEquals(IslandPopupStage.Arrival, ui.islandPopupStage("P2"))
        assertNull(ui.copy(animatedPosition = 6).islandPopupStage("P2"))
        assertNull(ui.copy(game = game.copy(phase = "TURN_READY")).islandPopupStage("P2"))
        val event = ServerGoldenEventResult("event", "MOVE_ISLAND", "P2", fixtureTurnId, 3, 0, 3, 7, "AUTO")
        assertNull(ui.copy(game = game.copy(lastEventResult = event)).islandPopupStage("P2"))
        session.advance()
        assertEquals(listOf(GameOperation.CREATE), calls)
        session.confirmAiIslandArrival()
        session.confirmAiIslandArrival()
        assertEquals(listOf(GameOperation.CREATE, GameOperation.AI_COMPLETE), calls)
    }
}
