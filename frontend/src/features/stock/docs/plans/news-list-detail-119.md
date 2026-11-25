# Plan — 뉴스 목록/상세 (S15P21A401-119, -120)

브랜치: `feature/front/S15P21A401-119-news-list-detail` (PHASE.md에 기존 지정된 브랜치명)
Jira: `S15P21A401-119` "현재 시장 시점까지의 뉴스를 조회할 수 있다", `S15P21A401-120` "뉴스 상세 내용을 확인할 수 있다"

참고: 백엔드 뉴스 도메인은 아직 없음(Notion API 명세서의 `/api/v1/news` 상태가 "시작 전"). Notion에서 목록 API 명세는 상세히 찾았지만("뉴스 목록 조회" 문서), 상세 API 문서는 빈 페이지라 상세 응답 모양은 목록 필드를 확장해서 합리적으로 추정.

## 목표
`/news` placeholder를 실제 화면으로 교체: 오늘의 뉴스 + 조회수 높은 뉴스 2열 목록 + 검색, 클릭 시 상세 페이지(`/news/:newsId`)로 이동.

## 배경 조사 (Notion API 명세 기준, mock 설계에 반영)
- `GET /api/v1/news?type=TODAY|POPULAR&keyword=&page=&size=` — 응답 필드: `newsId, thumbnailUrl, title, publisher, publishedAt, viewCount, bodySnippet` + 페이지 정보(`page,size,totalPages,totalElements`)
- `type=TODAY`: 현재 게임 날짜 뉴스, `published_at <= 현재 게임 시각`만, 최신순
- `type=POPULAR`: 현재 게임 시점까지 공개된 뉴스 중 조회수 높은 순
- `keyword`: 검색(제목/본문 등), 최신순
- 미래 시점 뉴스는 노출 안 함(화면별 예외 UX 문서 #14 "미래 시점 뉴스 → 사용자에게 노출하지 않음")
- 메인 화면 미리보기도 같은 API를 `type=TODAY&size=5`로 재사용(별도 API 없음) — 단, 이번 스코프는 `/news` 페이지만이고 `/stock` 메인에 뉴스 미리보기 위젯을 추가하는 건 범위 밖(이미 `stock-main-ui-151` 완료돼 있고, PHASE.md엔 뉴스 미리보기가 없음 — 필요하면 별도 결정)
- 상세 API 명세가 없어서, 상세 응답은 목록 필드 + `body`(본문 전체)로 추정해서 mock 설계. 실 API 연동 시 이 부분 재확인 필요
- 프로젝트에 이미 있는 "서버가 현재 시각을 알려주는" 패턴(`stock/hooks/useMarketStatus.ts`)을 재사용해 "현재 게임 시각" 기준으로 미래 뉴스를 mock에서도 걸러냄(클라이언트가 독자적으로 시간 계산 안 함 원칙 유지)

## 수정/신규 파일
- `news/api/news.ts` 신규 — mock 뉴스 20~30건 생성(다양한 시각에 걸쳐 분포, 일부는 "미래" 시각으로 만들어 필터링 확인용). `getNews({type, keyword, page, size})` — `useMarketStatus`의 현재 시각 기준으로 `publishedAt <= now` 필터링 후 정렬(TODAY=최신순, POPULAR=조회수순, keyword=검색+최신순)
- `news/api/newsDetail.ts` 신규 — `getNewsDetail(newsId)`, mock 목록 데이터에 `body`(긴 본문 텍스트) 추가해서 반환
- `news/components/NewsSearch.tsx`(+`.css`) 신규 — 검색창. 입력 시 `keyword` 검색 결과를 표시(2열 대신 전체 폭 단일 목록으로 전환)
- `news/components/NewsList.tsx`(+`.css`) 신규 — 뉴스 카드 목록(썸네일/제목/언론사/게시시각/조회수/요약), "오늘의 뉴스"/"조회수 높은 뉴스"/"검색 결과" 공용으로 재사용
- `news/NewsPage.tsx` 교체, `NewsPage.css` 신규 — `StockBanner`+`MarketStatusMini` 재사용 → 검색창 → 2열(오늘의 뉴스 | 조회수 높은 뉴스), 검색 중엔 전체 폭 검색 결과로 대체
- `news/NewsDetailPage.tsx`(+`.css`) 신규 — 상세 화면(제목/언론사/게시시각/조회수/본문), 목록으로 돌아가기
- `app/App.tsx` — 라우트 `/news/:newsId` 추가 (**공용 파일, 승인 필요**)

## 이유
- 오늘 이미 stock/ranking API 연동에 시간을 많이 써서, 뉴스는 백엔드가 아예 없는 도메인이라 이번엔 mock으로 화면만 채워 P2 진행률을 확보
- "현재 게임 시각 기준 미래 뉴스 숨김"은 이 서비스의 핵심 컨셉(압축 거래일)과 직결된 요구사항이라, mock 단계에서도 이 필터링 로직 자체는 실제로 동작하게 구현(단순 정적 목록이 아니라)

## 안 할 일
- 종목 연계 뉴스(`#121`, 종목 상세에 임베드) — 별도 Task
- 모닝/오후 브리핑(`#122`,`#123`) — 별도 Task
- 실 API 연동 — 백엔드 도메인 자체가 없음
- `/stock` 메인에 뉴스 미리보기 위젯 추가 — 이번 스코프 아님(필요하면 별도 논의)

## 테스트 방법
- `pnpm check` 통과
- `/news` 수동 확인: 오늘의 뉴스/조회수 높은 뉴스 목록, 검색(있음/없음), 클릭 시 상세 이동, 미래 시각 뉴스가 목록에 안 보이는지
- 회귀: 다른 화면 네비게이션 정상 동작

## 상태
```
implementation: not-started
verification: not-run
commit: n/a
next_task: -
```
