# 캐릭터 관리방 적용 및 연동

## 서버 적용

Supabase SQL Editor에서 `character-management.sql` 전체를 실행합니다. 기존 users, characters, user_characters를 삭제하거나 재생성하지 않습니다. 스키마 관리 권한이 있는 계정으로 실행합니다.
추가되는 것은 finpop_private.character_management_requests와 public.finpop_character_state(), public.finpop_character_action()입니다. 별도 Edge Function 배포나 앱 비밀키는 필요하지 않습니다. PostgREST를 통해 인증된 사용자(게스트 포함)만 호출합니다.

- 읽기: finpop_character_state()
- 변경: finpop_character_action(p_operation, p_character_id, p_expected_level, p_request_id)
- SELECT 또는 UPGRADE만 허용. 사용자 ID는 auth.uid()에서 확인합니다.
- 지원 캐릭터: CHEESE, CARAMEL, ONION. 최대 레벨 5.
- 강화 비용: 1→2 100G / 2→3 200G / 3→4 300G / 4→5 400G.
- 비용 차감, 레벨 상승, 요청 기록은 같은 트랜잭션입니다.
- 요청 UUID 재전송 시 비용을 다시 차감하지 않고 최신 관리방 상태를 반환합니다.
- 새 UUID로 오래된 레벨을 보내도 STATE_CONFLICT로 거절합니다.
- 기존 게임의 캐릭터·레벨 스냅샷과 보상은 수정하지 않습니다.

## 마이페이지 담당자 연결

Navigation에 `character-management` 경로를 등록했습니다. 마이페이지의 버튼에서 다음을 호출합니다.

```kotlin
navController.navigate("character-management") { launchSingleTop = true }
```

NavController를 직접 받지 않는 화면은 `onOpenCharacterManagement: () -> Unit` 콜백을 추가해 Navigation에서 위 동작을 전달하면 됩니다. 대기방에는 진입 버튼을 추가하지 않았습니다. 현재는 확인용 `TemporaryMyPageScreen.kt`를 추가해 대기방/보드의 하단 마이페이지 탭 → 캐릭터 관리로 진입할 수 있습니다. 정식 마이페이지를 연결할 때 임시 Route를 교체하면 됩니다. 임시 화면의 뉴스·보관함·설정·문의는 준비 중 안내만 제공합니다.
화면은 `feature/character/CharacterManagementScreen.kt`의 `CharacterManagementPreview`로 미리 확인할 수 있습니다. Preview 값은 서버 데이터가 아닙니다.

관리방 응답으로 선택 캐릭터와 대기방 갱신 신호를 전달합니다. 마이페이지의 별도 프로필 상태도 복귀 시 다시 조회하도록 연결해 주세요.

## 검증

- `node tools/db-schema/character-management-checks.mjs`: 로컬 DB의 비용·재시도·권한·잔액·최대 레벨 검증.
- `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`: 앱 회귀 검사와 APK 빌드.
- 실제 서버 적용 후: 읽기 → 보유 캐릭터 선택 → 강화 확인 → 재조회 후 G/레벨 유지 → 잠금/부족/MAX 확인.
- 동시에 다른 기기에서 강화한 뒤 이전 레벨로 요청하면 상태 충돌이 표시되고 새로고침 후 최신 수치를 보여야 합니다.
- 강화 전 시작한 게임의 능력은 그대로이며 강화 후 새 게임부터 올라간 능력이 적용되어야 합니다.
