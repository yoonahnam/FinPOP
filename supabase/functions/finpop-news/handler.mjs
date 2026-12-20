// FinPOP 뉴스 탭 서버 (API-34 경제 뉴스 목록, API-35 시장 지표 조회)
// - NAVER API HUB 뉴스 검색, 금융위원회 지수시세(공공데이터포털), 한국수출입은행 환율을 중계한다.
// - 외부 API 키는 Supabase secrets 에만 두고 앱에는 절대 넣지 않는다.
// - 키가 아직 없으면 화면 개발이 가능하도록 "예시 데이터"(isSample: true)를 돌려준다.

export const CATEGORY_QUERY = {
  ALL: "경제",
  FINANCE: "금융 은행",
  STOCK: "증시 주식",
  EXCHANGE: "환율",
  LIFE_ECONOMY: "물가 생활경제",
};
export const SYMBOLS = ["KOSPI", "KOSDAQ", "USD_KRW", "JPY_KRW", "EUR_KRW"];

const INDEX_NAME = { KOSPI: "코스피", KOSDAQ: "코스닥" };
const FX_CODE = { USD_KRW: "USD", JPY_KRW: "JPY(100)", EUR_KRW: "EUR" };
const UNIT = {
  KOSPI: "point", KOSDAQ: "point",
  USD_KRW: "KRW per 1 USD", JPY_KRW: "KRW per 100 JPY", EUR_KRW: "KRW per 1 EUR",
};
const NEWS_TTL_MS = 5 * 60 * 1000;
const MARKET_TTL_MS = 30 * 60 * 1000;
const MARKET_DEADLINE_MS = 10 * 1000; // 앱 읽기 제한(20초)보다 넉넉히 짧게

// NAVER 검색은 "경제"라는 글자만 있어도("경제적 갈등", "지역경제") 결과에 넣기 때문에
// 한 번에 넉넉히 받아 온 뒤 경제 기사만 남긴다.
const RAW_PER_PAGE = 100; // NAVER 한 번 최대 100건
const ECON_WORDS = [
  "경제", "금리", "기준금리", "증시", "주식", "주가", "코스피", "코스닥", "나스닥", "다우지수", "S&P", "환율", "달러", "엔화", "위안화",
  "원화", "물가", "인플레", "금융", "은행", "대출", "예금", "적금", "이자", "투자", "채권", "국채", "펀드", "ETF", "배당",
  "부동산", "집값", "전세", "세금", "세제", "관세", "수출", "수입", "무역", "성장률", "GDP", "소비", "실적", "매출", "영업이익",
  "기업", "상장", "IPO", "연금", "보험", "카드사", "신용카드", "가계", "재정", "예산", "유가", "반도체", "고용", "일자리", "임금", "한은",
  "연준", "Fed", "개미", "코인", "비트코인", "가상자산", "자산", "부채", "적자", "흑자", "경기 침체", "경기침체", "경기 둔화", "경기둔화", "경기 회복", "경기회복", "경기부양", "경기 전망",
];
// 주제 탭은 제목에 그 탭의 단어가 있어야만 보여준다. (설명은 보지 않음)
const CATEGORY_WORDS = {
  FINANCE: ["금융", "은행", "금리", "기준금리", "대출", "예금", "적금", "이자", "저축", "보험사", "보험료", "카드사", "신용카드",
    "신용점수", "한은", "한국은행", "연준", "Fed", "금감원", "금융감독원", "금융위", "금융당국"],
  STOCK: ["증시", "주식", "주가", "코스피", "코스닥", "나스닥", "다우지수", "S&P", "ETF", "상장", "IPO", "공모주", "배당",
    "증권", "시가총액", "시총", "순매수", "순매도"],
  EXCHANGE: ["환율", "달러", "엔화", "엔저", "엔고", "위안화", "유로화", "원화", "외환", "환전", "강달러", "약달러"],
  LIFE_ECONOMY: ["물가", "장바구니", "생활비", "집값", "전셋값", "전세", "월세", "공공요금", "전기요금", "가스요금", "난방비",
    "기름값", "휘발유", "연말정산", "국민연금", "최저임금", "월급", "가계부채", "가계대출"],
};
// 전체 탭: 네 주제 탭 단어 + 거시경제 단어 (기업·예산·소비처럼 넓은 단어는 제외)
const ALL_WORDS = [...new Set([
  ...Object.values(CATEGORY_WORDS).flat(),
  "경제성장률", "성장률", "GDP", "경기 침체", "경기침체", "경기 둔화", "경기둔화", "경기 회복", "경기회복", "인플레이션",
  "디플레이션", "세금", "증세", "감세", "관세", "무역수지", "경상수지", "수출", "부동산", "채권", "국채", "가상자산", "비트코인",
])];

