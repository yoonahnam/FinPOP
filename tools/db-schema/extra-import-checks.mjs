import {PGlite} from '@electric-sql/pglite';
import {readFile} from 'node:fs/promises';
import assert from 'node:assert/strict';
const db=new PGlite();
await db.exec([
"create role anon; create role authenticated; create role service_role bypassrls;",
"create schema auth; grant usage on schema public to anon,authenticated,service_role; grant usage on schema auth to authenticated;",
"create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;",
"create table auth.users(id uuid primary key);",
"create table public.characters(id text primary key,name text not null,unlock_user_level integer not null,ability_name text not null,ability_description text not null,max_level integer not null default 5);",
"create table public.users(id uuid primary key references auth.users(id) on delete cascade,nickname text not null default '팝콘초보',avatar_path text,total_points integer not null default 0,user_level integer not null default 1,wallet_gold integer not null default 0,completed_game_count integer not null default 0,selected_character_id text default 'CHEESE' references public.characters(id),created_at timestamptz not null default now(),updated_at timestamptz not null default now());",
"create table public.user_characters(user_id uuid references public.users(id) on delete cascade,character_id text references public.characters(id),character_level integer not null default 1,unlocked_at timestamptz not null default now(),primary key(user_id,character_id));",
"alter default privileges in schema public grant all on tables to anon,authenticated,service_role;"
].join("\n"));
await db.exec(await readFile(new URL("../../docs/api/quiz-db-draft.sql",import.meta.url),"utf8"));
await db.exec(await readFile(new URL("../../docs/api/game-db-draft.sql",import.meta.url),"utf8"));

await db.exec(await readFile(new URL('../../docs/api/basic-finance-30-import.sql',import.meta.url),'utf8'));
const original=(await db.query("select q.id,v.question,v.choices,a.correct_choice_id,a.explanation from public.quiz_questions q join public.quiz_question_versions v on v.question_id=q.id join finpop_private.quiz_answer_keys a on a.question_version_id=v.id order by q.id")).rows;
const sql=await readFile(new URL('../../docs/api/basic-finance-extra-50-import.sql',import.meta.url),'utf8');
await db.exec(sql);
const counts=(await db.query("select q.topic,count(*)::int n from public.quiz_questions q join public.quiz_question_versions v on v.question_id=q.id where v.review_status='APPROVED' and v.stage=1 group by q.topic")).rows;
assert.equal(counts.length,10);for(const row of counts)assert.equal(row.n,8);
assert.equal((await db.query('select count(*)::int n from public.quiz_sources')).rows[0].n,13);
const now=(await db.query("select q.id,v.question,v.choices,a.correct_choice_id,a.explanation from public.quiz_questions q join public.quiz_question_versions v on v.question_id=q.id join finpop_private.quiz_answer_keys a on a.question_version_id=v.id where q.id=any($1::text[]) order by q.id",[original.map(r=>r.id)])).rows;
assert.deepEqual(now,original);
let blocked=false;try{await db.exec(sql);}catch(e){assert.equal(e.code,'P0001');blocked=true;await db.exec('rollback');}
assert(blocked);assert.equal((await db.query('select count(*)::int n from public.quiz_question_versions')).rows[0].n,80);
console.log('PASS: 80 approved stage-1 questions, 8 per topic; original 30 unchanged; 13 sources reused; duplicate import blocked.');
await db.close();
