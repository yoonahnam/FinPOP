package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class OwnTileArrivalTest {
    private fun owned() = fixtureGame("TURN_REVIEW").let { game ->
        game.copy(players = game.players.map { if (it.playerId == "P1") it.copy(position = 1) else it },
            tiles = game.tiles.map { if (it.tileId == 1) it.copy(ownerPlayerId = "P1") else it })
    }

    @Test fun ownTileAutomaticallyCompletesOnceAndUsesTheServerNextTurn() {
        val calls = mutableListOf<GameCommand>()
        val game = owned()
        val next = game.copy(phase = "TURN_READY",currentPlayerId = "P2",stateVersion = 3)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val session = GameSessionStore(GameGateway { command ->
            calls += command
            ServerGameReply(if (command.operation == GameOperation.COMPLETE) next else game)
        },scope,pause = {})
        session.bindUser("user");session.start();calls.clear();session.advance()
        assertEquals(listOf(GameOperation.COMPLETE),calls.map { it.operation })
        assertEquals("P2",session.state.value.game!!.currentPlayerId)
        assertEquals(700,session.state.value.game!!.player("P1").gameGold)
        assertFalse(session.state.value.game!!.isOwnTileArrival())
        scope.cancel()
    }

    @Test fun quizPurchaseAndSpecialTilesStillRequireTheirOwnFlow() {
        val game = owned()
        assertTrue(game.isOwnTileArrival())
        assertFalse(game.copy(lastQuizResult = fixtureResult()).isOwnTileArrival())
        assertFalse(game.copy(phase = "PURCHASE_PENDING",pendingPurchase = ServerPurchase(1,190)).isOwnTileArrival())
        assertFalse(game.copy(pendingQuiz = fixtureQuiz()).isOwnTileArrival())
        assertFalse(fixtureGame("TURN_REVIEW").isOwnTileArrival())
        assertFalse(game.copy(status = "PAUSED").isOwnTileArrival())
        assertFalse(game.copy(players = game.players.map { if (it.playerId == "P1") it.copy(position = 7) else it }).isOwnTileArrival())
    }

    @Test fun backgroundOwnedArrivalDoesNotSendAnAutomaticRequest() {
        val calls = mutableListOf<GameCommand>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val session = GameSessionStore(GameGateway { calls += it; ServerGameReply(owned()) },scope,pause = {})
        session.bindUser("user");session.start();session.setForeground(false);calls.clear();session.advance()
        assertTrue(calls.isEmpty())
        scope.cancel()
    }
}
