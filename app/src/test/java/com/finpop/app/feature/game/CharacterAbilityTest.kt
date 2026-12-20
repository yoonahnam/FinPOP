package com.finpop.app.feature.game

import com.finpop.app.data.game.remote.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CharacterAbilityTest {
    private val reward=ServerAbilityReward("ability-event","P1","CARAMEL",1,"SWEET_CORRECT","QUIZ",fixtureAttemptId,30)

    @Test fun serverCharacterSnapshotAndRewardsAreDecoded(): Unit = runBlocking {
        val body="""{"data":{"gameId":"11111111-1111-4111-8111-111111111111","phase":"TURN_REVIEW","stateVersion":5,"abilityRulesVersion":"popcorn-3-v1","currentPlayerId":"P1","players":[{"playerId":"P1","gameGold":620,"remainingTurns":6,"position":1,"characterId":"ONION","characterLevel":5,"abilityState":{"triggerCount":3}},{"playerId":"P2","gameGold":760,"remainingTurns":7,"position":0,"characterId":"CHEESE","characterLevel":1}],"tiles":[],"abilityEvents":[{"eventId":"ability-event","playerId":"P1","characterId":"ONION","characterLevel":5,"abilityId":"LAYERED_SAFETY","triggerKind":"QUIZ","triggerId":"22222222-2222-4222-8222-222222222222","amount":60}]}}"""
        val repo=RemoteGameRepository("https://example.supabase.co","public",{"user"},{"refreshed"},GameHttpTransport {_,_,_->GameHttpResult(200,body)})
        val game=repo.execute(GameCommand(GameOperation.GET,fixtureGameId)).game
        assertEquals("ONION",game.player("P1").characterId);assertEquals(5,game.player("P1").characterLevel)
        assertEquals(3,game.player("P1").abilityState.triggerCount);assertEquals(60,game.abilityEvents.single().amount)
    }

    @Test fun displayedOnionCompensationUsesActualServerAmount() {
        val onion=reward.copy(characterId="ONION",characterLevel=5,abilityId="LAYERED_SAFETY",amount=60)
        assertEquals("어니언 방문 금액 보전 +60G",abilityRewardText(listOf(onion)))
        assertEquals("카라멜 정답 보너스 +30G",abilityRewardText(listOf(reward)))
        assertNull(abilityRewardText(emptyList()))
    }

    @Test fun refreshDoesNotAddTheSameServerBonusAgain() {
        val game=fixtureGame("PURCHASE_PENDING",version=4,result=fixtureResult().copy(abilityEvents=listOf(reward)))
            .copy(players=fixtureGame().players.map {if(it.playerId=="P1")it.copy(gameGold=730,characterId="CARAMEL",abilityState=ServerAbilityState(1)) else it},abilityEvents=listOf(reward))
        val s=GameSessionStore(GameGateway {ServerGameReply(game)},CoroutineScope(SupervisorJob()+Dispatchers.Unconfined),pause={})
        s.start();repeat(3){s.refresh()}
        assertEquals(730,s.state.value.game!!.player("P1").gameGold);assertEquals(1,s.state.value.game!!.player("P1").abilityState.triggerCount)
        assertEquals(1,s.state.value.game!!.lastQuizResult!!.abilityEvents.size)
    }

    @Test fun earlierServerPayloadStillDecodesWithoutAbilityFields(): Unit = runBlocking {
        val old="""{"data":{"gameId":"11111111-1111-4111-8111-111111111111","phase":"TURN_READY","stateVersion":2,"players":[{"playerId":"P1","gameGold":700,"remainingTurns":7,"position":0}],"tiles":[]}}"""
        val repo=RemoteGameRepository("https://example.supabase.co","public",{"user"},{"refreshed"},GameHttpTransport {_,_,_->GameHttpResult(200,old)})
        val game=repo.execute(GameCommand(GameOperation.GET,fixtureGameId)).game
        assertTrue(game.abilityEvents.isEmpty());assertNull(game.abilityRulesVersion);assertEquals(700,game.player("P1").gameGold)
    }
}
