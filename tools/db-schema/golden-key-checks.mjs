import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

export async function validateGoldenKeys({db,test,rpc,fixedDice,ids,role}) {
 const upgrade=await readFile(new URL('../../docs/api/game-golden-key-update.sql',import.meta.url),'utf8');
 await db.exec(upgrade);
 const configFunction=upgrade.match(/create or replace function finpop_private\.game_config[\s\S]*?\$\$;/)[0];
 const drawFunction=upgrade.match(/create or replace function finpop_private\.draw_golden_key[\s\S]*?\$\$;/)[0];
 const kinds=['STEAL_TILE','GAIN_300','GAIN_200','MOVE_ISLAND','RETURN_TILE','MOVE_START'];
 async function prepare(type,{actor='P1',owners={},gold=700,turns=7,position=0,dice=3}={}) {
  await db.exec('truncate public.game_sessions cascade');
  await db.query('update public.users set completed_game_count=0 where id=$1',[ids.u1]);
  await db.exec(configFunction);
  await db.exec("create or replace function finpop_private.draw_golden_key() returns text language sql as $$ select '"+type+"'::text $$");
  const created=await rpc('create',null,{mode:'AI',characterId:'CHEESE'});assert.equal(created.httpStatus,200);
  const id=created.body.data.gameId;
  const turn=(await db.query('insert into public.game_turns(game_id,player_id) values($1,$2) returning id',[id,actor])).rows[0].id;
  await db.query("update public.game_sessions set phase='TURN_READY',current_player_id=$2,current_turn_id=$3,state_version=2 where id=$1",[id,actor,turn]);
  await db.query('update public.game_players set position=$3,game_gold=$4,remaining_turns=$5 where game_id=$1 and player_id=$2',[id,actor,position,gold,turns]);
  for(const [tile,owner] of Object.entries(owners)) await db.query('update public.game_tiles set owner_player_id=$3 where game_id=$1 and tile_id=$2',[id,Number(tile),owner]);
  await fixedDice(dice);
  const moveKey=crypto.randomUUID();
  const moved=await rpc(actor==='P1'?'roll':'ai-roll',id,{expectedVersion:2},moveKey);assert.equal(moved.httpStatus,200,JSON.stringify(moved));
  const event=(await db.query('select * from public.game_events where game_id=$1',[id])).rows[0];assert.ok(event);
  const version=async()=>(await db.query('select state_version from public.game_sessions where id=$1',[id])).rows[0].state_version;
  const invoke=async(op,extra={},key=crypto.randomUUID(),user=ids.u1)=>rpc(op,id,{expectedVersion:await version(),...extra},key,user);
  const get=async()=>(await rpc('get',id,{},null)).body.data;
  const expire=()=>db.query("update public.game_events set deadline_at=clock_timestamp()-interval '1 second' where id=$1",[event.id]);
  return {id,turn,actor,event,moved,moveKey,version,invoke,get,expire};
 }
 const player=(game,actor='P1')=>game.players.find(p=>p.playerId===actor);
 await test('균등 추첨 함수는 유효한 6종을 모두 반환',async()=>{
  await db.exec(drawFunction);
  const samples=(await db.query('select finpop_private.draw_golden_key() kind from generate_series(1,600)')).rows.map(r=>r.kind);
  assert.deepEqual([...new Set(samples)].sort(),[...kinds].sort());
 });
 for(const type of ['GAIN_200','GAIN_300','MOVE_START','MOVE_ISLAND']) {
  await test(type+' 즉시 효과는 한 번 적용하고 턴은 유지',async()=>{
   const f=await prepare(type);const g=f.moved.body.data.game;const r=g.lastEventResult;
   assert.equal(g.phase,'TURN_REVIEW');assert.equal(g.pendingEvent,null);assert.equal(r.eventType,type);
   assert.equal(player(g).remainingTurns,7);assert.equal(g.pendingQuiz,null);
   assert.equal(player(g).gameGold,type==='GAIN_300'?1030:type==='MOVE_ISLAND'?730:930);
   assert.equal(player(g).position,type==='MOVE_START'?0:type==='MOVE_ISLAND'?7:3);
   assert.deepEqual(await rpc('roll',f.id,{expectedVersion:2},f.moveKey),f.moved);
   assert.equal((await db.query('select count(*)::integer n from public.game_events where game_id=$1',[f.id])).rows[0].n,1);
  });
 }
 await test('음수 잔액에도 이벤트 골드 지급',async()=>{
  const f=await prepare('GAIN_300',{gold:-1000});assert.equal(player(f.moved.body.data.game).gameGold,-670);
 });
 await test('일반 출발 통과와 이벤트 출발 도착은 각각 200G 지급',async()=>{
  const f=await prepare('MOVE_START',{position:13,dice:4});const g=f.moved.body.data.game;
  assert.equal(player(g).gameGold,1130);assert.equal(g.lastEventResult.amount,200);
  assert.equal(f.moved.body.data.events.find(e=>e.type==='START_REWARD').amount,200);
 });
 await test('마지막 턴 무인도 순간이동은 추가 대기 턴을 만들지 않음',async()=>{
  const f=await prepare('MOVE_ISLAND',{turns:1});assert.equal(player(f.moved.body.data.game).islandWaitTurns,0);
  const normal=await prepare('MOVE_ISLAND');assert.equal(player(normal.moved.body.data.game).islandWaitTurns,1);
 });
 await test('두 번째 황금열쇠 칸도 같은 이벤트 처리',async()=>{
  const f=await prepare('GAIN_200',{position:9,dice:1});assert.equal(f.moved.body.data.game.lastEventResult.sourceTileId,10);
 });
 for(const type of ['STEAL_TILE','RETURN_TILE']) {
  await test(type+' 후보가 없으면 재추첨·환급 없이 효과 없음 확정',async()=>{
   const f=await prepare(type);const g=f.moved.body.data.game;
   assert.equal(g.lastEventResult.selectionMode,'NO_TARGET');assert.equal(g.lastEventResult.amount,0);
   assert.equal(g.phase,'TURN_REVIEW');assert.equal(player(g).gameGold,730);
  });
 }
 await test('빼앗기는 상대 일반 칸만 제공하고 사용자 선택을 무료 적용',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2',6:'P2',2:'P1'}});const p=f.moved.body.data.game.pendingEvent;
  assert.deepEqual(p.candidateTiles.map(t=>t.tileId),[1,6]);assert.equal(new Date(p.deadlineAt)-new Date(p.issuedAt),30000);
  const r=await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:1});assert.equal(r.httpStatus,200);
  assert.equal(r.body.data.game.tiles[1].ownerPlayerId,'P1');assert.equal(player(r.body.data.game).gameGold,730);
  assert.equal(r.body.data.eventResult.previousOwnerPlayerId,'P2');assert.equal(r.body.data.eventResult.selectionMode,'MANUAL');
 });
 await test('반납은 환급 없이 내 칸을 미점유로 변경',async()=>{
  const f=await prepare('RETURN_TILE',{owners:{1:'P1',2:'P2'}});
  const r=await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:1});assert.equal(r.httpStatus,200);
  assert.equal(r.body.data.game.tiles[1].ownerPlayerId,null);assert.equal(player(r.body.data.game).gameGold,730);
 });
 await test('후보 밖·다른 이벤트 ID·타인 요청은 효과 없이 거절',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});
  assert.equal((await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:3})).body.error.code,'INVALID_EVENT_TARGET');
  assert.equal((await f.invoke('event-decision',{eventInstanceId:crypto.randomUUID(),targetTileId:1})).body.error.code,'EVENT_ALREADY_RESOLVED');
  assert.equal((await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:1},crypto.randomUUID(),ids.u2)).body.error.code,'FORBIDDEN');
  assert.equal((await f.get()).tiles[1].ownerPlayerId,'P2');
 });
 for(const [type,owners,target] of [['STEAL_TILE',{1:'P2',6:'P2'},6],['RETURN_TILE',{1:'P1',2:'P1'},2]]) {
  await test(type+' 30초 초과 시 AI 기준으로 자동 선택',async()=>{
   const f=await prepare(type,{owners});
   assert.equal((await f.invoke('event-timeout',{eventInstanceId:f.event.id})).body.error.code,'EVENT_NOT_EXPIRED');
   await f.expire();const r=await f.invoke('event-timeout',{eventInstanceId:f.event.id});assert.equal(r.httpStatus,200);
   assert.equal(r.body.data.eventResult.targetTileId,target);assert.equal(r.body.data.eventResult.selectionMode,'TIMEOUT');
  });
 }
 await test('마감 후 수동 선택도 사용자 대상 대신 자동 기준 적용',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2',6:'P2'}});await f.expire();
  const r=await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:1});assert.equal(r.body.data.eventResult.targetTileId,6);
 });
 for(const [type,owners,target] of [['STEAL_TILE',{1:'P1',6:'P1'},6],['RETURN_TILE',{1:'P2',2:'P2'},2]]) {
  await test('AI '+type+' 대상 선택',async()=>{
   const f=await prepare(type,{actor:'P2',owners});
   assert.equal((await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:target})).body.error.code,'NOT_YOUR_TURN');
   const r=await f.invoke('ai-event-decision',{eventInstanceId:f.event.id});assert.equal(r.httpStatus,200);
   assert.equal(r.body.data.eventResult.targetTileId,target);assert.equal(r.body.data.eventResult.selectionMode,'AI');
  });
 }
 await test('후보 가격 동률이면 이동 순서가 빠른 칸 선택',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2',2:'P2'}});
  await db.query('update public.game_events set candidates=$2::jsonb where id=$1',[f.event.id,JSON.stringify([{tileId:1,price:190,ownerPlayerId:'P2'},{tileId:2,price:190,ownerPlayerId:'P2'}])]);
  await f.expire();assert.equal((await f.invoke('event-timeout',{eventInstanceId:f.event.id})).body.data.eventResult.targetTileId,1);
 });
 await test('같은 키 재시도와 새 키 중복 요청은 소유권을 재적용하지 않음',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});const version=await f.version();const key=crypto.randomUUID();
  const body={expectedVersion:version,eventInstanceId:f.event.id,targetTileId:1};
  const first=await rpc('event-decision',f.id,body,key);assert.equal(first.httpStatus,200);
  assert.deepEqual(await rpc('event-decision',f.id,body,key),first);
  assert.equal((await f.invoke('event-decision',{eventInstanceId:f.event.id,targetTileId:1})).body.error.code,'EVENT_ALREADY_RESOLVED');
  assert.equal((await rpc('event-decision',f.id,{...body,targetTileId:2},key)).body.error.code,'IDEMPOTENCY_CONFLICT');
 });
 await test('선택 대기 중 차례 종료·이동 차단',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});
  assert.equal((await f.invoke('complete-turn',{turnId:f.turn})).body.error.code,'TURN_NOT_READY_TO_COMPLETE');
  assert.equal((await f.invoke('roll')).body.error.code,'INVALID_PHASE');
 });
 await test('일시정지는 남은 30초 중 선택 시간을 보존하고 재개 후 마감 재설정',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});
  await db.query("update public.game_events set deadline_at=clock_timestamp()+interval '12 seconds' where id=$1",[f.event.id]);
  const paused=await f.invoke('pause');const frozen=paused.body.data.pendingEvent.remainingMs;assert.ok(frozen>0 && frozen<=12000);
  await f.expire();assert.equal((await db.query('select public.finpop_resolve_event_timeouts(100) r')).rows[0].r.resolvedCount,0);
  assert.equal((await f.invoke('event-timeout',{eventInstanceId:f.event.id})).body.error.code,'GAME_NOT_ACTIVE');
  const resumed=await f.invoke('resume');assert.equal(resumed.body.data.pendingEvent.eventInstanceId,f.event.id);
  const ms=new Date(resumed.body.data.pendingEvent.deadlineAt)-new Date(resumed.body.meta.serverTime);
  assert.ok(ms>frozen-1500 && ms<frozen+1500);
 });
 await test('이미 마감된 이벤트 일시정지는 먼저 자동 확정',async()=>{
  const f=await prepare('RETURN_TILE',{owners:{1:'P1'}});await f.expire();const paused=await f.invoke('pause');
  assert.equal(paused.body.data.status,'PAUSED');assert.equal(paused.body.data.pendingEvent,null);
  assert.equal(paused.body.data.lastEventResult.selectionMode,'TIMEOUT');
 });
 await test('앱 종료 후 서버 배치가 처리하고 재실행·재조회해도 재적용하지 않음',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});await f.expire();
  assert.equal((await db.query('select public.finpop_resolve_event_timeouts(100) r')).rows[0].r.resolvedCount,1);
  assert.equal((await db.query('select public.finpop_resolve_event_timeouts(100) r')).rows[0].r.resolvedCount,0);
  const g=await f.get();assert.equal(g.lastEventResult.selectionMode,'TIMEOUT');assert.equal(g.tiles[1].ownerPlayerId,'P1');
 });
 await test('예약 작업 전 재조회도 마감된 이벤트를 서버에서 확정',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});await f.expire();const g=await f.get();
  assert.equal(g.phase,'TURN_REVIEW');assert.equal(g.lastEventResult.selectionMode,'TIMEOUT');
 });
 await test('선택 중 포기는 예약 작업 효과를 취소하고 계정 보상은 변경하지 않음',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});await f.invoke('abandon');await f.expire();
  assert.equal((await db.query('select public.finpop_resolve_event_timeouts(100) r')).rows[0].r.resolvedCount,0);
  assert.equal((await db.query('select state from public.game_events where id=$1',[f.event.id])).rows[0].state,'CANCELLED');
  assert.equal((await f.get()).tiles[1].ownerPlayerId,'P2');
 });
 await test('황금열쇠 업데이트 재적용은 진행·시간·기록 유지',async()=>{
  const f=await prepare('STEAL_TILE',{owners:{1:'P2'}});const before=await f.get();await db.exec(upgrade);
  assert.deepEqual(await f.get(),before);
 });
 await test('이벤트 RLS와 서버 함수 실행 권한 검증',async()=>{
  const f=await prepare('GAIN_200');
  await role('authenticated',ids.u1,async()=>assert.equal((await db.query('select * from public.game_events')).rows.length,1));
  await role('authenticated',ids.u2,async()=>assert.equal((await db.query('select * from public.game_events')).rows.length,0));
  for(const name of ['public.finpop_resolve_event_timeouts(integer)','finpop_private.resolve_golden_event(uuid,text,uuid,integer,text)'])
   for(const actor of ['anon','authenticated'])assert.equal((await db.query('select has_function_privilege($1,$2,$3) allowed',[actor,name,'EXECUTE'])).rows[0].allowed,false);
 });
}
