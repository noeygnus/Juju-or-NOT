# PLAN — 주식 종목 목록 및 차트 구현 (S15P21A401-154)

## 상태
```
implementation: complete (범위 확장됨 — 아래 "범위 확장" 참고)
verification: passed (pnpm check 통과)
commit: pending
next_task: 사용자 지정
```

## 범위 확장 (2026-09-09, Figma "주식 목록(전체종목,매수)" 참고 이미지 비교 후)
사용자가 레퍼런스 이미지와 비교 요청 → 원래 "이번 Task에서 하지 않을 일"에 있던 매수/매도 폼, 검색/정렬/페이지네이션까지 전부 이 Task 안에서 함께 구현하기로 함. 상세 내용은 `../PROGRESS.md`의 "종목 목록 및 차트" 항목 참고.

## 목표
`/stock/list`(종목 전체 목록)와 `/stock/list/:code`(목록 + 선택한 종목의 상세정보 + 차트, 한 페이지)를 구현한다.
**매수/매도는 이번 Task 범위 아님** (Jira `#154` 제목이 "목록 및 차트"만 명시, 매수매도는 별도 Story #113/#114로 이후 진행).

## 배경 / 참고
- Jira `S15P21A401-154`: "[FE] 주식 종목 목록 및 차트 구현", 설명 없음, Epic 투자(#12), Highest 우선순위, 2026-09-09 생성, 진행중
- 지금 `/stock/list`는 placeholder (`code` param만 보여줌)
- `api/stockRanking.ts`에 이미 종목 mock 데이터(5개) + 정렬 로직 있음 — 중복 방지 위해 공용 데이터 소스로 추출해서 재사용
- 백엔드에 여전히 Stock 상세/차트 API 없음(엔티티만 존재, DailyPrice: open/high/low/close/volume) → 더미로 진행하되 DailyPrice 필드 구조와 비슷하게 mock 설계
- 차트 라이브러리 `lightweight-charts`(사전 승인됨) 이번에 설치

## 수정/생성 파일
| 파일 | 작업 | 이유 |
|---|---|---|
| `src/features/stock/api/mockStocks.ts` | 신규 | 종목 mock 데이터(코드/이름/가격/등락률/거래량) 단일 소스로 추출 |
| `src/features/stock/api/stockRanking.ts` | 수정 | `mockStocks.ts`의 데이터를 가져다 쓰도록 리팩터 (동작 동일, 중복 제거) |
| `src/features/stock/api/stockDetail.ts` | 신규 | `getStockDetail(code)`(상세), `getStockChart(code)`(OHLC mock, 최근 30일치, code로 시드 고정해서 새로고침해도 값 동일) |
| `src/features/stock/components/StockListTable.tsx` (+`.css`) | 신규 | 종목 전체 목록 테이블, 행 클릭 시 `/stock/list/:code`로 이동 (Link) |
| `src/features/stock/components/StockDetailPanel.tsx` (+`.css`) | 신규 | 종목명/코드/현재가/등락률 + `lightweight-charts` 캔들스틱 차트. `code` 없을 때는 렌더 안 함 |
| `src/features/stock/pages/StockListPage.tsx` | 수정 | 목록(좌) + 상세패널(우, `code` 있을 때만) 2열 레이아웃으로 교체 |
| `package.json`, `pnpm-lock.yaml` | 수정 | `lightweight-charts` 설치 |

## 구현 순서
1. `pnpm add lightweight-charts`
2. `api/mockStocks.ts` 추출 → `stockRanking.ts` 리팩터 (기존 Top5 미리보기 동작 그대로인지 확인)
3. `api/stockDetail.ts` — 상세 조회 + OHLC mock 생성 (code 기반 시드)
4. `StockListTable` 컴포넌트
5. `StockDetailPanel` 컴포넌트 (lightweight-charts 캔들스틱)
6. `StockListPage` 레이아웃 조합
7. `pnpm check` + dev 서버로 `/stock/list`, `/stock/list/AT` 등 확인

## 테스트 방법
- `pnpm check` 통과
- `/stock/list` — 종목 목록 표시, 행 클릭 시 URL이 `/stock/list/:code`로 바뀌고 상세+차트 패널이 뜨는지
- `/stock`(메인)의 "실시간 주목 종목" 미리보기 링크 클릭 시에도 정상 진입하는지 (기존 기능 회귀 없음)
- 존재하지 않는 code로 직접 접속 시 깨지지 않는지 (빈 상태 처리)

## 예상 리스크
- `lightweight-charts` 최초 설치라 타입/번들 이슈 있을 수 있음 → 설치 직후 `pnpm check` 먼저 확인
- 차트 데이터가 매번 랜덤이면 새로고침마다 값이 바뀌어 이상해 보임 → code 기반 시드로 고정

## 이번 Task에서 하지 않을 일
- 매수/매도 폼 (Story #113/#114, 다음 Task)
- 실 API 연동 (백엔드에 해당 엔드포인트 없음)
- 종목 검색/필터링 (목록 개수가 적어 이번엔 생략)
