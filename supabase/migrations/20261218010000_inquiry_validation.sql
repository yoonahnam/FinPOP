-- 기존 문의와 요청 ID를 유지하면서 입력 검증/오류 코드를 보완합니다.
begin;
create or replace function public.submit_finpop_inquiry(
 p_request_id uuid, p_category text, p_title text, p_body text
) returns uuid language plpgsql security definer set search_path='' as $$
declare
 caller uuid := auth.uid();
 title_value text := btrim(coalesce(p_title,''));
 body_value text := btrim(coalesce(p_body,''));
begin
 if caller is null then raise exception 'AUTH_REQUIRED'; end if;
 if p_request_id is null or p_category is null
    or p_category not in ('기능·콘텐츠 건의','버그 및 오류 제보','게임 룰·밸런스','기타 문의')
    or char_length(title_value) not between 1 and 100
    or char_length(body_value) not between 1 and 500
    or title_value !~ '[^[:space:]　]'
    or body_value !~ '[^[:space:]　]' then
   raise exception 'INVALID_INQUIRY';
 end if;
 insert into public.finpop_inquiries(user_id,request_id,category,title,body)
 values(caller,p_request_id,p_category,title_value,body_value)
 on conflict(user_id,request_id) do nothing;
 if not found and not exists(select 1 from public.finpop_inquiries
   where user_id=caller and request_id=p_request_id and category=p_category
     and title=title_value and body=body_value) then
   raise exception 'INQUIRY_REQUEST_CONFLICT';
 end if;
 return p_request_id;
end;
$$;
alter table public.finpop_inquiries enable row level security;
revoke all on public.finpop_inquiries from public,anon,authenticated;
revoke all on function public.submit_finpop_inquiry(uuid,text,text,text) from public,anon;
grant execute on function public.submit_finpop_inquiry(uuid,text,text,text) to authenticated;
commit;
