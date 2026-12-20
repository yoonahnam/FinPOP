-- 현재 배포된 RPC의 문항 선택 조건만 변경합니다. 게임/정산/캐릭터 로직은 유지합니다.
-- 기존 게임 서버 SQL 적용 후 실행하세요. 이후 구버전 RPC SQL을 재적용하면 이 파일을 다시 실행하세요.
begin;
set local lock_timeout='5s';
select pg_advisory_xact_lock(hashtextextended('finpop-quiz-stage-fallback-v1',0));
do $patch$
declare
  target regprocedure := to_regprocedure('public.finpop_game_action(uuid,text,uuid,uuid,jsonb)');
  body text;
  old_filter constant text := 'and v.stage=g.quiz_stage and not exists';
  new_filter constant text := 'and v.stage<=g.quiz_stage and not exists';
  old_order constant text := 'order by v.id limit 1 for share of v,root,answer;';
  new_order constant text := 'order by v.stage desc,v.id limit 1 for share of v,root,answer;';
begin
  if target is null then raise exception '게임 RPC가 없습니다. 기존 게임 서버 SQL부터 적용하세요.'; end if;
  body := pg_get_functiondef(target);
  if strpos(body,new_filter)>0 and strpos(body,new_order)>0
     and strpos(body,old_filter)=0 and strpos(body,old_order)=0 then
    raise notice '단계 보충 출제가 이미 적용되어 있습니다.';
    return;
  end if;
  -- 예상한 위치가 정확히 한 곳일 때만 교체합니다. 다른 버전은 임의로 덮어쓰지 않습니다.
  if (length(body)-length(replace(body,old_filter,'')))/length(old_filter)<>1
     or (length(body)-length(replace(body,old_order,'')))/length(old_order)<>1
     or strpos(body,'a.game_id=g.id and a.question_id=v.question_id')=0
     or strpos(body,'v.review_status=''APPROVED'' and root.topic=v_topic')=0 then
    raise exception '문항 선택 코드가 예상과 다릅니다. 현재 RPC 정의를 확인하세요. 변경하지 않았습니다.';
  end if;
  execute replace(replace(body,old_filter,new_filter),old_order,new_order);
end;
$patch$;
select strpos(pg_get_functiondef('public.finpop_game_action(uuid,text,uuid,uuid,jsonb)'::regprocedure),
 'and v.stage<=g.quiz_stage and not exists')>0
 and strpos(pg_get_functiondef('public.finpop_game_action(uuid,text,uuid,uuid,jsonb)'::regprocedure),
 'order by v.stage desc,v.id limit 1 for share of v,root,answer;')>0 as quiz_stage_fallback_applied;
commit;
