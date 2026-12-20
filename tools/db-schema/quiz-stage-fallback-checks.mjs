import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

export async function validateQuizStageFallback({db,test,rpc,fixedDice,ids}) {
 const patch=await readFile(new URL('../../docs/api/game-quiz-stage-fallback-update.sql',import.meta.url),'utf8');
 await test('단계 보충 패치는 RPC 나머지 코드·권한을 보존하고 재실행 가능',async()=>{
  const signature='public.finpop_game_action(uuid,text,uuid,uuid,jsonb)';
  const before=(await db.query('select pg_get_functiondef($1::regprocedure) body',[signature])).rows[0].body;
  const grants=async()=>(await db.query('select proacl::text acl,proowner,prosecdef,proconfig from pg_proc where oid=$1::regprocedure',[signature])).rows[0];
  const permissions=await grants();
  await db.exec(patch);
  const after=(await db.query('select pg_get_functiondef($1::regprocedure) body',[signature])).rows[0].body;
  assert.equal(after,before.replace('and v.stage=g.quiz_stage and not exists','and v.stage<=g.quiz_stage and not exists').replace('order by v.id limit 1 for share of v,root,answer;','order by v.stage desc,v.id limit 1 for share of v,root,answer;'));
  assert.deepEqual(await grants(),permissions);
  await db.exec(patch);
  assert.equal((await db.query('select pg_get_functiondef($1::regprocedure) body',[signature])).rows[0].body,after);
 });
 async function scenario(name,work){await test(name,async()=>{
  await db.exec('begin');try{
   await db.exec('truncate public.game_sessions cascade');
   await db.exec("update public.quiz_question_versions v set review_status='RETIRED' from public.quiz_questions q where q.id=v.question_id and q.topic='BOND' and v.review_status='APPROVED'");
   await db.query('update public.users set completed_game_count=0 where id=$1',[ids.u1]);
   const created=await rpc('create',null,{mode:'AI',characterId:'CHEESE'});
   assert.equal(created.httpStatus,200);const gameId=created.body.data.gameId;
   const source=(await db.query('select id from public.quiz_sources limit 1')).rows[0].id;
   async function add(stage,status='APPROVED',topic='BOND'){
    const id='fallback-'+crypto.randomUUID();
    await db.query("insert into public.quiz_questions(id,topic,source_type) values($1,$2,'BASIC')",[id,topic]);
    const version=(await db.query("insert into public.quiz_question_versions(question_id,version,stage,question,choices) values($1,1,$2,$3,$4::jsonb) returning id",[id,stage,'단계 보충 검증 '+id,JSON.stringify([1,2,3,4].map(id=>({id,text:String(id)})))])).rows[0].id;
    await db.query('insert into finpop_private.quiz_answer_keys values($1,1,$2)',[version,'검증 정답']);
    await db.query('insert into public.quiz_version_sources values($1,$2)',[version,source]);
    if(status!=='DRAFT')await db.query("update public.quiz_question_versions set review_status='APPROVED' where id=$1",[version]);
    if(status==='RETIRED')await db.query("update public.quiz_question_versions set review_status='RETIRED' where id=$1",[version]);
    return id;
   }
   async function roll(stage,actor='P1'){
    await db.query("update public.game_quiz_attempts set resolution='TIMEOUT',resolved_at=clock_timestamp() where game_id=$1 and resolution is null",[gameId]);
    await db.query('update public.game_turns set completed_at=clock_timestamp() where game_id=$1 and completed_at is null',[gameId]);
    const turn=(await db.query('insert into public.game_turns(game_id,player_id) values($1,$2) returning id',[gameId,actor])).rows[0].id;
    await db.query("update public.game_sessions set phase='TURN_READY',state_version=2,quiz_stage=$2,current_player_id=$3,current_turn_id=$4 where id=$1",[gameId,stage,actor,turn]);
    await db.query('update public.game_players set position=0 where game_id=$1',[gameId]);
    await fixedDice(2);
    return rpc(actor==='P1'?'roll':'ai-roll',gameId,{expectedVersion:2});
   }
   async function selected(stage,actor){const r=await roll(stage,actor);assert.equal(r.httpStatus,200,JSON.stringify(r));return (await db.query('select question_id,stage from public.game_quiz_attempts where game_id=$1 order by issued_at desc limit 1',[gameId])).rows[0];}
   await work({add,roll,selected,gameId});
  }finally{await db.exec('rollback');}
 });}
 await scenario('현재 단계가 이전 단계보다 우선 출제',async({add,selected})=>{await add(1);const id=await add(2);assert.equal((await selected(2)).question_id,id);});
 await scenario('현재 단계가 없으면 가장 가까운 이전 단계 선택',async({add,selected})=>{await add(1);const id=await add(2);await add(4);assert.equal((await selected(3)).question_id,id);});
 await scenario('높은 단계에서도 1단계로 보충하고 실제 문항 단계 저장',async({add,selected})=>{const id=await add(1);assert.deepEqual(await selected(20),{question_id:id,stage:1});});
 await scenario('현재 단계 소진 후 이전 단계 보충·같은 게임 원본 재출제 금지',async({add,selected,roll})=>{const low=await add(1);const high=await add(2);assert.equal((await selected(2)).question_id,high);assert.equal((await selected(2)).question_id,low);assert.equal((await roll(2)).body.error.code,'QUIZ_POOL_EXHAUSTED');});
 await scenario('상위 단계·다른 주제·미승인·폐기 문항 제외',async({add,roll})=>{await add(3);await add(2,'DRAFT');await add(1,'RETIRED');await add(2,'APPROVED','STOCK');assert.equal((await roll(2)).body.error.code,'QUIZ_POOL_EXHAUSTED');});
 await scenario('AI 턴에서도 이전 단계 문항 보충',async({add,selected})=>{const id=await add(1);assert.equal((await selected(2,'P2')).question_id,id);});
 await scenario('1단계 게임은 1단계만 사용',async({add,selected})=>{const id=await add(1);await add(2);assert.equal((await selected(1)).question_id,id);});
}
