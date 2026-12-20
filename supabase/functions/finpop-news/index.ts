import { createHandler } from "./handler.mjs";

// 뉴스 탭 전용 Edge Function: GET /v1/news, GET /v1/market-indicators
// 외부 API 키는 `supabase secrets set` 으로만 넣는다. (소스·앱에 기록 금지)
const handler = createHandler({
  env: {
    NAVER_CLIENT_ID: Deno.env.get("NAVER_CLIENT_ID"),
    NAVER_CLIENT_SECRET: Deno.env.get("NAVER_CLIENT_SECRET"),
    NAVER_NEWS_URL: Deno.env.get("NAVER_NEWS_URL"),
    DATA_GO_KR_SERVICE_KEY: Deno.env.get("DATA_GO_KR_SERVICE_KEY"),
    KOREAEXIM_API_KEY: Deno.env.get("KOREAEXIM_API_KEY"),
  },
});
Deno.serve(handler);
