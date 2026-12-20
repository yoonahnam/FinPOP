import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

export async function validateCharacterAbilities({db,test,rpc,fixedDice,ids,role}) {
 const upgrade=await readFile(new URL('../../docs/api/game-character-abilities-update.sql',import.meta.url),'utf8');
 await db.exec(upgrade);
 const getPlayer=(g,actor='P1')=>g.players.find(p=>p.playerId===actor);
 async function prepare({character='CHEESE',level=1,owner=null,actor='P1',gold=700,count=0,position=0,dice=1,turns=7,move=true}={}) {
  await db.exec('truncate public.game_sessions cascade');
  await db.query('update public.users set user_level=3,completed_game_count=0 where id=$1',[ids.u1]);
  await db.query('insert into public.user_characters(user_id,character_id,character_level) values($1,$2,$3) on conflict(user_id,character_id) do update set character_level=excluded.character_level',[ids.u1,character,level]);
  const created=await rpc('create',null,{mode:'AI',characterId:character});assert.equal(created.httpStatus,200,JSON.stringify(created));
  const id=created.body.data.gameId;
  const turn=(await db.query('insert into public.game_turns(game_id,player_id) values($1,$2) returning id',[id,actor])).rows[0].id;
  await db.query("update public.game_sessions set phase='TURN_READY',state_version=2,current_player_id=$2,current_turn_id=$3 where id=$1",[id,actor,turn]);
  await db.query('update public.game_players set position=$3,game_gold=$4,remaining_turns=$5,ability_state=$6::jsonb where game_id=$1 and player_id=$2',[id,actor,position,gold,turns,JSON.stringify({triggerCount:count})]);
  const tile=(position+dice)%14;
  if(owner)await db.query('update public.game_tiles set owner_player_id=$3 where game_id=$1 and tile_id=$2',[id,tile,owner]);
  await fixedDice(dice);
  const rollKey=crypto.randomUUID();const rollBody={expectedVersion:2};
  const moved=move?await rpc(actor==='P1'?'roll':'ai-roll',id,rollBody,rollKey):null;
  if(move)assert.equal(moved.httpStatus,200,JSON.stringify(moved));
  const version=async()=>(await db.query('select state_version from public.game_sessions where id=$1',[id])).rows[0].state_version;
  const invoke=async(op,extra={},key=crypto.randomUUID(),user=ids.u1)=>rpc(op,id,{expectedVersion:await version(),...extra},key,user);
  const get=async()=>(await rpc('get',id,{},null)).body.data;
  const answer=async(correct=true,timeout=false,key=crypto.randomUUID())=>{
   const q=(await db.query('select a.id,s.correct_choice_id from public.game_quiz_attempts a join finpop_private.game_quiz_answers s on s.attempt_id=a.id where a.game_id=$1 and a.resolved_at is null',[id])).rows[0];
   assert.ok(q);
   if(timeout)await db.query("update public.game_quiz_attempts set issued_at=clock_timestamp()-interval '30 seconds',deadline_at=clock_timestamp()-interval '10 seconds' where id=$1",[q.id]);
   const body={attemptId:q.id,...(timeout||actor==='P2'?{}:{choiceId:correct?q.correct_choice_id:q.correct_choice_id===1?2:1})};
   if(actor==='P2' && !timeout)await db.exec('create or replace function finpop_private.quiz_ai_choice(p_correct integer) returns integer language sql as $$ select '+(correct?'p_correct':'case when p_correct=1 then 2 else 1 end')+' $$');
   const op=timeout?'quiz-timeout':actor==='P2'?'ai-answer':'answer';
   const input={expectedVersion:await version(),...body};const r=await rpc(op,id,input,key);assert.equal(r.httpStatus,200,JSON.stringify(r));
   return {r,op,input,key};
  };
  return {id,turn,actor,created,moved,rollKey,rollBody,version,invoke,get,answer};
 }
 for(let level=1;level<=5;level++) {
  await test('치즈 Lv.'+level+' 실제 이동 보너스와 원장 기록',async()=>{
   const f=await prepare({level});const g=f.moved.body.data.game;const p=getPlayer(g);
   assert.equal(p.gameGold,700+30+5*(level-1));assert.equal(p.abilityState.triggerCount,1);
   assert.equal(g.abilityEvents.length,1);assert.equal(g.abilityEvents[0].abilityId,'GOLDEN_POP');assert.equal(g.abilityEvents[0].characterLevel,level);
  });
  await test('카라멜 Lv.'+level+' 정답 보너스는 구매 전에 지급',async()=>{
   const f=await prepare({character:'CARAMEL',level});assert.equal(getPlayer(f.moved.body.data.game).gameGold,700);
   const {r}=await f.answer();const g=r.body.data.game;
   assert.equal(g.phase,'PURCHASE_PENDING');assert.equal(getPlayer(g).gameGold,700+30+5*(level-1));
   assert.equal(getPlayer(g).abilityState.triggerCount,1);assert.equal(g.lastQuizResult.abilityEvents[0].abilityId,'SWEET_CORRECT');
   const pass=await f.invoke('purchase',{tileId:1,action:'PASS'});assert.equal(getPlayer(pass.body.data.game).gameGold,getPlayer(g).gameGold);
  });
  await test('어니언 Lv.'+level+' 전액 정산 뒤 시스템 보전',async()=>{
   const f=await prepare({character:'ONION',level,owner:'P2'});const {r}=await f.answer(false);const g=r.body.data.game;
   const bonus=40+10*(level-1);assert.equal(getPlayer(g).gameGold,700-190+bonus);
   assert.equal(getPlayer(g,'P2').gameGold,890);assert.equal(g.lastQuizResult.payment.amount,190);
   assert.equal(g.lastQuizResult.abilityEvents[0].amount,bonus);assert.equal(getPlayer(g).abilityState.triggerCount,1);
  });
 }
 await test('어니언은 실제 반액 지급액보다 많이 보전하지 않음',async()=>{
  const f=await prepare({character:'ONION',level:5,owner:'P2',position:7});const {r}=await f.answer();const g=r.body.data.game;
  assert.equal(g.lastQuizResult.payment.amount,60);assert.equal(g.lastQuizResult.abilityEvents[0].amount,60);
  assert.equal(getPlayer(g).gameGold,700);assert.equal(getPlayer(g,'P2').gameGold,760);
 });
 await test('카라멜 상대 칸 정답은 반액 정산 후 보너스 지급',async()=>{
  const f=await prepare({character:'CARAMEL',owner:'P2',gold:10});const {r}=await f.answer();const g=r.body.data.game;
  assert.equal(getPlayer(g).gameGold,10-95+30);assert.equal(getPlayer(g,'P2').gameGold,795);
 });
 for(const character of ['CARAMEL','ONION']) {
  await test(character+' 오답·시간 초과 및 미점유 칸 예외',async()=>{
   for(const timeout of [false,true]) {
    const f=await prepare({character,owner:character==='ONION'?'P2':null});const {r}=await f.answer(false,timeout);
    assert.equal(r.body.data.game.lastQuizResult.resolution,timeout?'TIMEOUT':'INCORRECT');
    assert.equal(getPlayer(r.body.data.game).abilityState.triggerCount,character==='ONION'?1:0);
    assert.equal(r.body.data.game.lastQuizResult.abilityEvents.length,character==='ONION'?1:0);
   }
  });
 }
 await test('방문 정산이 없는 어니언 정답은 횟수 소모 없음',async()=>{
  const f=await prepare({character:'ONION'});const {r}=await f.answer();assert.equal(getPlayer(r.body.data.game).abilityState.triggerCount,0);
  assert.equal(r.body.data.game.lastQuizResult.abilityEvents.length,0);
 });
 await test('내 소유 칸에서는 퀴즈·카라멜 보너스가 발생하지 않음',async()=>{
  const f=await prepare({character:'CARAMEL',owner:'P1'});const g=f.moved.body.data.game;
  assert.equal(g.pendingQuiz,null);assert.equal(getPlayer(g).gameGold,700);assert.equal(getPlayer(g).abilityState.triggerCount,0);
 });
 for(const [character,limit] of [['CHEESE',7],['CARAMEL',7],['ONION',3]]) {
  await test(character+' 복원된 발동 상한 보존',async()=>{
   const f=await prepare({character,count:limit,owner:character==='ONION'?'P2':null});
   const g=character==='CHEESE'?f.moved.body.data.game:(await f.answer()).r.body.data.game;
   assert.equal(getPlayer(g).abilityState.triggerCount,limit);assert.equal(g.abilityEvents.length,0);
  });
 }
 await test('어니언 3번째 보전은 지급하고 음수 잔액도 유지',async()=>{
  const f=await prepare({character:'ONION',count:2,owner:'P2',gold:10});const {r}=await f.answer(false);
  assert.equal(getPlayer(r.body.data.game).abilityState.triggerCount,3);assert.equal(getPlayer(r.body.data.game).gameGold,-140);
 });
 await test('같은 요청·새 요청 중복 답변은 보너스를 재지급하지 않음',async()=>{
  const f=await prepare({character:'CARAMEL'});const {r,op,input,key}=await f.answer();
  assert.deepEqual(await rpc(op,f.id,input,key),r);
  assert.equal((await f.invoke('answer',{attemptId:input.attemptId,choiceId:input.choiceId})).httpStatus,409);
  const g=await f.get();assert.equal(getPlayer(g).gameGold,730);assert.equal(g.abilityEvents.length,1);
 });
 await test('치즈 이동 재시도는 원장·횟수·G를 재지급하지 않음',async()=>{
  const f=await prepare();assert.deepEqual(await rpc('roll',f.id,f.rollBody,f.rollKey),f.moved);
  assert.equal(getPlayer(await f.get()).gameGold,730);
  assert.equal((await db.query('select count(*)::integer n from finpop_private.game_ability_rewards where game_id=$1',[f.id])).rows[0].n,1);
 });
 await test('정답 보너스로 구매 금액을 충족하면 정상 구매 가능',async()=>{
  const f=await prepare({character:'CARAMEL',gold:170});await f.answer();const r=await f.invoke('purchase',{tileId:1,action:'BUY'});
  assert.equal(r.httpStatus,200);assert.equal(getPlayer(r.body.data.game).gameGold,10);
 });
 await test('판 시작 캐릭터 레벨은 계정 강화 후에도 고정',async()=>{
  const f=await prepare({character:'CARAMEL',level:1});
  await db.query("update public.user_characters set character_level=5 where user_id=$1 and character_id='CARAMEL'",[ids.u1]);
  const {r}=await f.answer();assert.equal(getPlayer(r.body.data.game).characterLevel,1);
  assert.equal(r.body.data.game.lastQuizResult.abilityEvents[0].amount,30);
 });
 await test('일시정지·재개·재조회는 발동 횟수·지급 이벤트를 유지',async()=>{
  const f=await prepare({character:'CARAMEL'});await f.answer();const before=await f.get();await f.invoke('pause');await f.invoke('resume');const after=await f.get();
  assert.deepEqual(after.players,before.players);assert.deepEqual(after.abilityEvents,before.abilityEvents);
  assert.equal(after.lastQuizResult.abilityEvents[0].eventId,before.lastQuizResult.abilityEvents[0].eventId);
 });
 await test('마지막 턴 정답에도 즉시 카라멜 보너스 지급',async()=>{
  const f=await prepare({character:'CARAMEL',turns:1});const {r}=await f.answer();assert.equal(getPlayer(r.body.data.game).gameGold,730);
 });
 await test('선공 결정은 이동 능력을 발동하지 않음',async()=>{
  const f=await prepare({move:false});
  await db.query("update public.game_sessions set phase='INITIATIVE_PENDING',current_player_id=null,current_turn_id=null where id=$1",[f.id]);
  await db.query('delete from public.game_turns where game_id=$1',[f.id]);
  const source=await readFile(new URL('../../docs/api/game-turn-update.sql',import.meta.url),'utf8');
  await db.exec(source.match(/create or replace function finpop_private\.roll_die[\s\S]*?\$\$;/)[0]);
  const r=await f.invoke('initiative');assert.equal(r.httpStatus,200);
  assert.ok(r.body.data.game.players.every(p=>p.gameGold===700 && p.abilityState.triggerCount===0));
 });
 await test('황금열쇠 출발 순간이동은 치즈 보너스를 다시 발동하지 않음',async()=>{
  await db.exec("create or replace function finpop_private.draw_golden_key() returns text language sql as $$select 'MOVE_START'::text$$");
  const f=await prepare({dice:3});const g=f.moved.body.data.game;
  assert.equal(getPlayer(g).gameGold,930);assert.equal(getPlayer(g).abilityState.triggerCount,1);assert.equal(g.abilityEvents.length,1);
 });
 await test('무인도 대기는 치즈 이동 보너스 없음',async()=>{
  const f=await prepare({move:false});await db.query("update public.game_players set island_wait_turns=1 where game_id=$1 and player_id='P1'",[f.id]);
  const r=await f.invoke('island-skip',{turnId:f.turn});assert.equal(r.httpStatus,200);
  assert.equal(getPlayer(r.body.data.game).gameGold,700);assert.equal(getPlayer(r.body.data.game).abilityState.triggerCount,0);
 });
 await test('AI는 치즈 Lv.1을 유지하고 양쪽 발동 상태는 독립',async()=>{
  const f=await prepare({level:5,owner:'P1'});assert.equal(getPlayer(f.created.body.data,'P2').characterId,'CHEESE');
  assert.equal(getPlayer(f.created.body.data,'P2').characterLevel,1);
  await f.invoke('complete-turn',{turnId:f.turn});const r=await f.invoke('ai-roll');assert.equal(r.httpStatus,200);
  assert.equal(getPlayer(r.body.data.game).gameGold,750);assert.equal(getPlayer(r.body.data.game,'P2').gameGold,730);
  assert.equal(getPlayer(r.body.data.game).abilityState.triggerCount,1);assert.equal(getPlayer(r.body.data.game,'P2').abilityState.triggerCount,1);
 });
 await test('능력 적용 뒤 이벤트 오류는 이동·보너스·원장 전체 롤백',async()=>{
  await db.exec("create or replace function finpop_private.draw_golden_key() returns text language sql as $$select 'BAD'::text$$");
  const f=await prepare({move:false,dice:3});const r=await f.invoke('roll');assert.equal(r.httpStatus,503);
  const g=await f.get();assert.equal(getPlayer(g).gameGold,700);assert.equal(getPlayer(g).position,0);assert.equal(g.abilityEvents.length,0);
 });
 await test('업데이트 재적용은 기존 캐릭터·계정·게임 상태를 초기화하지 않음',async()=>{
  const f=await prepare({character:'CARAMEL'});await f.answer();const before=await f.get();
  const users=(await db.query('select * from public.users order by id')).rows;
  const owned=(await db.query('select * from public.user_characters order by user_id,character_id')).rows;
  const characters=(await db.query('select * from public.characters order by id')).rows;
  await db.exec(upgrade);const after=await f.get();assert.deepEqual(after,before);
  assert.deepEqual((await db.query('select * from public.users order by id')).rows,users);
  assert.deepEqual((await db.query('select * from public.user_characters order by user_id,character_id')).rows,owned);
  assert.deepEqual((await db.query('select * from public.characters order by id')).rows,characters);
 });
 await test('해금되지 않은 캐릭터는 계속 차단하고 권한을 자동 부여하지 않음',async()=>{
  await db.exec('truncate public.game_sessions cascade');await db.query('update public.users set user_level=1 where id=$1',[ids.u1]);
  const r=await rpc('create',null,{mode:'AI',characterId:'CARAMEL'});assert.equal(r.body.error.code,'CHARACTER_LOCKED');
 });
 await test('능력 규칙은 지원 3종·레벨별 값·한도를 명시',async()=>{
  const r=await rpc('config',null,{},null);const c=r.body.data;
  assert.deepEqual(c.supportedCharacterIds,['CHEESE','CARAMEL','ONION']);assert.equal(c.characterAbilities[2].maxTriggersPerGame,3);
  assert.deepEqual(c.characterAbilities[0].values,[30,35,40,45,50]);
 });
 await test('앱 역할은 지급 원장과 능력 함수에 직접 접근할 수 없음',async()=>{
  for(const actor of ['anon','authenticated'])for(const fn of ['finpop_private.apply_character_ability(uuid,text,text,uuid)','finpop_private.character_ability_events(uuid,uuid,uuid)'])
   assert.equal((await db.query('select has_function_privilege($1,$2,$3) allowed',[actor,fn,'EXECUTE'])).rows[0].allowed,false);
  for(const actor of ['anon','authenticated'])assert.equal((await db.query('select has_table_privilege($1,$2,$3) allowed',[actor,'finpop_private.game_ability_rewards','SELECT'])).rows[0].allowed,false);
 });
}
