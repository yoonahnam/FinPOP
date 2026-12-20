package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class GameInitiativeTest {
    private val user="11111111-1111-4111-8111-111111111111"
    private val result=ServerInitiativeResult(fixtureGameId,fixtureTurnId,
        listOf(ServerInitiativeRoll(4,4),ServerInitiativeRoll(2,6)),"P2")
    private fun ready()=fixtureGame(actor="P2",version=2)
    private fun pending()=fixtureGame("INITIATIVE_PENDING",version=1).copy(currentPlayerId=null,currentTurnId=null)
    private fun store(journal:GameRecoveryJournal=MemoryGameRecoveryJournal(), api:GameGateway)=GameSessionStore(api,
        CoroutineScope(SupervisorJob()+Dispatchers.Unconfined),pause={},journal=journal).also {it.bindUser(user)}
    private fun gameReply(c:GameCommand)=when(c.operation) {
        GameOperation.CREATE -> ServerGameReply(pending())
        GameOperation.INITIATIVE -> ServerGameReply(ready(),initiativeResult=result)
        else -> ServerGameReply(ready())
    }

    @Test fun automaticAdvanceRequestsInitiativeOnlyOnceAndWaitsBeforeAi() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;gameReply(c)}
        s.start();s.advance();repeat(4){s.advance()}
        assertEquals(listOf(GameOperation.CREATE,GameOperation.INITIATIVE),calls.map {it.operation})
        assertEquals(result,s.state.value.initiativeResult);assertEquals(5,s.state.value.initiativeSecondsRemaining)
        assertFalse(s.state.value.game!!.toFinalBoardState(s.state.value).canRollDice)
    }

    @Test fun fifthTickStartsGameAndAiOnlyAfterEntry() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;gameReply(c)};s.start();s.advance()
        repeat(4){s.tickInitiative();s.advance()};assertNotNull(s.state.value.initiativeResult)
        assertEquals(1,s.state.value.initiativeSecondsRemaining)
        s.tickInitiative();assertNull(s.state.value.initiativeResult);s.advance()
        assertEquals(GameOperation.AI_ROLL,calls.last().operation)
    }

    @Test fun startButtonAndTimerCannotReissueInitiative() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;gameReply(c)};s.start();s.advance();s.enterBoard();repeat(5){s.tickInitiative()};s.enterBoard()
        assertNull(s.state.value.initiativeResult);assertEquals(1,calls.count {it.operation==GameOperation.INITIATIVE})
        assertEquals(2,calls.size)
    }

    @Test fun humanCannotRollUntilResultIsConfirmed() {
        val calls=mutableListOf<GameCommand>()
        val human=result.copy(rolls=listOf(ServerInitiativeRoll(6,2)),firstPlayerId="P1")
        val s=store {c->calls+=c;when(c.operation){
            GameOperation.CREATE -> ServerGameReply(pending())
            GameOperation.INITIATIVE -> ServerGameReply(fixtureGame(),initiativeResult=human)
            else -> ServerGameReply(fixtureGame())
        }};s.start();s.advance();s.roll();assertEquals(2,calls.size)
        s.enterBoard();s.roll();assertEquals(GameOperation.ROLL,calls.last().operation)
    }

    @Test fun backgroundStopsCountdownUntilServerRefreshOnReturn() {
        val s=store {c->gameReply(c)};s.start();s.advance();s.tickInitiative();s.setForeground(false)
        repeat(8){s.tickInitiative()};assertEquals(4,s.state.value.initiativeSecondsRemaining)
        s.setForeground(true);assertEquals(4,s.state.value.initiativeSecondsRemaining)
        s.tickInitiative();assertEquals(3,s.state.value.initiativeSecondsRemaining)
    }

    @Test fun restartBeforeEntryRestoresResultWithoutAnotherRoll() {
        val journal=MemoryGameRecoveryJournal();val calls=mutableListOf<GameCommand>()
        val api=GameGateway {c->calls+=c;gameReply(c)}
        val first=store(journal,api);first.start();first.advance();calls.clear()
        val restored=store(journal,api);restored.start();restored.advance()
        assertEquals(listOf(GameOperation.GET),calls.map {it.operation});assertEquals(result,restored.state.value.initiativeResult)
    }

    @Test fun restartAfterEntryDoesNotRepeatPopupOrInitiative() {
        val journal=MemoryGameRecoveryJournal();val calls=mutableListOf<GameCommand>()
        val api=GameGateway {c->calls+=c;gameReply(c)}
        val first=store(journal,api);first.start();first.advance();first.enterBoard();calls.clear()
        val restored=store(journal,api);restored.start()
        assertNull(restored.state.value.initiativeResult);assertEquals(listOf(GameOperation.GET),calls.map {it.operation})
        restored.advance();assertEquals(GameOperation.AI_ROLL,calls.last().operation)
    }

    @Test fun lostInitiativeResponseReusesKeyThenShowsServerResult() {
        val journal=MemoryGameRecoveryJournal()
        val first=store(journal) {c->if(c.operation==GameOperation.INITIATIVE)throw IOException();gameReply(c)}
        first.start();first.advance();val original=first.state.value.pending!!
        val calls=mutableListOf<GameCommand>()
        val restored=store(journal) {c->calls+=c;gameReply(c)};restored.start();restored.advance()
        assertEquals(original,calls.first());assertEquals(GameOperation.GET,calls.last().operation)
        assertEquals(result,restored.state.value.initiativeResult);assertEquals(2,calls.size)
    }

    @Test fun alreadyAdvancedGameDiscardsObsoleteInitiativePopup() {
        val journal=MemoryGameRecoveryJournal();val first=store(journal) {c->gameReply(c)}
        first.start();first.advance()
        val restored=store(journal) {ServerGameReply(fixtureGame("QUIZ_OPEN","P2",3,quiz=fixtureQuiz()))}
        restored.start();assertNull(restored.state.value.initiativeResult)
    }

    @Test fun failedEntrySaveCannotStartAiOrHideResult() {
        val memory=MemoryGameRecoveryJournal();var fail=false
        val journal=object:GameRecoveryJournal {
            override suspend fun read(userId:String)=memory.read(userId)
            override suspend fun write(userId:String,record:GameRecoveryRecord){if(fail)throw IOException();memory.write(userId,record)}
        }
        val calls=mutableListOf<GameCommand>();val s=store(journal) {c->calls+=c;gameReply(c)}
        s.start();s.advance();fail=true;s.enterBoard();s.advance()
        assertNotNull(s.state.value.initiativeResult);assertNotNull(s.state.value.error);assertEquals(2,calls.size)
    }

    @Test fun pausedGameDoesNotAutoStartOrCountDown() {
        val journal=MemoryGameRecoveryJournal();val first=store(journal) {c->gameReply(c)}
        first.start();first.advance()
        val calls=mutableListOf<GameCommand>()
        val s=store(journal) {c->calls+=c;ServerGameReply(ready().copy(status="PAUSED"))}
        s.start();repeat(5){s.tickInitiative();s.advance()};s.enterBoard()
        assertNotNull(s.state.value.initiativeResult);assertEquals(1,calls.size)
    }

    private fun repository(first:String="P2", rolls:List<ServerInitiativeRoll> = result.rolls) = RemoteGameRepository(
        "https://example.supabase.co","public",{"user"},{"refreshed"},GameHttpTransport {_,_,_->
            GameHttpResult(200,buildJsonObject {put("data",buildJsonObject {
                put("game",Json.encodeToJsonElement(ready()));put("rolls",Json.encodeToJsonElement(rolls));put("firstPlayerId",first)
            })}.toString())
        })

    @Test fun serverTieHistoryAndWinnerAreDecoded() = runBlocking {
        val reply=repository().execute(GameCommand(GameOperation.INITIATIVE,fixtureGameId,buildJsonObject {put("expectedVersion",1)}))
        assertEquals(result,reply.initiativeResult)
    }

    @Test fun invalidDiceTieOrWinnerDoesNotInventAResult() = runBlocking {
        for((first,rolls) in listOf(
            "P1" to result.rolls,
            "P2" to listOf(ServerInitiativeRoll(2,2)),
            "P2" to listOf(ServerInitiativeRoll(0,6)),
            "P2" to listOf(ServerInitiativeRoll(2,3),ServerInitiativeRoll(1,6))
        )) {
            try {repository(first,rolls).execute(GameCommand(GameOperation.INITIATIVE,fixtureGameId));fail("잘못된 결과는 거절해야 합니다.")}
            catch(e:GameApiException){assertFalse(e.definitive);assertEquals("INVALID_SERVER_RESPONSE",e.code)}
        }
    }
}