// 칼럼·사설·연재 코너는 의견 글이라 제외 (예: [천자칼럼], [사설], [하현옥의 시시각각], [더페어 돋보기])
const OPINION = /^\s*[\[［【<〈]\s*[^\]］】>〉]*(칼럼|사설|시론|기고|논단|오피니언|기자수첩|데스크|시각|만물상|분수대|여적|횡설수설|돋보기|프리즘|에세이|단상|광장|포럼|인터뷰)[^\]］】>〉]*[\]］】>〉]/;
// 행사·홍보·지역 소식 (포럼, 특강, 협약, 시상식, 기부 등)
const EVENT = /포럼|특강|세미나|강연|간담회|설명회|협약|MOU|업무협약|시상식|표창|기부|후원|봉사|성금|기탁|송년|신년회|개최|출범식|착공|준공|개통/;
const BLOCK_TITLE = /^\s*[\[［【(]\s*(인사|부고|포토|사진|화보|게시판|알림|모집|공고|운세|오늘의\s*운세|날씨)\s*[\]］】)]/;
const ENTERTAINMENT = /결혼|이혼|열애|연애|돌싱|아이돌|예능|드라마|컴백|팬미팅|웨딩|신혼|불륜|데뷔|걸그룹|보이그룹|오디션|시어머니|연예/;
// 스포츠 기사: 팀·리그 이름에 "금융", "은행", "생명", "카드사" 같은 단어가 들어가는 경우가 많아 따로 거른다.
const SPORTS = /배구|야구|축구|농구|골프|V리그|K리그|KBO|KBL|WKBL|프로야구|봄배구|가을야구|득점|홈런|세트스코어|사령탑|감독은|감독이|선수단|FA 계약|국가대표|월드컵|챔피언결정전|우승|결승전|플레이오프|맞대결|e스포츠/;
// 스포츠·연예 전문 매체
const BLOCK_HOSTS = [
  "osen.co.kr", "sportschosun.com", "sports.chosun.com", "spotvnews.co.kr", "xportsnews.com", "mydaily.co.kr",
  "starnews.mt.co.kr", "tvreport.co.kr", "topstarnews.net", "isplus.com", "sports.donga.com", "stoo.com",
  "sportalkorea.com", "sports.khan.co.kr", "sportsseoul.com", "sportsworldi.com", "mksports.co.kr", "sports.hankooki.com",
  "newsen.com", "enews24.net", "dispatch.co.kr", "tenasia.hankyung.com", "sports.news.naver.com", "joynews24.com",
];
const isBlockedHost = (url) => {
  try {
    const host = new URL(url).hostname.replace(/^(www|m)\./, "");
    return BLOCK_HOSTS.some((h) => host === h || host.endsWith("." + h));
  } catch { return false; }
};

/**
 * 경제 기사인지 판단. 제목만 본다.
 * - 전체(ALL): 제목에 경제 단어가 있어야 함
 * - 주제 탭: 제목에 그 탭의 단어가 있어야 함 (예: 금융 탭은 은행·금리·대출 등)
 * - 연예·스포츠·공지·스포츠/연예 매체 기사는 항상 제외
 */
export function isEconomicArticle(title, description, category = "ALL", q = "", url = "") {
  if (BLOCK_TITLE.test(title) || OPINION.test(title) || ENTERTAINMENT.test(title) || EVENT.test(title)) return false;
  if (isBlockedHost(url) || SPORTS.test(title) || SPORTS.test(description)) return false;
  const text = title.replace(/경제적|경제력|경제학/g, "");
  const words = CATEGORY_WORDS[category] ?? ALL_WORDS;
  // 검색어가 있으면 제목에 검색어가 있고 경제 기사이면 통과
  if (q) return text.includes(q) && (words.some((w) => text.includes(w)) || ECON_WORDS.some((w) => text.includes(w)));
  return words.some((w) => text.includes(w));
}

