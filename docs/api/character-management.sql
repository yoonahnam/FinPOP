begin;
-- 기존 사용자·캐릭터 테이블을 유지하고 관리 기능과 요청 기록만 추가합니다.
create schema if not exists finpop_private;
create table if not exists finpop_private.character_management_requests (
 user_id uuid not null references public.users(id) on delete cascade,
 request_id uuid not null,
 operation text not null,
 character_id text not null,
 expected_level integer not null,
 primary key(user_id, request_id)
);
alter table finpop_private.character_management_requests enable row level security;
revoke all on finpop_private.character_management_requests from public, anon, authenticated;

-- UI의 비용·능력 수치도 서버 규칙을 사용합니다. 사용자 ID는 세션에서만 가져옵니다.
create or replace function public.finpop_character_state() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare u public.users%rowtype; cards jsonb;
begin
 if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
 select * into u from public.users where id=auth.uid();
 if not found then raise exception 'PROFILE_UNAVAILABLE'; end if;
 select coalesce(jsonb_agg(jsonb_build_object(
  'id',c.id,'name',c.name,'unlockLevel',c.unlock_user_level,
  'level',uc.character_level,'maxLevel',least(c.max_level,5),
  'abilityName',case c.id when 'CHEESE' then '골든 팝' when 'CARAMEL' then '달콤한 정답' else '겹겹 안전망' end,
  'description',case c.id when 'CHEESE' then '일반 주사위 이동을 완료하면 추가 G를 받아요.'
    when 'CARAMEL' then '퀴즈 정답 시 추가 G를 받아요.' else '지불한 통행료 한도 안에서 일부 G를 돌려받아요.' end,
  'limit',case when c.id='ONION' then '게임당 최대 3회' else '게임당 최대 7회' end,
  'currentAmount',case when uc.character_level is null then null when c.id='ONION' then 30+10*uc.character_level else 25+5*uc.character_level end,
  'nextAmount',case when uc.character_level is null or uc.character_level>=least(c.max_level,5) then null
    when c.id='ONION' then 40+10*uc.character_level else 30+5*uc.character_level end,
  'upgradeCost',case when uc.character_level is null or uc.character_level>=least(c.max_level,5) then null else 100*uc.character_level end
 ) order by c.unlock_user_level,c.id),'[]'::jsonb) into cards
 from public.characters c left join public.user_characters uc on uc.character_id=c.id and uc.user_id=u.id
 where c.id in ('CHEESE','CARAMEL','ONION');
 return jsonb_build_object('userId',u.id,'points',u.total_points,'userLevel',u.user_level,
  'gold',u.wallet_gold,'selectedId',u.selected_character_id,'characters',cards);
end;
$$;

create or replace function public.finpop_character_action(p_operation text,p_character_id text,p_expected_level integer,p_request_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $$
declare u public.users%rowtype; c public.characters%rowtype; lv integer; cost integer;
 old finpop_private.character_management_requests%rowtype;
begin
 if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
 if p_operation is null or p_operation not in ('SELECT','UPGRADE') or p_character_id is null
  or p_character_id not in ('CHEESE','CARAMEL','ONION') or p_request_id is null
  or p_expected_level is null or p_expected_level not between 1 and 5 then raise exception 'INVALID_REQUEST'; end if;
 -- 같은 계정의 선택·강화 요청은 사용자 행을 잠가 순서대로 처리합니다.
 select * into u from public.users where id=auth.uid() for update;
 if not found then raise exception 'PROFILE_UNAVAILABLE'; end if;
 select * into old from finpop_private.character_management_requests where user_id=u.id and request_id=p_request_id;
 if found then
  if old.operation<>p_operation or old.character_id<>p_character_id or old.expected_level<>p_expected_level then
   raise exception 'IDEMPOTENCY_CONFLICT';
  end if;
  return public.finpop_character_state();
 end if;
 select * into c from public.characters where id=p_character_id;
 if not found then raise exception 'CHARACTER_UNAVAILABLE'; end if;
 select character_level into lv from public.user_characters where user_id=u.id and character_id=c.id for update;
 if not found or c.unlock_user_level>u.user_level then raise exception 'CHARACTER_LOCKED'; end if;
 if lv<>p_expected_level then raise exception 'STATE_CONFLICT'; end if;
 if p_operation='UPGRADE' then
  if lv>=least(c.max_level,5) then raise exception 'MAX_LEVEL'; end if;
  cost:=100*lv;
  if u.wallet_gold<cost then raise exception 'INSUFFICIENT_GOLD'; end if;
  update public.users set wallet_gold=wallet_gold-cost,updated_at=clock_timestamp() where id=u.id;
  update public.user_characters set character_level=lv+1 where user_id=u.id and character_id=c.id;
 else
  update public.users set selected_character_id=c.id,updated_at=clock_timestamp() where id=u.id;
 end if;
 insert into finpop_private.character_management_requests values(u.id,p_request_id,p_operation,c.id,p_expected_level);
 return public.finpop_character_state();
end;
$$;
revoke all on function public.finpop_character_state(),public.finpop_character_action(text,text,integer,uuid) from public,anon;
grant execute on function public.finpop_character_state(),public.finpop_character_action(text,text,integer,uuid) to authenticated;
commit;
