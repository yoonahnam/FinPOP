# 게임 종료·결과·계정 보상

## 확정 규칙

- 양쪽 남은 턴이 모두 0이고 미결 퀴즈·구매·이벤트·열린 차례가 없을 때 정상 종료합니다.
- 총자산 = 현재 게임 G + 최종 소유 칸의 구매가 합계입니다. 음수 잔액도 포함합니다.
- 총자산이 큰 쪽이 승리하며 같으면 무승부입니다. 사용자 승리 10P, 패배·무승부 0P입니다.
- 계정 강화 G 적립 = `max(0, 사용자 최종 총자산 - 700)`입니다. 예: 900G → 200G, 500G → 0G입니다.
- 강화 G는 승패와 무관하게 정상 완료 사용자에게 지급합니다. AI 계정에는 지급하지 않습니다.
- 정상 완료 횟수는 1 증가하며, 다음 게임 단계는 `1 + floor(완료 횟수 / 2)`입니다. 현재 게임 단계는 바꾸지 않습니다.
- 유저 레벨: P < 10이면 1, 10 ≤ P < 50이면 2, 이후 `3 + floor((P-50)/50)`입니다.
- 현재 지원하는 CHEESE·CARAMEL·ONION 중 레벨 조건을 충족한 기존 캐릭터 행만 자동 해금합니다. 강화 레벨·선택 캐릭터는 변경하지 않습니다.
- 마지막 턴의 능력·정산·이벤트가 반영된 뒤 결과를 계산합니다. 포기·일시정지·중도 종료에는 지급하지 않습니다.

규칙 출처: [제안서](https://app.notion.com/p/40d3b0a488d480a8b8b1d5ed0361ddd0), [결과 조회 API](https://app.notion.com/p/4123b0a488d48087b457d4a1c0b4cee5).
제안서 내 강화 G 기준이 충돌하여 2026-12-03 사용자 확인으로 **시작 700G를 제외한 순증가분**을 확정했습니다. Notion 원문은 수정하지 않았습니다.

## 서버 저장 및 중복 방지

- 마지막 일반 턴·AI 턴·무인도 휴식 턴 종료 시 결과·보상·완료 횟수·레벨·해금을 같은 트랜잭션에서 확정합니다.
- `public.game_results`: 게임별 확정 결과와 계정 반영 직후 스냅샷. 사용자 본인의 SELECT만 허용합니다.
- `finpop_private.game_result_rewards`: 게임별 보상과 계정 잔액·포인트·완료 횟수의 전후 값. 앱에서 읽거나 쓸 수 없습니다.
- 게임 ID의 기본 키, 게임·사용자 잠금, 기존 요청 키 캐시로 중복 지급을 차단합니다.
- 원장 저장 실패 시 턴 차감·종료·계정 변경도 함께 롤백합니다.
- 결과 재조회는 저장된 영수증만 반환하며 현재 계정 값이 나중에 바뀌어도 과거 결과를 재계산하지 않습니다.
- 적용 전 이미 종료한 게임에는 자동 소급 지급하지 않습니다. 기존 사용자·게임·캐릭터 행은 마이그레이션 실행만으로 갱신하지 않습니다.

## API

`POST /functions/v1/finpop-api/v1/games/{gameId}/result`

- 사용자 Bearer 토큰·공개 apikey·Content-Type: application/json 필요
- 본문 `{}`. 읽기 전용이므로 expectedVersion·Idempotency-Key는 필요 없습니다.
- 미종료·포기: `409 GAME_NOT_FINISHED`, 이전 버전 종료 게임: `409 RESULT_UNAVAILABLE`, 타인 게임: `403 FORBIDDEN`
- 보상 금액·승자·계정 ID를 요청 본문으로 받을 수 없습니다.

성공 `data`는 아래와 같습니다.

```json
{
  "gameId": "...",
  "status": "FINISHED",
  "winnerPlayerId": "P1",
  "myResult": "WIN",
  "players": [
    {"playerId":"P1","gameGold":710,"ownedTileValue":190,"totalAssets":900},
    {"playerId":"P2","gameGold":660,"ownedTileValue":0,"totalAssets":660}
  ],
  "reward": {"pointsGranted":10,"goldGranted":200,"goldStatus":"GRANTED"},
  "account": {"totalPoints":10,"userLevel":2,"walletGold":225,"completedGameCount":1,"nextQuizStage":1},
  "newlyUnlockedCharacters": ["CARAMEL"],
  "finishedAt": "...",
  "rewardRulesVersion": "net-assets-v1"
}
```

기존 종료·조회 응답의 `game`에도 동일한 `result`와 `rewardGranted`, `completedCountIncremented`를 포함합니다. 앱은 이를 읽기만 합니다.

## 팀원 결과 화면 연결

`GameSessionUi.gameResultUiState()`의 `result`를 화면에 전달합니다. 이동·복원 중에는 결과 화면을 표시하지 않으며 `canStartNewGame`으로 새 대결 버튼을 제어할 수 있습니다.
결과 화면은 새로 제작하지 않았습니다. 기존 종료 알림에 서버 승패·획득 P/G·완료 수를 표시합니다. 기존 황금열쇠의 서버 처리 안내 문구는 제거했습니다.

## Supabase 적용 순서

1. 기존 `game-character-abilities-update.sql`까지 적용된 프로젝트에서 **새 `game-result-rewards-update.sql` 전체만** 실행합니다.
2. `supabase/functions/finpop-api/handler.mjs`를 포함하여 `finpop-api`를 재배포합니다. 진입점 `index.ts`는 유지합니다.
3. 앱을 빌드·설치하고 새 게임을 정상 종료하여 결과·계정 반영을 확인합니다.
4. 같은 게임 재조회·재접속 후 중복 지급되지 않는지 확인합니다.

기존 테이블을 삭제하지 않습니다. 과거 SQL을 다시 실행하면 최신 서버 함수가 덮어써질 수 있습니다. Cron은 필요 없습니다. 실제 Supabase 적용·배포는 사용자가 별도로 진행합니다.

## 검증

- 앱: `gradlew.bat :app:assembleDebug :app:testDebugUnitTest --offline`
- 로컬 DB: `node tools/db-schema/validate-rpc.mjs`
- HTTP: `node --test tools/db-schema/handler.test.mjs`

단일 프로세스 로컬 DB 검증은 실제 다중 연결 경합을 재현하지 않습니다. 운영 DB 동시 요청 검증은 별도입니다.