const meta = (uuid) => ({ serverTime: new Date().toISOString(), requestId: uuid() });

/** <b>태그와 HTML 엔티티를 제거한다. NAVER 검색 결과의 title/description 은 HTML 조각이다. */
export function cleanText(s = "") {
  return s
    .replace(/<[^>]*>/g, "")
    .replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ").trim();
}

function hostOf(url) {
  try { return new URL(url).hostname.replace(/^(www|m|news)\./, ""); } catch { return null; }
}

async function articleId(link) {
  const bytes = new TextEncoder().encode(link);
  const hash = await crypto.subtle.digest("SHA-1", bytes);
  return "news_" + [...new Uint8Array(hash)].slice(0, 8).map((b) => b.toString(16).padStart(2, "0")).join("");
}

const ymd = (d) => d.toISOString().slice(0, 10).replace(/-/g, "");
const toIsoDate = (s) => `${s.slice(0, 4)}-${s.slice(4, 6)}-${s.slice(6, 8)}`;
const num = (s) => (s == null || s === "" ? null : Number(String(s).replace(/,/g, "")));
const round = (n, d = 2) => (n == null || Number.isNaN(n) ? null : Math.round(n * 10 ** d) / 10 ** d);
/** 한국 시간 기준 오늘 날짜 */
const kstToday = (now) => new Date(now.getTime() + 9 * 3600 * 1000);

