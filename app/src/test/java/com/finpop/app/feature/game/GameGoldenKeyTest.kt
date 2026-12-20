package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.time.Instant

class GameGoldenKeyTest {
    private val user="11111111-1111-4111-8111-111111111111"
    private val eventId="44444444-4444-4444-8444-444444444444"
    private val event=ServerGoldenEvent(eventId,"STEAL_TILE","P1",fixtureTurnId,3,
        listOf(ServerGoldenCandidate(1,190,"P2"),ServerGoldenCandidate(6,240,"P2")),"2030-01-01T00:00:30Z")
    private val receipt=ServerGoldenEventResult(eventId,"STEAL_TILE","P1",fixtureTurnId,3,0,3,3,"MANUAL",1,"P2","P1")
    private fun pending(actor:String="P1")=fixtureGame("EVENT_PENDING",actor,3).copy(pendingEvent=event.copy(playerId=actor))
    private fun reviewed(actor:String="P1")=fixtureGame("TURN_REVIEW",actor,4).copy(lastEventResult=receipt.copy(playerId=actor))
    private fun store(journal:GameRecoveryJournal=MemoryGameRecoveryJournal(),api:GameGateway)=GameSessionStore(api,
        CoroutineScope(SupervisorJob()+Dispatchers.Unconfined),pause={},journal=journal).also {it.bindUser(user)}

