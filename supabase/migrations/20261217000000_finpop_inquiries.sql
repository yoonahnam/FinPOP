-- Only the authenticated RPC can submit a ticket. No client access to the inbox.
create table if not exists public.finpop_inquiries (
    user_id uuid not null references auth.users(id) on delete cascade,
    request_id uuid not null,
    category text not null check (category in ('기능·콘텐츠 건의', '버그 및 오류 제보', '게임 룰·밸런스', '기타 문의')),
    title text not null check (char_length(title) between 1 and 100 and title ~ '[^[:space:]]'),
    body text not null check (char_length(body) between 1 and 500 and body ~ '[^[:space:]]'),
    created_at timestamptz not null default now(),
    primary key (user_id, request_id)
);
alter table public.finpop_inquiries enable row level security;
revoke all on public.finpop_inquiries from public, anon, authenticated;

create or replace function public.submit_finpop_inquiry(
    p_request_id uuid, p_category text, p_title text, p_body text
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
    caller uuid := auth.uid();
begin
    if caller is null then
        raise exception 'Authentication required';
    end if;
    insert into public.finpop_inquiries(user_id, request_id, category, title, body)
    values (caller, p_request_id, p_category, btrim(p_title), btrim(p_body))
    on conflict (user_id, request_id) do nothing;
    if not found and not exists (
        select 1 from public.finpop_inquiries
        where user_id = caller and request_id = p_request_id
          and category = p_category and title = btrim(p_title) and body = btrim(p_body)
    ) then
        raise exception 'Inquiry request already used';
    end if;
    return p_request_id;
end;
$$;
revoke all on function public.submit_finpop_inquiry(uuid, text, text, text) from public, anon;
grant execute on function public.submit_finpop_inquiry(uuid, text, text, text) to authenticated;