export function createHandler({
  env = {},
  fetcher = fetch,
  uuid = () => crypto.randomUUID(),
  now = () => new Date(),
  deadlineMs = MARKET_DEADLINE_MS,
} = {}) {
  const cache = new Map(); // 인스턴스 메모리 캐시 (같은 요청 반복 호출 절약)
  const cached = async (key, ttl, load) => {
    const hit = cache.get(key);
    if (hit && now().getTime() - hit.at < ttl) return hit.value;
    const value = await load();
    cache.set(key, { at: now().getTime(), value });
    if (cache.size > 200) cache.delete(cache.keys().next().value);
    return value;
  };

  const json = (status, body) =>
    Response.json(body, { status, headers: { "Cache-Control": "no-store" } });
  const ok = (data) => json(200, { data, meta: meta(uuid) });
  const fail = (status, code, message) =>
    json(status, { error: { code, message, details: {} }, meta: meta(uuid) });

  // ---------- API-34 경제 뉴스 ----------
  async function news(url) {
    const p = url.searchParams;
    const category = (p.get("category") ?? "ALL").toUpperCase();
    const q = (p.get("q") ?? "").trim();
    const sort = p.get("sort") ?? "date";
    const page = Number(p.get("page") ?? 1);
    const size = Number(p.get("size") ?? 10);
    if (!(category in CATEGORY_QUERY) || q.length > 100 || !["date", "sim"].includes(sort) ||
        !Number.isInteger(page) || page < 1 || !Number.isInteger(size) || size < 1 || size > 50)
      return fail(400, "INVALID_SEARCH", "검색 조건을 확인해 주세요.");

    // 검색 결과를 RAW_PER_PAGE건씩 받아서 경제 기사만 남긴다. (걸러진 만큼 한 페이지 건수는 size보다 적거나 많을 수 있음)
    const start = (page - 1) * RAW_PER_PAGE + 1;
    if (start > 1000) return ok({ items: [], page, size, hasNext: false, fetchedAt: now().toISOString(), isSample: false });

    const id = env.NAVER_CLIENT_ID, secret = env.NAVER_CLIENT_SECRET;
    if (!id || !secret) return ok(sampleNews(page, size, category, q, now()));

    // 검색어가 있으면 주제어와 함께 검색해 경제 기사 위주로 좁힌다.
    const query = q ? `${q} ${category === "ALL" ? "경제" : CATEGORY_QUERY[category]}` : CATEGORY_QUERY[category];
    const key = `news|${category}|${q}|${sort}|${start}`;
    try {
      const data = await cached(key, NEWS_TTL_MS, async () => {
        const api = new URL(env.NAVER_NEWS_URL ?? "https://naverapihub.apigw.ntruss.com/search/v1/news");
        api.search = new URLSearchParams({ query, display: String(RAW_PER_PAGE), start: String(start), sort }).toString();
        // API HUB 키와 개발자센터(openapi.naver.com) 키 헤더를 모두 지원한다.
        const legacy = api.hostname === "openapi.naver.com";
        const res = await fetcher(api, {
          headers: legacy
            ? { "X-Naver-Client-Id": id, "X-Naver-Client-Secret": secret }
            : { "X-NCP-APIGW-API-KEY-ID": id, "X-NCP-APIGW-API-KEY": secret },
          signal: AbortSignal.timeout(8000),
        });
        if (!res.ok) throw new Error("NAVER " + res.status);
        const body = await res.json();
        const raw = (body.items ?? []).filter((it) =>
          isEconomicArticle(cleanText(it.title), cleanText(it.description), category, q, it.originallink || it.link));
        const items = await Promise.all(raw.map(async (it) => {
          const originalUrl = it.originallink || it.link;
          return {
            articleId: await articleId(originalUrl),
            title: cleanText(it.title),
            description: cleanText(it.description),
            sourceName: hostOf(originalUrl),
            originalUrl,
            publishedAt: it.pubDate ? new Date(it.pubDate).toISOString() : null,
            thumbnailUrl: null, // 이용 허락된 이미지가 없으므로 제공하지 않음 (제안서 4.8.1)
          };
        }));
        const total = Math.min(Number(body.total ?? 0), 1000);
        return { items, page, size, hasNext: start + RAW_PER_PAGE <= total, fetchedAt: now().toISOString(), isSample: false };
      });
      return ok(data);
    } catch (e) {
      console.error("news", e?.message);
      return fail(503, "NEWS_UPSTREAM_UNAVAILABLE", "뉴스를 불러오지 못했습니다.");
    }
  }

  // ---------- API-35 시장 지표 ----------
  async function indexQuote(symbol) {
    const key = env.DATA_GO_KR_SERVICE_KEY;
    const begin = new Date(now().getTime() - 14 * 86400 * 1000);
    const api = new URL("https://apis.data.go.kr/1160100/GetMarketIndexInfoService_V2/getStockMarketIndex_V2");
    // serviceKey 는 포털에서 받은 '인코딩된 키'를 그대로 붙여야 하므로 직접 이어 붙인다.
    const params = new URLSearchParams({
      resultType: "json", numOfRows: "10", pageNo: "1", idxNm: INDEX_NAME[symbol], beginBasDt: ymd(begin),
    });
    const res = await fetcher(`${api}?serviceKey=${key}&${params}`, { signal: AbortSignal.timeout(8000) });
    if (!res.ok) throw new Error("INDEX " + res.status);
    const body = await res.json();
    let rows = body?.response?.body?.items?.item ?? [];
    if (!Array.isArray(rows)) rows = [rows];
    const latest = rows.sort((a, b) => String(b.basDt).localeCompare(String(a.basDt)))[0];
    if (!latest) throw new Error("INDEX empty");
    return {
      value: num(latest.clpr), baseDate: toIsoDate(String(latest.basDt)),
      change: num(latest.vs), changeRate: num(latest.fltRt), source: "금융위원회 지수시세정보",
    };
  }

  async function fxDay(date) {
    const api = new URL(env.KOREAEXIM_URL ?? "https://oapi.koreaexim.go.kr/site/program/financial/exchangeJSON");
    api.search = new URLSearchParams({ authkey: env.KOREAEXIM_API_KEY, searchdate: ymd(date), data: "AP01" }).toString();
    const res = await fetcher(api, { signal: AbortSignal.timeout(8000) });
    if (!res.ok) throw new Error("FX " + res.status);
    const rows = await res.json();
    return Array.isArray(rows) ? rows.filter((r) => r.result === 1) : [];
  }

  /**
   * 최근 영업일 2일치 환율. 주말·공휴일·오전 11시 이전에는 빈 배열이 오므로
   * 최근 8일을 한꺼번에(병렬로) 조회한 뒤 값이 있는 최신 2일을 고른다.
   */
  async function fxTwoDays() {
    const today = kstToday(now());
    const dates = Array.from({ length: 8 }, (_, i) => new Date(today.getTime() - i * 86400 * 1000));
    const results = await Promise.all(dates.map(async (date) => {
      try { return { date, rows: await fxDay(date) }; } catch { return { date, rows: [] }; }
    }));
    const days = results.filter((d) => d.rows.length).slice(0, 2);
    if (!days.length) throw new Error("FX empty");
    return days;
  }

  /** 지정 시간 안에 끝나지 않으면 실패로 처리 (앱 제한 시간 20초보다 짧게) */
  const withDeadline = (promise, ms, label) => {
    let timer;
    const timeout = new Promise((_, reject) => { timer = setTimeout(() => reject(new Error(label + " timeout")), ms); });
    return Promise.race([promise, timeout]).finally(() => clearTimeout(timer));
  };

  async function market(url) {
    const raw = url.searchParams.get("symbols");
    const symbols = raw ? raw.split(",").map((s) => s.trim().toUpperCase()).filter(Boolean) : SYMBOLS;
    if (!symbols.length || symbols.some((s) => !SYMBOLS.includes(s)))
      return fail(400, "INVALID_SYMBOL", "지원하지 않는 지표 코드입니다.");

    const fetchedAt = now().toISOString();
    const unavailable = (symbol, source) => ({
      symbol, value: null, unit: UNIT[symbol], baseDate: null, change: null, changeRate: null,
      source, status: "UNAVAILABLE", fetchedAt,
    });
    if (!env.DATA_GO_KR_SERVICE_KEY && !env.KOREAEXIM_API_KEY)
      return ok({ items: sampleMarket(symbols, fetchedAt), isSample: true });

    // 환율은 주가지수와 동시에 조회하고, 전체에 제한 시간을 둔다.
    const needFx = symbols.some((s) => FX_CODE[s]) && env.KOREAEXIM_API_KEY;
    const fxPromise = needFx
      ? withDeadline(cached("fx", MARKET_TTL_MS, fxTwoDays), deadlineMs, "fx")
          .catch((e) => { console.error("fx", e?.message); return null; })
      : Promise.resolve(null);
    const items = await Promise.all(symbols.map(async (symbol) => {
      if (INDEX_NAME[symbol]) {
        if (!env.DATA_GO_KR_SERVICE_KEY) return unavailable(symbol, "금융위원회 지수시세정보");
        try {
          const quote = await withDeadline(
            cached("idx|" + symbol, MARKET_TTL_MS, () => indexQuote(symbol)), deadlineMs, "index");
          return { symbol, unit: UNIT[symbol], status: "AVAILABLE", fetchedAt, ...quote };
        } catch (e) {
          console.error("index", symbol, e?.message);
          return unavailable(symbol, "금융위원회 지수시세정보");
        }
      }
      const source = "한국수출입은행 환율정보";
      const fx = await fxPromise;
      const pick = (day) => num(day?.rows.find((r) => r.cur_unit === FX_CODE[symbol])?.deal_bas_r);
      const value = pick(fx?.[0]);
      if (value == null) return unavailable(symbol, source);
      const prev = pick(fx?.[1]);
      const change = prev == null ? null : round(value - prev);
      return {
        symbol, value, unit: UNIT[symbol], baseDate: fx[0].date.toISOString().slice(0, 10),
        change, changeRate: prev ? round(((value - prev) / prev) * 100, 4) : null,
        source, status: "AVAILABLE", fetchedAt,
      };
    }));
    return ok({ items, isSample: false });
  }

  return async (request) => {
    try {
      const url = new URL(request.url);
      const path = url.pathname.replace(/^\/(?:functions\/v1\/)?finpop-news(?=\/|$)/, "") || "/";
      if (request.method === "OPTIONS") return new Response(null, { status: 204 });
      if (request.method !== "GET") return fail(405, "METHOD_NOT_ALLOWED", "지원하지 않는 메서드입니다.");
      if (path === "/v1/news") return await news(url);
      if (path === "/v1/market-indicators") return await market(url);
      return fail(404, "RESOURCE_NOT_FOUND", "요청한 API를 찾을 수 없습니다.");
    } catch (e) {
      console.error(e);
      return fail(500, "INTERNAL_ERROR", "서버 오류가 발생했습니다.");
    }
  };
}

