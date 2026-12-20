-- 프로필 & 닉네임 변경 (API-07 프로필 수정, API-08 프로필 이미지)
-- 앱은 users 테이블을 직접 수정하지 않고 이 함수만 호출한다.
-- 함수는 로그인한 본인 행의 nickname, avatar 두 칸만 바꾼다. (보유 G·레벨 등은 건드릴 수 없음)
-- 적용: Supabase 대시보드 > SQL Editor 에 전체 붙여넣고 Run. 여러 번 실행해도 안전하다.
begin;

-- 프로필 이미지: 기본 팝콘 3종 이름 또는 'photo:' + JPEG(Base64) 썸네일
alter table public.users add column if not exists avatar text not null default 'CHEESE';

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'users_avatar_check') then
    alter table public.users add constraint users_avatar_check check (
      avatar in ('CHEESE', 'CARAMEL', 'ONION')
      or (avatar like 'photo:%' and char_length(avatar) <= 400000)
    );
  end if;
end $$;

create or replace function public.finpop_update_profile(p_nickname text, p_avatar text)
returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  caller uuid := auth.uid();
  v_nickname text := btrim(coalesce(p_nickname, ''));
  v_avatar text := coalesce(p_avatar, '');
  v_bytes bytea;
  u public.users%rowtype;
begin
  if caller is null then raise exception 'AUTH_REQUIRED'; end if;

  select * into u from public.users where id = caller for update;
  if not found then raise exception 'PROFILE_UNAVAILABLE'; end if;

  -- 닉네임: 바꿀 때만 검사. 앞뒤 공백 제거 후 2~8자, 제어문자 금지
  -- (구글 이름처럼 기존 닉네임이 8자를 넘어도 사진만 바꾸는 것은 허용)
  if v_nickname is distinct from u.nickname
     and (char_length(v_nickname) not between 2 and 8 or v_nickname ~ '[[:cntrl:]]') then
    raise exception 'INVALID_NICKNAME';
  end if;

  -- 프로필: 기본 3종 또는 JPEG 사진 (약 300KB 이하)
  if v_avatar not in ('CHEESE', 'CARAMEL', 'ONION') then
    if v_avatar not like 'photo:%' or char_length(v_avatar) > 400000 then
      raise exception 'INVALID_AVATAR';
    end if;
    begin
      v_bytes := decode(substr(v_avatar, 7), 'base64');
    exception when others then
      raise exception 'INVALID_AVATAR';
    end;
    -- JPEG 구조 검사: 시작(SOI FFD8FF)·끝(EOI FFD9) 표시, 이미지 크기 정보(SOF), 이미지 데이터 시작(SOS)이 모두 있어야 한다.
    -- (PostgreSQL에서 이미지를 직접 디코딩할 수는 없어서, 앱이 기기에서 다시 인코딩한 JPEG만 보내고 서버는 구조를 검사한다)
    if length(v_bytes) < 125
       or substr(v_bytes, 1, 3) <> '\xffd8ff'::bytea
       or substr(v_bytes, length(v_bytes) - 1, 2) <> '\xffd9'::bytea
       or position('\xffda'::bytea in v_bytes) = 0
       or (position('\xffc0'::bytea in v_bytes) = 0 and position('\xffc2'::bytea in v_bytes) = 0) then
      raise exception 'INVALID_AVATAR';
    end if;
  end if;

  update public.users
     set nickname = v_nickname, avatar = v_avatar, updated_at = clock_timestamp()
   where id = caller
  returning * into u;

  return jsonb_build_object(
    'id', u.id, 'nickname', u.nickname, 'total_points', u.total_points, 'user_level', u.user_level,
    'wallet_gold', u.wallet_gold, 'selected_character_id', u.selected_character_id, 'avatar', u.avatar
  );
end;
$$;

-- 내 프로필 이미지 조회 (사진은 용량이 커서 일반 프로필 조회와 분리)
create or replace function public.finpop_my_avatar()
returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('avatar', coalesce(u.avatar, 'CHEESE'))
  from public.users u where u.id = auth.uid();
$$;

revoke all on function public.finpop_update_profile(text, text), public.finpop_my_avatar() from public, anon;
grant execute on function public.finpop_update_profile(text, text), public.finpop_my_avatar() to authenticated;

commit;
