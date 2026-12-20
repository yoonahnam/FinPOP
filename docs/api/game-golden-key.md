# 황금열쇠 서버 처리와 팝업 연결 계약

## 구현 범위

6종 추첨·효과·선택 제한 30초·일시정지·복원·결과 확인 및 차례 종료 인터페이스를 구현합니다. 팀원의 황금열쇠 팝업은 아직 없으므로 임시 팝업·테스트 화면은 만들지 않습니다. 팝업을 전달하기 전까지 앱에서는 수동 대상 선택과 이벤트 결과 확인을 할 수 없으며, 결과 확인 대기 상태에서 멈추는 것이 현재 연결 범위입니다. 서버 API·단위 테스트로 로직을 검증하고 팀원 UI를 받은 후 실제 플레이를 검증합니다.

## 규칙

| 이벤트 | 처리 |
| --- | --- |
| STEAL_TILE | 상대 일반 칸을 무료로 획득. 사용자 선택, AI/시간 초과는 최고가, 동률은 낮은 서버 칸 ID |
| RETURN_TILE | 내 일반 칸을 환급 없이 반납. 사용자 선택, AI/시간 초과는 최저가, 동률은 낮은 서버 칸 ID |
| GAIN_300 / GAIN_200 | 음수 잔액을 포함해 300G/200G 추가 |
| MOVE_ISLAND | 서버 칸 7로 순간이동. 이동 경로의 출발 통과 보상은 없고 다음 자기 차례 1회 대기. 마지막 턴이면 추가 대기 없음 |
| MOVE_START | 서버 칸 0으로 이동하고 200G 1회 지급. 일반 이동 중 받은 출발 보상과는 별개 |

이벤트는 각각 1/6 확률이며 추가 턴은 없습니다. 이동에 따른 치즈 보너스는 기존 순서대로 지급하고 순간이동으로 이동 보너스를 다시 지급하지 않습니다. 다른 9종 능력은 후속 구현 대상입니다.

## 상태·시간·중복 처리

- 선택 후보가 있는 빼앗기·반납: EVENT_PENDING에 eventInstanceId·후보·deadlineAt 저장. 발급 시점부터 30초입니다.
- 후보가 없으면 재추첨 없이 NO_TARGET으로 확정합니다. 골드·이동 이벤트도 현재 이동 트랜잭션에서 즉시 확정합니다.
- 확정 후 TURN_REVIEW와 lastEventResult를 반환합니다. 앱은 결과 확인을 저장한 뒤 기존 차례 종료 API를 호출합니다. AI도 같은 확인 게이트를 사용합니다.
- 마감 이후 수동 선택이 들어오면 사용자 대상 대신 자동 선택 기준을 적용합니다. 클라이언트의 시간·금액·이벤트 종류는 받지 않습니다.
- 일시정지 시 서버에서 선택 남은 시간을 저장하고, 재개 시 마감 시각을 다시 설정합니다. 이미 마감됐으면 자동 확정 후 정지합니다.
- 플레이 중 30초가 지나면 앱이 event-timeouts를 호출합니다. 이번 AI 시연 버전에서는 Cron을 등록하지 않습니다.
- 메뉴에서 명시적으로 일시정지한 뒤 나가면 PAUSED와 남은 시간이 유지됩니다. 재개하면 저장된 시간부터 진행합니다.
- 일시정지 없이 앱을 닫거나 강제 종료·연결 단절이 발생하면 서버 마감 시각은 계속 흐릅니다. 종료 자체를 자동 정지로 취급하지 않습니다.
- 앱 종료 중에는 예약 처리를 하지 않고, 재접속 GET 또는 다음 요청에서 만료 여부를 판정합니다. 이미 30초가 지났으면 자동 선택 기준을 적용합니다.
- 원래 요청 키·본문 재시도와 새 키 중복 요청 모두 재지급·재추첨을 막습니다. 다른 요청이 먼저 확정한 정상 상태 충돌은 최신 GET 결과로 복구합니다.
- 포기 시 미결 이벤트는 CANCELLED로 보존하고 이후 효과 적용에서 제외합니다. 기존 계정·문항 데이터는 변경하지 않습니다.

## API

기준 경로: /functions/v1/finpop-api/v1/games/{gameId}. 기존 인증·Idempotency-Key·expectedVersion 규칙을 따릅니다.

| POST 경로 | 본문 |
| --- | --- |
| /event-decisions | expectedVersion, eventInstanceId, targetTileId |
| /event-timeouts | expectedVersion, eventInstanceId |
| /ai/event-decisions | expectedVersion, eventInstanceId |

성공 응답은 data.eventResult 및 data.game입니다. 이동 응답·GET의 game에는 pendingEvent와 lastEventResult가 포함됩니다. 이벤트 선택 제한은 game-config.eventSelectionTimeLimitSeconds=30입니다.

## 팀원 팝업 연결

ServerGameBoardRoute의 goldenKeyOverlay 슬롯에 완성된 팝업을 전달합니다.

- GameGoldenKeyUiState: 선택 대기/결과, 후보, 초 단위 남은 시간, canSelect, canConfirm, busy
- GameGoldenKeyActions.chooseServerTile: 선택한 후보의 serverTileId 전달
- GameGoldenKeyActions.confirmResult: 결과 확인 및 차례 마무리
- 후보는 serverTileId와 화면용 boardTileId를 함께 제공합니다. 화면 칸 ID를 API로 보내지 않습니다.
- 닫기·뒤로가기로 대상 선택을 건너뛰지 않습니다. 선택 시간은 서버 마감 시각 기준입니다.
- 소유 표시·잔액·위치는 서버 game에서 반영합니다. UI에서 임의로 더하거나 차감하지 않습니다.

## 서버 적용과 운영 정책

1. game-session-controls-update.sql이 적용된 프로젝트에서 game-golden-key-update.sql 전체를 실행합니다. public.game_events와 서버 함수만 추가·갱신하며 이전 테이블을 재생성하지 않습니다.
2. finpop-api/handler.mjs를 포함해 Edge Function을 배포합니다. index.ts는 변경하지 않습니다.
3. Cron은 등록하지 않습니다. 이번 버전은 플레이 중 제한 시간과 명시적 일시정지·이어하기를 사용합니다.
4. 팀원 팝업 연결 후 실기기에서 6종·30초 선택·정지/재개·재실행·중복 클릭·포기를 검증합니다.

사용자 확인 기준으로 SQL 적용과 Edge Function 배포는 완료됐으며 Cron은 등록하지 않은 상태입니다. 이번 정책 정리에서는 원격 DB·함수·예약 설정을 변경하지 않았습니다.

서버 배치 함수 public.finpop_resolve_event_timeouts는 향후 운영용으로 남겨두지만 이번 버전에서 예약하거나 호출할 필요는 없습니다. 단위 검증에서 직접 호출하는 경우만 테스트합니다. 자동 정지가 필요해지면 별도 정책으로 구현하며, 앱 종료를 감지해 서버 시간을 멈춘다고 가정하지 않습니다.

## 검증 명령

- JDK 17: gradlew.bat :app:assembleDebug :app:testDebugUnitTest --offline
- DB: node tools/db-schema/validate-rpc.mjs
- HTTP: node --test tools/db-schema/handler.test.mjs

추가 운영 설정은 필요 없습니다. 팀원 팝업 전달 후 선택·결과 확인 화면을 연결해야 합니다.