// ---------- API 키가 없을 때 쓰는 예시 데이터 (실제 기사·시세 아님) ----------
const SAMPLE_TITLES = [
  ["기준금리 동결, 대출 이자에는 어떤 영향이?", "금리가 유지되면 변동금리 대출의 이자 부담은 당분간 비슷하게 이어진다.", "FINANCE"],
  ["예금 금리 비교할 때 꼭 봐야 할 세 가지", "우대 조건, 세전·세후 이자, 예금자보호 한도를 함께 확인해야 한다.", "FINANCE"],
  ["코스피 강보합 마감, 외국인 순매수 이어져", "외국인 투자자의 매수세가 지수를 받쳤다는 분석이 나왔다.", "STOCK"],
  ["배당주 투자, 배당수익률만 보면 안 되는 이유", "주가 하락으로 수익률이 높아 보이는 경우를 구분해야 한다.", "STOCK"],
  ["원·달러 환율 소폭 하락, 해외여행 환전 시점은?", "환율 변동 폭이 클 때는 나눠서 환전하는 방법이 거론된다.", "EXCHANGE"],
  ["엔화 약세 지속, 일본 여행 수요 증가", "엔화 가치가 낮아지면 원화로 환산한 여행 경비가 줄어든다.", "EXCHANGE"],
  ["장바구니 물가 상승, 소비자물가지수란?", "소비자물가지수는 가계가 사는 상품·서비스 가격 변동을 보여준다.", "LIFE_ECONOMY"],
  ["사회초년생 첫 월급, 통장 쪼개기 방법", "생활비·비상금·저축 통장을 나누면 지출 관리가 쉬워진다.", "LIFE_ECONOMY"],
  ["신용점수 올리는 생활 습관", "연체 없이 카드를 쓰고 소액이라도 꾸준히 상환한 기록이 도움이 된다.", "FINANCE"],
  ["ETF 처음 시작한다면 알아둘 용어", "운용보수, 추적오차, 분배금의 의미를 먼저 알아두면 좋다.", "STOCK"],
  ["수출 증가에 경상수지 흑자 전환", "상품 수출이 늘면서 경상수지가 흑자로 돌아섰다.", "LIFE_ECONOMY"],
  ["달러 강세가 수입 물가에 미치는 영향", "환율이 오르면 원화로 계산한 수입품 가격도 따라 오른다.", "EXCHANGE"],
];

