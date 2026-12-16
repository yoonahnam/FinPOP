// 실행: node supabase/functions/finpop-news/handler.test.mjs  (외부 API는 가짜 응답으로 대체)
import { createHandler, isEconomicArticle } from "./handler.mjs";
import assert from "node:assert";
const B="https://x.supabase.co/functions/v1/finpop-news";
const get=async(h,p)=>{const r=await h(new Request(B+p));return [r.status,await r.json()];};
// sample mode
let h=createHandler({env:{}});
let [s,b]=await get(h,"/v1/news?category=STOCK&size=2");
assert.equal(s,200); assert.equal(b.data.isSample,true); assert.equal(b.data.items.length,2); assert.equal(b.data.hasNext,true);
[s,b]=await get(h,"/v1/news?size=99"); assert.equal(s,400); assert.equal(b.error.code,"INVALID_SEARCH");
[s,b]=await get(h,"/v1/market-indicators"); assert.equal(b.data.items.length,5);
[s,b]=await get(h,"/v1/market-indicators?symbols=BTC"); assert.equal(s,400);
// live mode with mocks
const calls=[];
const fetcher=async(u,o)=>{u=String(u);calls.push(u);
 if(u.includes("naverapihub")) return Response.json({total:250,items:[{title:"<b>코스피</b> &quot;상승&quot;",description:"설명 &amp; 내용",originallink:"https://www.hankyung.com/a/1",link:"https://n.news.naver.com/1",pubDate:"Tue, 15 Dec 2026 10:00:00 +0900"}]});
 if(u.includes("getStockMarketIndex")) return Response.json({response:{body:{items:{item:[{basDt:"20261211",clpr:"2,480.1",vs:"-5",fltRt:"-0.2"},{basDt:"20261214",clpr:"2500.5",vs:"20.4",fltRt:"0.82"}]}}}});
 if(u.includes("koreaexim")){ const d=new URL(u).searchParams.get("searchdate");
   if(d==="20261216") return Response.json([]);
   if(d==="20261215") return Response.json([{result:1,cur_unit:"USD",deal_bas_r:"1,400.5"},{result:1,cur_unit:"JPY(100)",deal_bas_r:"930"}]);
   return Response.json([{result:1,cur_unit:"USD",deal_bas_r:"1,390.0"},{result:1,cur_unit:"JPY(100)",deal_bas_r:"935"}]);}
 return new Response("no",{status:500});};
h=createHandler({env:{NAVER_CLIENT_ID:"i",NAVER_CLIENT_SECRET:"s",DATA_GO_KR_SERVICE_KEY:"k",KOREAEXIM_API_KEY:"f"},fetcher,now:()=>new Date("2026-12-16T01:00:00Z")});
[s,b]=await get(h,"/v1/news?q=코스피&page=1&size=10");
assert.equal(s,200); const it=b.data.items[0];
assert.equal(it.title,'코스피 "상승"'); assert.equal(it.description,"설명 & 내용"); assert.equal(it.sourceName,"hankyung.com");
assert.equal(it.publishedAt,"2026-12-15T01:00:00.000Z"); assert.equal(b.data.hasNext,true); assert.equal(b.data.isSample,false);
[s,b]=await get(h,"/v1/market-indicators");
const m=Object.fromEntries(b.data.items.map(i=>[i.symbol,i]));
assert.equal(m.KOSPI.value,2500.5); assert.equal(m.KOSPI.baseDate,"2026-12-14");
assert.equal(m.USD_KRW.value,1400.5); assert.equal(m.USD_KRW.change,10.5); assert.equal(m.USD_KRW.baseDate,"2026-12-15");
assert.equal(m.EUR_KRW.status,"UNAVAILABLE"); assert.equal(m.JPY_KRW.change,-5);
// caching: second call no new fetch
const n=calls.length; await get(h,"/v1/market-indicators"); assert.equal(calls.length,n);
// upstream failure
h=createHandler({env:{NAVER_CLIENT_ID:"i",NAVER_CLIENT_SECRET:"s"},fetcher:async()=>new Response("x",{status:500})});
[s,b]=await get(h,"/v1/news"); assert.equal(s,503); assert.equal(b.error.code,"NEWS_UPSTREAM_UNAVAILABLE");
[s,b]=await get(h,"/v1/nope"); assert.equal(s,404);
// 환율 8일치는 병렬 조회, 느린 공급원은 제한 시간 안에 "조회 불가"로 처리
let inflight=0,maxInflight=0;
const slow=async(u)=>{u=String(u);inflight++;maxInflight=Math.max(maxInflight,inflight);
 await new Promise(r=>setTimeout(r,u.includes("koreaexim")?300:20));inflight--;
 if(u.includes("koreaexim")) return Response.json([]);
 return Response.json({response:{body:{items:{item:[{basDt:"20261214",clpr:"2500",vs:"1",fltRt:"0.04"}]}}}});};
