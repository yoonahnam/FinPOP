# FinPOP 🍿

보드게임형 금융 지식 습득 서비스 — 모바일소프트웨어 기말 프로젝트 (팀 **티끌모아태산**)

## 팀

| 이름 | 주 담당 |
| --- | --- |
| 남윤아 | 인증·DB·이어하기, NAVER·Gemini·예약 생성·보관함 |
| 정수민 | Compose 화면, 보드·주사위·캐릭터·탭·퀴즈 UI |
| 홍예빈 | 게임 규칙·AI·이벤트·서버 게임 처리·결과 |

## 프로젝트 소개

FinPOP은 금융 개념을 퀴즈와 보드게임으로 익히는 Android 앱입니다.
사용자는 AI와 대결하며 금융 퀴즈를 풀고 칸을 구매해 자산을 모읍니다.
게임 종료 후에는 총자산으로 승패를 판정하고, 획득한 보상으로 캐릭터를 강화할 수 있습니다.

## 주요 기능

- Google 로그인 및 게스트 로그인
- AI와 진행하는 턴제 금융 보드게임
- 10개 금융 주제의 4지선다 퀴즈
- 칸 구매·통행료·황금열쇠·무인도 이벤트
- 게임 일시정지 및 이어하기
- 게임 결과 판정 및 P·G 보상 정산
- 캐릭터 선택·해금·강화
- 퀴즈 카드 보관함 및 오답 확인
- 경제 뉴스 검색·주제별 조회·시장 지표 확인
- 마이페이지 및 닉네임·프로필 이미지 변경
- 고객 문의 전송
- 배경음악·효과음 및 음량 설정

## 개발 환경

- Kotlin / Jetpack Compose / Navigation Compose
- JDK 17
- Android SDK 35
- 최소 실행 버전: Android 8.0(API 26)
- Supabase Auth / PostgreSQL / Edge Functions
- 외부 서비스: Google 로그인, NAVER 뉴스 API, 공공데이터·한국수출입은행 시장 지표 API

## 앱 실행 방법

### 1. 프로젝트 받기

```bash
git clone https://github.com/yoonahnam/FinPOP.git
cd FinPOP
git switch develop
```

Android Studio에서 저장소 루트 폴더를 엽니다.

### 2. Android 개발 환경 설정

- Android SDK Manager에서 SDK Platform 35를 설치합니다.
- Gradle JDK를 17로 설정합니다.
- API 26 이상의 에뮬레이터 또는 Android 기기를 준비합니다.
- Google 로그인 확인에는 Google Play 서비스를 지원하는 환경을 사용합니다.

### 3. 로컬 연결 정보 설정

프로젝트 루트의 `local.properties`에 아래 값을 설정합니다.
`sdk.dir`은 Android Studio에서 생성한 본인 PC의 SDK 경로를 사용합니다.

```properties
sdk.dir=C:/Users/사용자명/AppData/Local/Android/Sdk

SUPABASE_URL=https://프로젝트ID.supabase.co
SUPABASE_KEY=프로젝트의_클라이언트용_anon_key
GOOGLE_WEB_CLIENT_ID=Google_OAuth_웹_클라이언트_ID
```

- 팀에서 배포한 서버를 이용하려면 팀 프로젝트의 연결 정보를 사용합니다.
- Google 로그인은 Android 앱의 패키지명 `com.finpop.app`, 서명 인증서 SHA-1 및 OAuth 설정이 일치해야 합니다.
- 게스트 로그인은 Supabase의 익명 로그인 기능이 활성화되어 있어야 합니다.
- `local.properties`는 Git에 커밋하지 않습니다.
- `service_role` 키와 외부 API 비밀 키는 앱에 넣지 않습니다.

### 4. 앱 실행

1. Android Studio에서 Gradle Sync를 진행합니다.
2. 실행 구성을 `app`으로 선택합니다.
3. 에뮬레이터 또는 실제 기기를 선택하고 Run을 실행합니다.

Windows 터미널에서는 다음 명령으로 빌드할 수 있습니다.

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 생성 위치:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 서버 설정

앱의 게임 진행·보상·프로필·문의 기능은 Supabase 서버를 사용합니다.
앱을 빌드하는 것만으로 서버 테이블과 함수가 자동 생성되지는 않습니다.

