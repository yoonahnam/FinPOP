import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

export async function validateResultRewards({db,test,rpc,ids,role}) {
 const upgrade=await readFile(new URL('../../docs/api/game-result-rewards-update.sql',import.meta.url),'utf8');
 await db.exec(upgrade);
 async function prepare({actor='P1',mine=900,ai=660,points=0,wallet=25,completed=0,owned=false,skip=false}={}) {
  await db.exec('truncate public.game_sessions cascade');
  await db.query('delete from public.user_characters where user_id=$1 and character_id<>$2',[ids.u1,'CHEESE']);
  await db.query('update public.users set total_points=$2,user_level=$3,wallet_gold=$4,completed_game_count=$5 where id=$1',
   [ids.u1,points,points<10?1:points<50?2:3+Math.floor((points-50)/50),wallet,completed]);
  await db.query('update public.user_characters set character_level=1 where user_id=$1 and character_id=$2',[ids.u1,'CHEESE']);
  const created=await rpc('create',null,{mode:'AI',characterId:'CHEESE'});
  assert.equal(created.httpStatus,200);const id=created.body.data.gameId;
  const turn=(await db.query('insert into public.game_turns(game_id,player_id) values($1,$2) returning id',[id,actor])).rows[0].id;
  await db.query("update public.game_sessions set phase=$4,current_player_id=$2,current_turn_id=$3 where id=$1",[id,actor,turn,skip?'TURN_READY':'TURN_REVIEW']);
  await db.query('update public.game_players set game_gold=case when player_id=$2 then $3::integer else $4::integer end,remaining_turns=case when player_id=$5 then 1 else 0 end,island_wait_turns=case when player_id=$5 and $6::boolean then 1 else 0 end where game_id=$1',
   [id,'P1',mine-(owned?190:0),ai,actor,skip]);
  if(owned)await db.query("update public.game_tiles set owner_player_id='P1' where game_id=$1 and tile_id=1",[id]);
  const finish=(key=crypto.randomUUID())=>rpc(skip?(actor==='P1'?'island-skip':'ai-island-skip'):(actor==='P1'?'complete-turn':'ai-complete-turn'),id,{expectedVersion:1,turnId:turn},key);
  const result=(body={},user=ids.u1)=>rpc('result',id,body,null,user);
  const profile=async()=>(await db.query('select total_points,user_level,wallet_gold,completed_game_count from public.users where id=$1',[ids.u1])).rows[0];
  return {id,turn,finish,result,profile};
 }
 await test('승리·소유 칸 포함 총자산·순증가 G·완료 수를 원자적으로 지급',async()=>{
  const f=await prepare({mine:900,owned:true});const r=await f.finish();assert.equal(r.httpStatus,200);
  const game=r.body.data.game;assert.equal(game.status,'FINISHED');assert.equal(game.rewardGranted,true);assert.equal(game.completedCountIncremented,true);
  const result=game.result;assert.equal(result.myResult,'WIN');assert.equal(result.winnerPlayerId,'P1');
  assert.deepEqual(result.players[0],{playerId:'P1',gameGold:710,ownedTileValue:190,totalAssets:900});
  assert.deepEqual(result.reward,{pointsGranted:10,goldGranted:200,goldStatus:'GRANTED'});
  assert.deepEqual(await f.profile(),{total_points:10,user_level:2,wallet_gold:225,completed_game_count:1});
  assert.ok(result.newlyUnlockedCharacters.includes('CARAMEL'));assert.deepEqual((await f.result()).body.data,result);
 });
 for(const [mine,ai,outcome,gold] of [[800,900,'LOSE',100],[900,900,'DRAW',200],[-100,-200,'WIN',0],[-500,-100,'LOSE',0],[700,700,'DRAW',0]]) {
  await test('총자산 '+mine+'/'+ai+' 결과 '+outcome+'·적립 '+gold,async()=>{
   const f=await prepare({mine,ai});const r=await f.finish();assert.equal(r.httpStatus,200);const data=r.body.data.game.result;
   assert.equal(data.myResult,outcome);assert.equal(data.reward.goldGranted,gold);assert.equal(data.reward.pointsGranted,outcome==='WIN'?10:0);
   assert.equal((await f.profile()).completed_game_count,1);
   if(outcome==='DRAW')assert.equal(data.winnerPlayerId,null);
  });
 }
 for(const [points,level] of [[0,2],[40,3],[90,4],[140,5],[390,10],[440,11]]) {
  await test('승리 누적 '+points+'P에서 레벨 '+level,async()=>{
   const f=await prepare({points});const r=await f.finish();assert.equal(r.httpStatus,200);
   assert.equal(r.body.data.game.result.account.userLevel,level);
   assert.equal(r.body.data.game.result.account.totalPoints,points+10);
  });
 }
 await test('AI 마지막 턴과 무인도 휴식 마지막 턴에서도 자동 정산',async()=>{
  for(const opts of [{actor:'P2'},{skip:true},{actor:'P2',skip:true}]) {
   const f=await prepare(opts);const r=await f.finish();assert.equal(r.httpStatus,200);assert.equal(r.body.data.game.result.reward.goldGranted,200);
  }
 });
 await test('종료 요청 재시도·새 키·결과 재조회에도 한 번만 지급',async()=>{
  const f=await prepare();const key=crypto.randomUUID();const first=await f.finish(key);
  assert.deepEqual(await f.finish(key),first);const before=await f.profile();
  assert.notEqual((await f.finish()).httpStatus,200);
  for(let i=0;i<3;i++)assert.equal((await f.result()).body.data.reward.goldGranted,200);
  assert.deepEqual(await f.profile(),before);
  assert.equal((await db.query('select count(*)::int n from finpop_private.game_result_rewards where game_id=$1',[f.id])).rows[0].n,1);
 });
 await test('같은 게임의 완료 횟수와 다음 학습 단계는 한 번만 상승',async()=>{
  const f=await prepare({completed:1});const r=await f.finish();assert.equal(r.body.data.game.result.account.nextQuizStage,2);
  await f.result();assert.equal((await f.profile()).completed_game_count,2);
  const next=await rpc('create',null,{mode:'AI',characterId:'CHEESE'});assert.equal(next.httpStatus,200);assert.equal(next.body.data.quizStage,2);
 });
 await test('기존 캐릭터 강화·선택 유지 및 지원 3종만 해금',async()=>{
  const f=await prepare({points:40});await db.query("insert into public.user_characters(user_id,character_id,character_level) values($1,'CARAMEL',4)",[ids.u1]);
  await db.query("update public.users set selected_character_id='CARAMEL' where id=$1",[ids.u1]);
  const r=await f.finish();assert.equal(r.httpStatus,200);assert.ok(r.body.data.game.result.newlyUnlockedCharacters.includes('ONION'));
  assert.ok(!r.body.data.game.result.newlyUnlockedCharacters.includes('CARAMEL'));
  assert.equal((await db.query("select character_level from public.user_characters where user_id=$1 and character_id='CARAMEL'",[ids.u1])).rows[0].character_level,4);
  assert.equal((await db.query('select selected_character_id from public.users where id=$1',[ids.u1])).rows[0].selected_character_id,'CARAMEL');
  await db.query("update public.users set selected_character_id='CHEESE' where id=$1",[ids.u1]);
 });
 await test('진행·일시정지·포기는 결과 조회 및 보상 대상이 아님',async()=>{
  const f=await prepare();const before=await f.profile();assert.equal((await f.result()).body.error.code,'GAME_NOT_FINISHED');
  await rpc('pause',f.id,{expectedVersion:1});assert.equal((await f.result()).body.error.code,'GAME_NOT_FINISHED');
  await rpc('abandon',f.id,{expectedVersion:2});assert.equal((await f.result()).body.error.code,'GAME_NOT_FINISHED');assert.deepEqual(await f.profile(),before);
 });
 await test('한쪽 턴이 남으면 종료·보상을 하지 않음',async()=>{
  const f=await prepare();await db.query("update public.game_players set remaining_turns=1 where game_id=$1 and player_id='P2'",[f.id]);
  const r=await f.finish();assert.equal(r.httpStatus,200);assert.equal(r.body.data.game.status,'ACTIVE');assert.equal(r.body.data.game.result,null);
  assert.equal((await f.profile()).completed_game_count,0);
 });
 await test('타인 결과 접근과 보상 금액 주입 거절',async()=>{
  const f=await prepare();await f.finish();assert.equal((await f.result({},ids.u2)).httpStatus,403);
  assert.equal((await f.result({goldGranted:99999})).httpStatus,400);
 });
 await test('마지막 턴의 능력 보너스가 최종 자산에 포함',async()=>{
  const f=await prepare({mine:700});
  await db.query("update public.game_sessions set phase='TURN_READY' where id=$1",[f.id]);
  await db.query('update public.game_turns set dice_value=2 where id=$1',[f.turn]);
  await db.query("select finpop_private.apply_character_ability($1,'P1','MOVE',$2)",[f.id,f.turn]);
  await db.query("update public.game_sessions set phase='TURN_REVIEW' where id=$1",[f.id]);
  const r=await f.finish();assert.equal(r.httpStatus,200);assert.equal(r.body.data.game.result.reward.goldGranted,30);
 });
 await test('원장 저장 실패 시 턴 종료와 계정 변경도 모두 롤백',async()=>{
  const f=await prepare();const before=await f.profile();
  await db.exec("create function finpop_private.test_result_fail() returns trigger language plpgsql as $$ begin raise exception 'TEST_LEDGER_FAIL';end;$$;create trigger test_result_fail before insert on finpop_private.game_result_rewards for each row execute function finpop_private.test_result_fail();");
  try { const r=await f.finish();assert.notEqual(r.httpStatus,200);assert.deepEqual(await f.profile(),before);
   assert.equal((await db.query('select status from public.game_sessions where id=$1',[f.id])).rows[0].status,'ACTIVE');
   assert.equal((await db.query('select count(*)::int n from public.game_results')).rows[0].n,0);
   assert.equal((await db.query('select remaining_turns from public.game_players where game_id=$1 and player_id=$2',[f.id,'P1'])).rows[0].remaining_turns,1);
  }finally{await db.exec('drop trigger test_result_fail on finpop_private.game_result_rewards;drop function finpop_private.test_result_fail();');}
 });
 await test('업데이트 재적용·결과 재조회 시 확정 지급 내역 유지',async()=>{
  const f=await prepare();await f.finish();const result=(await f.result()).body.data;const before=await f.profile();
  await db.exec(upgrade);assert.deepEqual((await f.result()).body.data,result);assert.deepEqual(await f.profile(),before);
 });
 await test('도입 전 종료 게임에 자동 소급 지급하지 않음',async()=>{
  const f=await prepare();await db.query('update public.game_turns set completed_at=clock_timestamp() where id=$1',[f.turn]);
  await db.query('update public.game_players set remaining_turns=0 where game_id=$1',[f.id]);
  await db.query("update public.game_sessions set status='FINISHED',phase='FINISHED',current_turn_id=null,current_player_id=null,finished_at=clock_timestamp() where id=$1",[f.id]);
  const before=await f.profile();await db.exec(upgrade);assert.equal((await f.result()).body.error.code,'RESULT_UNAVAILABLE');assert.deepEqual(await f.profile(),before);
 });
 await test('결과 RLS와 지급 함수·원장 권한 제한',async()=>{
  const f=await prepare();await f.finish();
  await role('authenticated',ids.u1,async()=>assert.equal((await db.query('select * from public.game_results')).rows.length,1));
  await role('authenticated',ids.u2,async()=>assert.equal((await db.query('select * from public.game_results')).rows.length,0));
  for(const who of ['anon','authenticated']) {
   assert.equal((await db.query("select has_function_privilege($1,'finpop_private.settle_game_result(uuid)','EXECUTE') b",[who])).rows[0].b,false);
   assert.equal((await db.query("select has_table_privilege($1,'finpop_private.game_result_rewards','SELECT') b",[who])).rows[0].b,false);
   assert.equal((await db.query("select has_table_privilege($1,'public.game_results','INSERT') b",[who])).rows[0].b,false);
  }
 });
}
