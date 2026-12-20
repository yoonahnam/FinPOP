# 뉴스 탭 (API-34 경제 뉴스 · API-35 시장 지표)

## 구성

| 위치 | 내용 |
| --- | --- |
| `supabase/functions/finpop-news/` | 뉴스·지표 전용 Edge Function. NAVER API HUB 뉴스 검색, 금융위원회 지수시세, 한국수출입은행 환율을 중계 |
| `app/.../data/news/NewsRepository.kt` | `GET /functions/v1/finpop-news/v1/news`, `/v1/market-indicators` 호출 (로그인 토큰 사용) |
| `app/.../feature/news/NewsViewModel.kt` | 주제·검색어·페이지·지표 상태 (StateFlow) |
| `app/.../feature/news/NewsScreen.kt` | 검색창, 주제 탭, 기사 목록·더 보기, 원문(Custom Tabs), 하단 시장 지표 카드 |
| `navigation/Navigation.kt` | `news` 경로 추가, 대기방·뉴스에 공통 하단 탭 연결 |

응답 형식은 `docs/api` 의 API 명세서(API-34, 35)를 따르고, `data.isSample` 필드만 추가했다.

## API 키가 없을 때

키를 넣기 전에는 서버가 **예시 데이터**를 돌려주고(`isSample: true`), 화면에 "예시 데이터" 배지가 보인다.
실제 기사·시세가 아니므로 시연 전에 반드시 키를 넣는다.

## 키 발급

| secret 이름 | 발급처 |
| --- | --- |
| `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET` | NAVER Cloud Platform › NAVER API HUB (검색 API) |
| `DATA_GO_KR_SERVICE_KEY` | 공공데이터포털 `금융위원회_지수시세정보` 활용신청 → **일반 인증키(Encoding)** |
| `KOREAEXIM_API_KEY` | 한국수출입은행 Open API (환율) 인증키 |
| `NAVER_NEWS_URL` (선택) | 개발자센터 키를 쓰면 `https://openapi.naver.com/v1/search/news.json` |

## 배포

```bash
supabase secrets set NAVER_CLIENT_ID=... NAVER_CLIENT_SECRET=... \
  DATA_GO_KR_SERVICE_KEY=... KOREAEXIM_API_KEY=...
supabase functions deploy finpop-news
```

JWT 검증은 Supabase 기본값(verify_jwt = true)을 그대로 쓴다. 로그인한 사용자만 호출할 수 있다.

## 동작 규칙

- 주제: ALL(경제) / FINANCE(금융) / STOCK(주식) / EXCHANGE(환율) / LIFE_ECONOMY(생활경제). 검색어는 주제어와 함께 검색한다.
- 최신순(`sort=date`), 한 페이지 10건, "기사 더 보기"로 다음 페이지를 이어 붙인다. NAVER 제한으로 최대 1,000건.
- 기사 제목·설명의 `<b>` 태그와 HTML 엔티티는 서버에서 제거한다. 썸네일은 이용 허락된 이미지가 없어 null.
- 지표는 지표별로 따로 실패 처리한다. 실패한 지표만 "조회 불가"로 표시하고 나머지는 유지한다.
- 환율은 영업일 오전 11시 전후에 갱신되므로, 값이 없으면 이전 영업일로 거슬러 올라가 최근 2영업일로 전일 대비를 계산한다.
- 서버 인스턴스 메모리 캐시: 뉴스 5분, 지표 30분.

## 테스트

```bash
node supabase/functions/finpop-news/handler.test.mjs   # 외부 API는 가짜 응답으로 대체
```
