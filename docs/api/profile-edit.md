# 프로필 & 닉네임 변경 (API-07, API-08)

## 구성

| 위치 | 내용 |
| --- | --- |
| `supabase/migrations/20261218000000_profile_edit.sql` | `users.avatar` 칸 추가, `finpop_update_profile`, `finpop_my_avatar` 함수 |
| `data/user/UserRepository.kt` | `updateProfile(nickname, avatar)`, `getMyAvatar()` |
| `feature/mypage/ProfileEditor.kt` | 저장 버튼 → 서버 함수 호출, 오류 문구 |
| `feature/mypage/TemporaryMyPageScreen.kt` | 기기 캐시로 먼저 표시 후 서버 값으로 갱신 |

## 규칙

- 앱은 `users` 테이블을 직접 수정하지 않는다. 서버 함수가 **로그인한 본인 행의 `nickname`, `avatar`만** 바꾼다. (보유 G·레벨은 변경 불가)
- 닉네임: 앞뒤 공백 제거 후 2~8자, 제어문자 금지. 닉네임을 바꾸지 않으면 검사하지 않는다. (8자가 넘는 기존 구글 이름도 사진만 변경 가능)
- 프로필 이미지: `CHEESE` / `CARAMEL` / `ONION` 또는 `photo:` + JPEG Base64 썸네일(약 300KB 이하, JPEG 형식 검사)
- 오류 코드: `AUTH_REQUIRED`, `INVALID_NICKNAME`, `INVALID_AVATAR`, `PROFILE_UNAVAILABLE`
- 사진은 서버에 저장되므로 재로그인·다른 기기에서도 유지된다. 기기에는 빠른 표시용 캐시만 남긴다.

## 적용

Supabase 대시보드 → **SQL Editor**에 마이그레이션 파일 전체를 붙여넣고 **Run**. 여러 번 실행해도 안전하다.
앱 배포 전에 먼저 적용해야 한다. (적용 전에는 저장 시 "저장하지 못했어요" 오류)

## 검증 (로컬 PostgreSQL 16)

정상 변경, 사진 저장·조회, 1자·9자·공백 닉네임 거부, 잘못된 프로필 값·JPEG 아님·Base64 오류 거부,
비로그인 거부, 보유 G 변경 없음, anon 실행 권한 없음, 기존 긴 닉네임 유지한 채 사진만 변경 허용.
