# 치즈·카라멜·어니언 능력

이번 단계의 지원 범위는 3종입니다. 다른 7종의 능력, 계정 성장·자동 해금·강화 API·캐릭터 선택 화면은 이번 변경에 포함하지 않습니다.

규칙 근거: https://app.notion.com/40d3b0a488d480a8b8b1d5ed0361ddd0 의 4.6.5 및 공통 처리·예외.

## 확정 규칙

| 캐릭터 | 능력 ID | Lv.1~5 | 조건·상한 |
| --- | --- | --- | --- |
| 치즈 CHEESE | GOLDEN_POP | 30 / 35 / 40 / 45 / 50G | 실제 일반 주사위 이동당 1회, 최대 7회 |
| 카라멜 CARAMEL | SWEET_CORRECT | 30 / 35 / 40 / 45 / 50G | 퀴즈 정답당 1회, 최대 7회 |
| 어니언 ONION | LAYERED_SAFETY | 최대 40 / 50 / 60 / 70 / 80G | 실제 지급한 방문 금액 한도 내 보전, 최대 3회 |

- 치즈: 선공 주사위·황금열쇠 순간이동·무인도 대기에는 발동하지 않습니다. 일반 이동 보너스 → 출발 보상 → 칸 효과 순서입니다.
- 카라멜: 미점유 칸에서는 구매·패스와 무관하게 정답 판정 후 지급합니다. 상대 칸에서는 반액 정산 후 지급합니다. 오답·시간 초과·퀴즈 없는 칸에서는 지급하지 않습니다.
- 어니언: 정답 반액·오답/시간 초과 전액을 상대에게 먼저 지급한 뒤 시스템이 보전합니다. 상대 수령액을 줄이지 않고 방문 금액보다 많이 보전하지 않습니다. 지급액이 없으면 횟수도 소비하지 않습니다.
- 음수 잔액과 마지막 턴에도 해당 조건이면 즉시 발동합니다. 게임 지갑만 변경하며 계정 지갑·포인트·완료 횟수는 변경하지 않습니다.
- AI는 기존대로 치즈 Lv.1이며 정답률 70% 규칙을 유지합니다. 발동 횟수는 각 참가자별로 보관합니다.

## 보존·중복 방지

- 게임 시작 시 캐릭터·캐릭터 레벨을 고정하고 abilityRulesVersion=popcorn-3-v1을 저장합니다. 대결 중 계정 강화가 해당 판에 반영되지 않습니다.
- game_players.ability_state.triggerCount를 유지하며 새로운 단계·정지·재접속으로 초기화하지 않습니다. 기존 치즈 게임의 발동 횟수도 보존합니다.
- 비공개 game_ability_rewards에 이동 차례 또는 문항 ID별 지급 기록을 남깁니다. 고유 제약과 요청 키·문항 상태 검사로 중복 지급을 막습니다.
- 보너스·방문 정산·판정·게임 상태 변경은 동일 트랜잭션입니다. 이후 이벤트 처리 오류가 나면 보너스와 원장도 함께 롤백됩니다.
- 기존 판정·이동에 대해서는 능력을 소급 지급하지 않습니다. 과거 문항의 새 방문 정산 컬럼은 기본 0이며 과거 잔액을 재계산하지 않습니다.

## 응답·화면

- game-config: abilityRulesVersion, supportedCharacterIds, characterAbilities 추가. 기존 경로·요청 본문은 유지합니다.
- game: abilityRulesVersion, 현재 차례 abilityEvents 추가.
- players: 기존 characterId·characterLevel·abilityState를 앱에서도 읽습니다.
- lastQuizResult: 실제 payment와 문항 능력 지급 내역 abilityEvents를 반환합니다. 미응답 문항의 정답·해설은 계속 비공개입니다.
- 기존 퀴즈 카드에 카라멜 정답 보너스·어니언 보전 금액을 표시합니다. 잔액은 서버 gameGold만 사용하며 앱에서 보너스를 다시 더하지 않습니다.

## Supabase 적용

1. 기존 황금열쇠 업데이트가 적용된 DB의 SQL Editor에서 game-character-abilities-update.sql 전체를 실행합니다.
2. 누락된 3종 캐릭터 기본 행만 추가하고 기존 캐릭터 행은 덮어쓰지 않습니다. users·user_characters·선택 캐릭터·계정 강화 레벨·지갑은 변경하지 않습니다.
3. 카라멜 기본 해금 기준은 유저 Lv.2, 어니언은 Lv.3입니다. 보유 캐릭터 등록과 선택은 담당 팀원의 계정·캐릭터 기능을 따릅니다. 이 업데이트는 모든 사용자에게 캐릭터를 자동 지급하지 않습니다.
4. HTTP 경로와 Edge Function 코드는 변경하지 않아 재배포는 필요 없습니다. Android app은 다시 빌드·설치합니다.
5. 캐릭터 선택이 가능한 계정으로 3종·정답/오답·정산·정지/재개·중복 클릭을 실제 검증합니다.

이 SQL을 최신 업데이트로 적용합니다. 과거 game-turn-update나 game-golden-key-update를 다시 적용하면 새 RPC가 덮어써질 수 있습니다. Cron 등록은 필요 없습니다.

## 검증

- 앱: gradlew.bat :app:assembleDebug :app:testDebugUnitTest --offline
- DB: node tools/db-schema/validate-rpc.mjs
- HTTP: node --test tools/db-schema/handler.test.mjs

로컬 테스트의 캐릭터 보유·레벨 설정은 테스트 DB에서만 수행합니다. 실제 Supabase에 대한 적용 및 플레이 검증은 별도입니다.