    @Test fun userSelectionSendsServerTileAndEventId() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;ServerGameReply(if(c.operation==GameOperation.EVENT_DECISION)reviewed() else pending())}
        s.start();s.chooseGoldenTarget(6)
        assertEquals(GameOperation.EVENT_DECISION,calls.last().operation)
        assertEquals(6,calls.last().body["targetTileId"]!!.jsonPrimitive.int)
        assertEquals(eventId,calls.last().body["eventInstanceId"]!!.jsonPrimitive.content)
    }

    @Test fun candidateOutsideServerListIsNotSubmitted() {
        val calls=mutableListOf<GameCommand>();val s=store {c->calls+=c;ServerGameReply(pending())}
        s.start();s.chooseGoldenTarget(3);s.chooseGoldenTarget(8);assertEquals(1,calls.size)
    }

    @Test fun eventResultMustBeConfirmedBeforeTurnCompletion() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;ServerGameReply(if(c.operation==GameOperation.COMPLETE)fixtureGame("TURN_READY","P2",5) else reviewed())}
        s.start();s.finishUserResult();s.advance();assertEquals(1,calls.size)
        s.acknowledgeGoldenEvent();s.advance();assertEquals(GameOperation.COMPLETE,calls.last().operation)
    }

    @Test fun aiSelectsThenWaitsForResultConfirmation() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->calls+=c;ServerGameReply(when(c.operation){
            GameOperation.CREATE -> pending("P2")
            GameOperation.AI_EVENT_DECISION -> reviewed("P2")
            else -> fixtureGame("TURN_READY","P1",5)
        })};s.start();s.advance();assertEquals(GameOperation.AI_EVENT_DECISION,calls.last().operation)
        s.advance();assertEquals(2,calls.size);s.acknowledgeGoldenEvent();s.advance()
        assertEquals(GameOperation.AI_COMPLETE,calls.last().operation)
    }

    @Test fun pausedEventCannotSelectTimeoutOrAdvance() {
        val calls=mutableListOf<GameCommand>();val s=store {c->calls+=c;ServerGameReply(pending().copy(status="PAUSED"))}
        s.start();s.chooseGoldenTarget(1);s.timeoutGoldenEvent();s.advance();assertEquals(1,calls.size)
        assertNull(s.state.value.goldenKeyUiState())
    }

    @Test fun lostEventDecisionIsRetriedWithSameKeyAndFreshRead() {
        val journal=MemoryGameRecoveryJournal();val first=store(journal) {c->
            if(c.operation==GameOperation.EVENT_DECISION)throw IOException();ServerGameReply(pending())
        };first.start();first.chooseGoldenTarget(1);val original=first.state.value.pending!!
        val calls=mutableListOf<GameCommand>();val restored=store(journal) {c->calls+=c;ServerGameReply(reviewed())}
        restored.start();assertEquals(original,calls.first());assertEquals(GameOperation.GET,calls.last().operation)
        assertEquals(receipt,restored.state.value.game!!.lastEventResult)
    }

    @Test fun confirmedEventIsNotShownAgainAfterRestart() {
        val journal=MemoryGameRecoveryJournal();val api=GameGateway {ServerGameReply(reviewed())}
        val first=store(journal,api);first.start();first.acknowledgeGoldenEvent()
        val restored=store(journal,api);restored.start()
        assertEquals(eventId,restored.state.value.acknowledgedGoldenEvent)
        assertNull(restored.state.value.goldenKeyUiState())
        assertTrue(restored.state.value.finishAfterPurchase)
    }

    @Test fun pendingEventRestoresItsIdAndOriginalDeadline() {
        val journal=MemoryGameRecoveryJournal();val api=GameGateway {ServerGameReply(pending())}
        store(journal,api).start();val restored=store(journal,api);restored.start()
        assertEquals(event,restored.state.value.game!!.pendingEvent)
    }

    @Test fun popupContractProvidesMappedCandidatesAndThirtySecondCountdown() {
        val ui=GameSessionUi(game=pending())
        val start=Instant.parse("2030-01-01T00:00:00Z").toEpochMilli()
        val card=ui.goldenKeyUiState(start)!!
        assertEquals(30,card.secondsRemaining);assertTrue(card.canSelect)
        assertEquals(1,card.candidates.first().serverTileId);assertEquals(8,card.candidates.first().boardTileId)
        assertEquals(0,ui.goldenKeyUiState(start+30000)!!.secondsRemaining)
        assertFalse(ui.goldenKeyUiState(start+30000)!!.canSelect)
    }

    @Test fun movingAndRecoveringDoNotExposeEventPopup() {
        assertNull(GameSessionUi(game=pending(),rolling=true).goldenKeyUiState())
        assertNull(GameSessionUi(game=reviewed(),recovering=true).goldenKeyUiState())
    }

    @Test fun confirmationSaveFailureCannotCompleteTurn() {
        var fail=false;val memory=MemoryGameRecoveryJournal()
        val journal=object:GameRecoveryJournal {
            override suspend fun read(userId:String)=memory.read(userId)
            override suspend fun write(userId:String,record:GameRecoveryRecord){if(fail)throw IOException();memory.write(userId,record)}
        }
        val calls=mutableListOf<GameCommand>();val s=store(journal) {c->calls+=c;ServerGameReply(reviewed())}
        s.start();fail=true;s.acknowledgeGoldenEvent();s.advance()
        assertNull(s.state.value.acknowledgedGoldenEvent);assertNotNull(s.state.value.error);assertEquals(1,calls.size)
    }

    @Test fun actualServerJsonIncludesPendingAndResolvedEventContracts() = runBlocking {
        val snapshot=pending()
        val repo=RemoteGameRepository("https://example.supabase.co","public",{"user"},{"refreshed"},
            GameHttpTransport {_,_,_->GameHttpResult(200,buildJsonObject {put("data",Json.encodeToJsonElement(snapshot))}.toString())})
        assertEquals(event,repo.execute(GameCommand(GameOperation.GET,fixtureGameId)).game.pendingEvent)
    }

    @Test fun cronWinningTimeoutRaceIsRecoveredByFreshRead() {
        val calls=mutableListOf<GameCommand>()
        val s=store {c->
            calls+=c
            if(c.operation==GameOperation.EVENT_TIMEOUT)throw GameApiException("STATE_CONFLICT","예약 작업 선처리")
            ServerGameReply(if(c.operation==GameOperation.GET)reviewed() else pending())
        };s.start();s.timeoutGoldenEvent()
        assertEquals(listOf(GameOperation.CREATE,GameOperation.EVENT_TIMEOUT,GameOperation.GET),calls.map {it.operation})
        assertNull(s.state.value.error);assertNull(s.state.value.pending);assertEquals(receipt,s.state.value.game!!.lastEventResult)
    }
}