h=createHandler({env:{DATA_GO_KR_SERVICE_KEY:"k",KOREAEXIM_API_KEY:"f"},fetcher:slow,deadlineMs:150});
const t0=Date.now();[s,b]=await get(h,"/v1/market-indicators");const took=Date.now()-t0;
const mm=Object.fromEntries(b.data.items.map(i=>[i.symbol,i]));
assert.equal(mm.KOSPI.status,"AVAILABLE"); assert.equal(mm.USD_KRW.status,"UNAVAILABLE");
assert.ok(took<280,"deadline respected: "+took); assert.ok(maxInflight>=8,"parallel: "+maxInflight);
// 경제 기사 필터 (실제 화면에서 섞여 나온 사례)
const no=[["양나래 \"이혼 사유 1위, 불륜서 돈 문제로\"…투자 빚 갈등","경제적 갈등으로 혼인이 깨져도"],
 ["'17세 연상 미나' 류필립, 확고한 결혼관…\"가족이 반대하면 부모 끊…","특히 결혼 상대의 경제력이"],
 ["'돌싱앤도슨2' 까망콩 이혼사유 공개","경제적인 문제로 갈등"],
 ["광양시, 봉강 부암지구 전원마을 조성공사 착공","지역경제와 농촌 공동체에 활력"],
 ["[인사] 행정안전부 외","은행감사1국장"],
 ["경기여고 동창회 송년모임","전 하와이대 경제학 교수"],["위안부 피해자 추모",""],["카드뉴스로 보는 오늘",""]];
for(const [ti,d] of no) for(const c of ["ALL","FINANCE","STOCK"]) assert.equal(isEconomicArticle(ti,d,c),false,c+" "+ti);
const yes=[["\"판매세 올리지 말고 백만장자 세금 더 물려야\"",""],["\"美 증시 너머져\" 월가 투자은행 '줄하향 경고'",""],
 ["달러-원, 뉴욕장서 1,350원 초반대 거래",""],["내년 경기 침체 우려 커져",""],["위안화 약세 지속",""]];
for(const [ti,d] of yes) assert.equal(isEconomicArticle(ti,d,"ALL") || isEconomicArticle(ti,d,"STOCK"),true,ti);
for (const ti of ["대구권 고속도로·국도 6개 사업 국가계획 반영…2조2364억 투입","원주~가평 고속도로 국가계획 반영…수도권 동부 연결 길 열린다","미래경제문화포럼 이창용 전 한국은행 총재 특강"])
  for (const c of ["ALL","FINANCE","STOCK","EXCHANGE","LIFE_ECONOMY"]) assert.equal(isEconomicArticle(ti,"경제성과 정책적 필요성",c),false,c+" "+ti);
// 탭별: 제목에 그 탭 단어가 있어야 함
const wol="[하현옥의 시시각각] 어쩌다 모두 '월세' 내는 시대", wolD="주택담보대출로 은행 등 금융회사와 내 집을 함께 소유한 셈";
assert.equal(isEconomicArticle(wol,wolD,"FINANCE"),false); assert.equal(isEconomicArticle(wol,wolD,"LIFE_ECONOMY"),false); // 칼럼 제외
assert.equal(isEconomicArticle("청년층 월세 부담 1년새 12% 늘어","","LIFE_ECONOMY"),true);
for (const c of ["ALL","FINANCE","STOCK","EXCHANGE","LIFE_ECONOMY"]) {
  assert.equal(isEconomicArticle("[천자칼럼] 돌아온 저축의 시대","주식과 부동산 가격이 치솟았다. 동학개미에 이어",c),false,c);
  assert.equal(isEconomicArticle("[사설] 환율 1500원 시대 대비해야","",c),false,c);
}
assert.equal(isEconomicArticle("돌아온 저축의 시대… 예금 잔액 사상 최대","","STOCK"),false);
assert.equal(isEconomicArticle("돌아온 저축의 시대… 예금 잔액 사상 최대","","FINANCE"),true);
assert.equal(isEconomicArticle("뉴욕증시, 반도체 랠리에도 혼조","","STOCK"),true);
assert.equal(isEconomicArticle("뉴욕증시, 반도체 랠리에도 혼조","","EXCHANGE"),false);
assert.equal(isEconomicArticle("달러-원, 뉴욕장서 1,350원 초반대 거래","","EXCHANGE"),true);
assert.equal(isEconomicArticle("한은 세종 이전 추진… 신현송, 반대 입장","","FINANCE"),true);
// 걸러진 기사는 응답에서 빠진다
h=createHandler({env:{NAVER_CLIENT_ID:"i",NAVER_CLIENT_SECRET:"s"},fetcher:async()=>Response.json({total:200,items:[
 {title:"돌싱 배우 결혼 발표",description:"경제적 여유",originallink:"https://a.com/1",pubDate:"Tue, 15 Dec 2026 10:00:00 +0900"},
 {title:"기준금리 동결",description:"",originallink:"https://a.com/2",pubDate:"Tue, 15 Dec 2026 10:00:00 +0900"}]})});
[s,b]=await get(h,"/v1/news"); assert.deepEqual(b.data.items.map(i=>i.title),["기준금리 동결"]); assert.equal(b.data.hasNext,true);
assert.equal(isEconomicArticle("우리은행 금리 인하","대출 금리","FINANCE","","https://osen.co.kr/x"),false);
for (const ti of ["금융감독원, 보험사 검사 착수","4분기 실적 시즌 앞두고 증시 관망","명절 선물세트 물가 들썩","\"판매세 올리지 말고 백만장자 세금 더 물려야\""]) assert.equal(isEconomicArticle(ti,"","ALL"),true,ti);
assert.equal(isEconomicArticle("우리은행 금리 인하","대출 금리","FINANCE","","https://www.hankyung.com/x"),true);
assert.equal(isEconomicArticle("코스피 5000 돌파","", "ALL","코스피"),true); assert.equal(isEconomicArticle("코스피 5000 돌파","", "ALL","환율"),false);
console.log("all ok");