팀에서 배포한 서버를 사용하는 경우에는 앱 연결 정보만 설정하면 됩니다.

별도의 Supabase 프로젝트를 구성하는 경우에는 다음 설정이 필요합니다.

- Google 및 익명 인증 설정
- 사용자·캐릭터·퀴즈·게임 관련 테이블과 RPC 적용
- 기본 퀴즈 데이터 등록 및 승인
- `finpop-api`, `finpop-news` Edge Functions 배포
- 프로필 편집 및 고객 문의 마이그레이션 적용
- 외부 뉴스·시장 지표 API 키를 서버 환경 변수로 등록

게임 서버 SQL은 의존 관계가 있으므로 파일을 임의의 순서로 실행하지 않고,
`docs/api`의 기능별 적용 안내를 확인합니다.

주요 문서:

- [게임 서버 API](docs/api/game-server-api.md)
- [게임 결과 및 보상](docs/api/game-result-rewards.md)
- [캐릭터 관리](docs/api/character-management.md)
- [퀴즈 단계 보충 출제](docs/api/game-quiz-stage-fallback.md)
- [뉴스 탭](docs/api/news-tab.md)
- [프로필 편집](docs/api/profile-edit.md)
- [고객 문의](docs/api/customer-inquiry.md)

뉴스 서버의 주요 환경 변수:

```text
NAVER_CLIENT_ID
NAVER_CLIENT_SECRET
DATA_GO_KR_SERVICE_KEY
KOREAEXIM_API_KEY
```

외부 API 키 설정에 따라 예시 데이터 또는 일부 조회 불가 상태가 표시될 수 있습니다.

## 기본 사용 흐름

1. Google 또는 게스트로 로그인합니다.
2. 대기방에서 캐릭터를 선택하고 AI 대결을 시작합니다.
3. 선공 결정 후 주사위를 굴려 이동합니다.
4. 도착한 칸의 퀴즈·구매·이벤트를 진행합니다.
5. 양측의 턴이 모두 소진되면 결과와 보상을 확인합니다.
6. 마이페이지에서 캐릭터 관리·보관함·프로필 편집·고객 문의를 이용합니다.

## 게임 및 보상 규칙

- 시작 잔액: 각 700G
- 진행 횟수: 각 7턴
- 퀴즈 제한 시간: 20초
- 최종 총자산: 게임 잔액 + 최종 소유 칸 구매가 합계
- 총자산이 높은 플레이어가 승리하며, 같으면 무승부
- 승리 보상: 10P
- 패배·무승부 보상: 0P
- 강화용 G 적립: `max(0, 사용자 최종 총자산 - 700)`
- 포기한 게임에는 종료 보상과 완료 횟수를 지급하지 않음
- 캐릭터 선택·강화 결과는 새 게임부터 적용

현재 단계의 승인 문항이 부족하면 이전 단계의 승인 문항으로 보충하며,
같은 게임에서 이미 출제한 원본 문제는 제외합니다.

## 테스트 실행

Android 단위 테스트:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

DB 테스트는 Node.js와 테스트 의존성을 설치한 후 실행합니다.

```powershell
cd tools/db-schema
npm ci
node validate-rpc.mjs
node inquiry-checks.mjs
```

## 기술 스택
Kotlin, Jetpack Compose, Supabase(Auth·PostgreSQL·Edge Functions), Room, DataStore, NAVER 뉴스 API, Gemini

## 디렉토리 구조

    FinPOP/
    ├── app/src/main/java/com/finpop/app/
    │   ├── core/        # network, database, datastore, designsystem, model
    │   ├── data/        # Repository (auth, user, character, game, quiz, news, market)
    │   ├── feature/     # auth, home, game, quiz, news, archive, character, mypage
    │   └── navigation/  # NavHost, 하단 탭
    ├── supabase/        # functions/finpop-api, migrations
    └── docs/            # api, design, meeting-notes

## 협업 규칙

Android 실행 환경과 로그인 화면 연결 방법은 [로그인 화면 적용](docs/design/login-compose.md)을 참고한다.

- 브랜치: `main` ← `develop` ← `feat/<기능>`
- 커밋: `feat:`, `fix:`, `docs:`, `refactor:`, `chore:`
- `develop`으로 PR, 1명 이상 리뷰 후 머지
