import {PGlite} from '@electric-sql/pglite';
import {readFile} from 'node:fs/promises';
import assert from 'node:assert/strict';
const db=new PGlite();
await db.exec("create role anon; create role authenticated; create schema auth; create table auth.users(id uuid primary key); create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$; grant usage on schema auth to authenticated;");
const users=[crypto.randomUUID(),crypto.randomUUID()];
for(const u of users)await db.query('insert into auth.users values($1)',[u]);
for(const path of ['20261217000000_finpop_inquiries.sql','20261218010000_inquiry_validation.sql'])await db.exec(await readFile(new URL('../../supabase/migrations/'+path,import.meta.url),'utf8'));
let passed=0;
async function test(name,fn){await fn();passed++;console.log('PASS '+name);}
async function call({user=users[0],key=crypto.randomUUID(),category='기타 문의',title=' 문의 제목 ',body=' 문의 내용 '}={}){
 await db.query("select set_config('request.jwt.claim.sub',$1,false)",[user??'']);await db.exec('set role authenticated');
 try{return (await db.query('select public.submit_finpop_inquiry($1,$2,$3,$4) id',[key,category,title,body])).rows[0].id;}finally{await db.exec('reset role');}
}
const key=crypto.randomUUID();
await test('인증된 사용자 문의 저장·앞뒤 공백 정리',async()=>{assert.equal(await call({key}),key);const r=(await db.query('select * from public.finpop_inquiries')).rows[0];assert.equal(r.user_id,users[0]);assert.equal(r.title,'문의 제목');assert.equal(r.body,'문의 내용');});
await test('같은 요청 재시도는 중복 저장하지 않음',async()=>{await call({key});assert.equal((await db.query('select count(*)::int n from public.finpop_inquiries')).rows[0].n,1);});
await test('같은 요청 ID의 다른 내용은 거절',async()=>{await assert.rejects(call({key,body:'다른 내용'}),/INQUIRY_REQUEST_CONFLICT/);});
await test('다른 계정의 같은 요청 ID는 독립 저장',async()=>{await call({user:users[1],key});assert.equal((await db.query('select count(*)::int n from public.finpop_inquiries')).rows[0].n,2);});
await test('세션 없는 요청 거절',()=>assert.rejects(call({user:null}),/AUTH_REQUIRED/));
for(const input of [{key:null},{category:null},{category:'없는 유형'},{title:null},{title:' '},{title:'　　'},{title:'a'.repeat(101)},{body:null},{body:'\n\t'},{body:'a'.repeat(501)}])await test('잘못된 입력 거절 '+JSON.stringify(input),()=>assert.rejects(call(input),/INVALID_INQUIRY/));
await test('제목 100자·본문 500자 경계값 허용',()=>call({title:'가'.repeat(100),body:'나'.repeat(500)}));
await test('앱 역할의 직접 조회·쓰기 및 익명 함수 실행 차단',async()=>{
 for(const role of ['anon','authenticated']){
  await db.exec('set role '+role);
  try{await assert.rejects(db.query('select * from public.finpop_inquiries'),/permission denied/);await assert.rejects(db.query("insert into public.finpop_inquiries(user_id,request_id,category,title,body) values($1,$2,'기타 문의','제목','내용')",[users[0],crypto.randomUUID()]),/permission denied/);}finally{await db.exec('reset role');}
 }
 assert.equal((await db.query("select has_function_privilege('anon','public.submit_finpop_inquiry(uuid,text,text,text)','execute') allowed")).rows[0].allowed,false);
});
await test('검증 SQL 재실행 시 기존 문의 보존',async()=>{const before=(await db.query('select * from public.finpop_inquiries order by user_id,request_id')).rows;await db.exec(await readFile(new URL('../../supabase/migrations/20261218010000_inquiry_validation.sql',import.meta.url),'utf8'));assert.deepEqual((await db.query('select * from public.finpop_inquiries order by user_id,request_id')).rows,before);});
console.log(passed+' inquiry checks passed');await db.close();
