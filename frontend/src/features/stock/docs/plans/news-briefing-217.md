# Plan — 뉴스 이슈 목록/검색/카테고리 필터 + N번째 장 브리핑 + 이슈 상세 (S15P21A401-217)

브랜치: `feature/front/S15P21A401-217-news-briefing`
Jira: `S15P21A401-217` "[FE] 뉴스 이슈 목록/검색/카테고리 필터 + N번째 장 브리핑 + 이슈 상세 구현", Story #119/#120/#122/#123 커버

참고: 사용자 제공 레퍼런스 이미지(`9fdcb4fc-...png`) + Notion "AI 상세페이지용 JSON Schema" 문서 기준. 기존에 짜뒀던 `news-list-detail-119.md`(단순 기사 목록/상세 REST 명세 기준 Plan)는 이 Task로 대체 — 실제 지향하는 화면이 "개별 기사 목록"이 아니라 "게임 장(세션)별 AI 종합 이슈 브리핑"이라는 게 레퍼런스로 확인됨.

## 목표
`/news` placeholder를 교체. 게임 하루(9시간=09:00~18:00)를 36개 "장"으로 나누고, 사용자가 원하는 장을 골라 그 시점까지의 AI 이슈 브리핑(카테고리 필터·검색 가능)을 보고, 이슈 클릭 시 상세(요약/섹션/키워드/출처기사)를 확인.

## 배경 조사
- 게임 세션 모델: 09:00~18:00(9시간) ÷ 36장 = 15분/장. 현재 실제 시각 기준으로 "지금이 몇 번째 장인지" 계산 필요. **기존 `stock/api/marketStatus.ts`(mock)는 09:00~15:30 기준이라 이 36장(09:00~18:00) 모델과 다름** — 그 파일을 고치면 다른 화면(주식 메인 등) 영향 범위가 커지므로 이번엔 건드리지 않고, `news/api/gameSession.ts`를 뉴스 전용으로 새로 만들어 이 화면 안에서만 09:00~18:00/36장 기준을 쓴다. 백엔드 실제 `GameClock`(09:00~18:00)과는 오히려 이쪽이 일치함 — 추후 `marketStatus.ts` 쪽을 고칠 때 참고할 만한 불일치로 기록
- 이슈 상세 구조는 Notion JSON Schema 문서 기준: `title`, `keywords`, `summary_points`(요약 불릿), `sections`(제목+내용 여러 블록), `articles`(출처기사: 언론사/게시일/원문제목/원문URL 여러 개). 이 상세 API 자체는 백엔드에 아직 없음(문서가 향후 AI 파이프라인 설계 초안)
- 카테고리: 레퍼런스 이미지 기준 전체/국내/해외/산업/경제/정책 6개 탭 (JSON Schema 문서의 MARKET/INDUSTRY/COMPANY 3분류보다 화면 레퍼런스가 더 최신/구체적이라 이미지 기준을 따름)
- 북마크(⭐ 아이콘, "북마크한 이슈 보기" 섹션)는 레퍼런스에 있지만 **이번 Task 범위 아님** — 별도 Task(`#217` 다음)로 분리, 이번엔 이슈 카드에 북마크 아이콘/섹션 자체를 넣지 않음(반쯤 만들다 만 UI 방지)
- "다른 장 보기" 캘린더형 버튼은 기능상 오른쪽 36장 그리드와 동일한 걸 여는 것으로 보여서, 별도 모달 없이 그리드로 스크롤/포커스 이동시키는 걸로 단순화