export function sampleNews(page, size, category, q, now) {
  const all = SAMPLE_TITLES
    .filter(([, , c]) => category === "ALL" || c === category)
    .filter(([t, d]) => !q || t.includes(q) || d.includes(q));
  const slice = all.slice((page - 1) * size, page * size);
  return {
    items: slice.map(([title, description], i) => ({
      articleId: `sample_${category}_${page}_${i}`,
      title: `[예시] ${title}`,
      description,
      sourceName: "FinPOP 예시",
      originalUrl: "https://search.naver.com/search.naver?where=news&query=" + encodeURIComponent(title),
      publishedAt: new Date(now.getTime() - ((page - 1) * size + i) * 47 * 60 * 1000).toISOString(),
      thumbnailUrl: null,
    })),
    page, size, hasNext: page * size < all.length, fetchedAt: now.toISOString(), isSample: true,
  };
}

function sampleMarket(symbols, fetchedAt) {
  const base = {
    KOSPI: [2500.0, 10.0, 0.4016], KOSDAQ: [720.5, -3.2, -0.4422],
    USD_KRW: [1380.0, 2.5, 0.1815], JPY_KRW: [920.3, -1.1, -0.1194], EUR_KRW: [1495.4, 0.0, 0.0],
  };
  return symbols.map((symbol) => ({
    symbol, value: base[symbol][0], unit: UNIT[symbol], baseDate: fetchedAt.slice(0, 10),
    change: base[symbol][1], changeRate: base[symbol][2], source: "예시 데이터",
    status: "AVAILABLE", fetchedAt,
  }));
}
