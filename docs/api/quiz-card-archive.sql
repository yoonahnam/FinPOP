-- 카드 보관함: 본인이 판정까지 끝낸 퀴즈만 정답·해설과 함께 조회

create or replace function public.my_quiz_cards()
returns table (
  attempt_id uuid,
  game_id uuid,
  tile_id integer,
  topic text,
  source_type text,
  stage integer,
  question text,
  choices jsonb,
  selected_choice_id integer,
  correct_choice_id integer,
  resolution text,
  explanation text,
  sources jsonb,
  resolved_at timestamptz
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.game_id, a.tile_id, a.topic, a.source_type, a.stage,
         a.question, a.choices, a.selected_choice_id, s.correct_choice_id,
         a.resolution, s.explanation, s.source, a.resolved_at
  from public.game_quiz_attempts a
  join public.game_sessions g on g.id = a.game_id
  join finpop_private.game_quiz_answers s on s.attempt_id = a.id
  where g.user_id = (select auth.uid())
    and a.player_id = 'P1'
    and a.resolved_at is not null
  order by a.resolved_at desc;
$$;

revoke all on function public.my_quiz_cards() from public, anon;
grant execute on function public.my_quiz_cards() to authenticated;