## 수정/신규 파일
- `news/api/gameSession.ts` 신규 — `getCurrentSessionInfo()`: 현재 시각 기준 `{sessionNo(1~36), gameDate, sessionOpenMs, sessionCloseMs, isMarketOpen}` mock 반환. 컴포넌트가 직접 `new Date()`로 계산하지 않고 이 함수를 통해서만 시각 정보를 얻게 해서, 나중에 실 API로 교체할 때 이 파일만 바꾸면 되게 함(CLAUDE.md 도메인 원칙과 동일)
- `news/api/newsBriefing.ts` 신규 — 세션(장)별 mock 이슈 데이터 생성(36장 각각 다른 이슈 세트, 카테고리 고르게 분포). `getSessionBriefing(sessionNo, {category, keyword})`: 해당 장의 이슈 목록(필터 적용) 반환. `getIssueDetail(issueId)`: 이슈 상세(요약/섹션/키워드/출처기사) 반환
- `news/components/NewsSessionBar.tsx`(+`.css`) 신규 — 상단 날짜/장중 배지 + "36개 장 중 현재 N번째 장" 텍스트(그리드 자체는 별도 컴포넌트로 오른쪽에 위치하므로 여기선 요약 텍스트+개장/마감 라벨만)
- `news/components/SessionPicker.tsx`(+`.css`) 신규 — 1~36 그리드 버튼, 현재 장 강조, 클릭 시 선택 장 변경. 마스코트/캐치프레이즈는 정적 텍스트로 간단히 포함
- `news/components/NewsIssueList.tsx`(+`.css`) 신규 — 검색창 + 카테고리 탭(전체/국내/해외/산업/경제/정책) + 이슈 카드 목록(썸네일/이슈번호/헤드라인/해시태그), 카드 클릭 시 `/news/:issueId` 이동
- `news/NewsPage.tsx` 교체, `NewsPage.css` 신규 — `StockBanner` 재사용(레퍼런스 이미지 문구로 커스텀) + `NewsSessionBar` + 2열(왼쪽 `NewsIssueList`, 오른쪽 `SessionPicker`). 선택된 `sessionNo` state를 페이지에서 관리(기본값 = 현재 장), 장 변경 시 `NewsIssueList`가 그 장 기준으로 재조회
- `news/NewsDetailPage.tsx`(+`.css`) 신규 — 이슈 상세: 제목, 요약(불릿), 섹션별 제목+내용, 오늘의 키워드, 출처 기사 목록(원문 링크는 새 탭)
- `app/App.tsx` — 라우트 `/news/:issueId` 추가 (**공용 파일, 승인 필요**)

## 이유
- 레퍼런스 이미지가 실제 지향 디자인이라 이걸 기준으로 다시 설계하는 게 맞음(이전 REST API 명세는 더 단순한 초기 버전으로 보임)
- 세션(장) 시간 계산을 `news/` 전용 파일로 분리한 이유: 기존 `marketStatus.ts`를 고치면 이미 완성된 `/stock` 메인 화면에 영향을 줄 수 있어 이번 Task 범위를 벗어남

## 안 할 일
- 북마크 기능/섹션 — 다음 Task로 분리
- 종목 연계 뉴스(`#121`) — 별도 Task
- 실 API 연동 — 백엔드 뉴스/AI 도메인 자체가 없음
- "다른 장 보기" 전용 모달/캘린더 UI — 36장 그리드로 대체
- `stock/api/marketStatus.ts`를 09:00~18:00/36장 기준으로 고치는 것 — 범위 밖(발견한 불일치만 기록)

## 테스트 방법
- `pnpm check` 통과
- `/news` 수동 확인: 장 선택(그리드 클릭 시 이슈 목록 갱신), 카테고리 필터, 검색(있음/없음), 이슈 클릭 → 상세 이동, 상세에서 뒤로가기/원문 링크
- 회귀: 다른 화면 네비게이션 정상 동작

## 상태
```
implementation: complete
verification: passed
commit: pending
next_task: 북마크 기능 (별도 Task)
```

`pnpm lint`/`pnpm typecheck`/`pnpm build-nolog` 모두 통과(typecheck의 `GameScene.ts` 에러 4건은 무관한 기존 실패). 사용자가 브라우저에서 장 선택/카테고리 필터/검색/상세 이동/상세→종목목록 이동까지 직접 확인 완료.

### 구현 중 변경된 부분 (Plan 대비)
- 카테고리를 이미지 레퍼런스의 6개(전체/국내/해외/산업/경제/정책) 대신, 최종적으로 3개(시장/산업/기업, Notion JSON Schema 문서 기준)로 확정
- 이슈 상세 하단에 "챗봇에 물어보러 가기"(UI만, Phase6 전까지 비활성)·"주식하러 가기"(`/stock/list`로 이동) 버튼 2개 추가
- 이슈 카드 썸네일을 56px→96px로 확대 (실제 이미지 자산이 나중에 들어갈 걸 고려, `<img>` 스타일도 미리 준비)
