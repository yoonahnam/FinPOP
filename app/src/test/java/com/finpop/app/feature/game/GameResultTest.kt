package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class GameResultTest {
    private val payload = """{"gameId":"11111111-1111-4111-8111-111111111111","status":"FINISHED","winnerPlayerId":"P1","myResult":"WIN","players":[{"playerId":"P1","gameGold":710,"ownedTileValue":190,"totalAssets":900},{"playerId":"P2","gameGold":660,"ownedTileValue":0,"totalAssets":660}],"reward":{"pointsGranted":10,"goldGranted":200,"goldStatus":"GRANTED"},"account":{"totalPoints":10,"userLevel":2,"walletGold":225,"completedGameCount":1,"nextQuizStage":1},"newlyUnlockedCharacters":["CARAMEL"],"finishedAt":"2026-12-03T00:00:00Z","rewardRulesVersion":"net-assets-v1"}"""
    private val json = Json { ignoreUnknownKeys = true }
    private fun finished() = fixtureGame("FINISHED").copy(status = "FINISHED",
        currentPlayerId = null, currentTurnId = null,
        result = json.decodeFromString<ServerGameResult>(payload), rewardGranted = true, completedCountIncremented = true)

    @Test fun serverNetRewardAndAccountTotalsAreReadWithoutRecalculating() {
        val game = finished()
        val result = GameSessionUi(game = game).gameResultUiState()!!.result!!
        assertEquals(200L, result.reward.goldGranted)
        assertEquals(900L, result.players.first().totalAssets)
        assertEquals(225L, result.account.walletGold)
        assertEquals(listOf("CARAMEL"), result.newlyUnlockedCharacters)
    }

    @Test fun resultWaitsUntilMovementAndRecoveryFinish() {
        val ui = GameSessionUi(game = finished())
        assertNotNull(ui.gameResultUiState())
        assertNull(ui.copy(rolling = true).gameResultUiState())
        assertNull(ui.copy(animatedPosition = 7).gameResultUiState())
        assertNull(ui.copy(recovering = true).gameResultUiState())
        assertNull(ui.copy(game = fixtureGame()).gameResultUiState())
        assertNull(ui.copy(game = finished().copy(status = "ABANDONED",phase = "ABANDONED")).gameResultUiState())
        assertFalse(ui.copy(busy = true).gameResultUiState()!!.canStartNewGame)
    }

    @Test fun oldFinishedGamesRemainReadableWithoutInventingRewards() {
        val ui = GameSessionUi(game = finished().copy(result = null, rewardGranted = false))
        assertNull(ui.gameResultUiState()!!.result)
    }

    @Test fun remoteSnapshotPreservesThePersistedResultOnRepeatedQueries() = runBlocking {
        val game = finished()
        val response = buildJsonObject { put("data",json.encodeToJsonElement(game)) }.toString()
        val repo = RemoteGameRepository("https://example.supabase.co","public", {"jwt"},{"refresh"},
            GameHttpTransport { _,_,_ -> GameHttpResult(200,response) })
        repeat(2) { assertEquals(game.result,repo.execute(GameCommand(GameOperation.GET,fixtureGameId)).game.result) }
    }
}
