# Plan — 종목 상세 차트 실시간 시세 틱 반영 (S15P21A401-297)

브랜치: `feature/front/S15P21A401-297-chart-tick-graph`
Jira: `S15P21A401-297` "[FE] 종목 상세 차트에 실시간 시세 틱 반영"

## 목표
백로그("시세 움직임 자연스럽게, 틱 이동이 끊겨 보이는 문제 개선")에 대응. `StockDetailPanel`의 캔들 차트가 15초 폴링으로만 갱신되던 것을, 이미 오고 있는 1초 단위 실시간 시세 틱으로 마지막 봉을 매초 갱신하도록 바꾼다.

## 배경 조사
- `StockDetailPanel.tsx`의 WS 구독(`/topic/stocks/${stockId}/price`, `StockDetailPriceEvent`)은 지금 헤더의 현재가/등락률/고가/저가/거래량만 갱신하고, **차트 데이터(`chartData`)는 건드리지 않음**(`StockDetailPanel.tsx:151-167`)
- 차트는 `CHART_POLL_INTERVAL_MS = 15_000`마다 `getStockChart()`를 다시 불러 `seriesRef.current.setData(...)`로 전체를 갈아끼우는 방식(`StockDetailPanel.tsx:172-184`, `249-260`) — 그래서 최대 15초간 멈춰있다가 툭 튀는 것처럼 보임
- 백엔드는 시세를 **1초마다** 브로드캐스트함(`stock/engine/PriceEngine.java:73`, `@Scheduled(fixedDelay = 1000)`) — 이미 충분히 촘촘한 실시간 데이터가 있는데 차트가 그걸 안 쓰고 있었던 것
- `lightweight-charts`의 `series.update(bar)`는 전체 재그리기 없이 마지막 봉 하나만 갱신하는 전용 API(스트리밍 갱신용) — 이번 수정의 핵심
- `StockChartPoint.time`은 unix seconds(UTCTimestamp), `ChartInterval`은 분 단위(1/3/15/60) 또는 `0`(일봉, `DAY_1`)

## 수정 파일
### `stock/components/StockDetailPanel.tsx`
- `liveBarRef = useRef<StockChartPoint | null>(null)` 신규 — "지금 실시간으로 갱신 중인 마지막 봉"을 들고 있음
- `intervalRef = useRef<ChartInterval>(interval)` 신규 — WS 구독 effect는 `stockId`에만 의존하므로(재구독 방지), 최신 `interval` 값을 stale closure 없이 읽기 위함. `useEffect(() => { intervalRef.current = interval; }, [interval])`로 동기화
- `chartData` 변경 시 `setData()`를 호출하는 기존 effect에서, 그 직후 `liveBarRef.current = chartData.at(-1) ?? null`로 리셋 — 15초 폴링(서버 authoritative 값)이 항상 로컬 실시간 추정치를 덮어써서 드리프트 누적을 막음
- WS 구독 effect(`/topic/stocks/${stockId}/price`) 콜백에 로직 추가(기존 `setDetail` 호출은 그대로 유지):
  - `intervalRef.current === 0`(일봉)이면 스킵 — 일봉은 틱 단위 실시간 갱신 대상 아님(아래 "안 할 일" 참고)
  - `liveBarRef.current`가 없거나 차트가 아직 없으면 스킵
  - 현재 시각을 `interval*60`초 단위로 내림해 "지금 봉의 시작 시각(bucket)"을 계산
  - 마지막 봉과 같은 bucket이면: `high = max(기존 high, 현재가)`, `low = min(기존 low, 현재가)`, `close = 현재가`로 갱신
  - 더 최신 bucket이면(봉 경계를 넘음): 시가=고가=저가=종가=현재가인 새 봉 생성
  - 과거 bucket이면(시계 오차 등 방어): 무시
  - 갱신된 봉을 `liveBarRef.current`에 반영하고 `seriesRef.current.update(...)` 호출

## 이유
- `series.update()`(증분 갱신)와 `series.setData()`(전체 재설정)를 역할 분리한 이유: 매초 오는 틱마다 `setData()`로 전체를 다시 그리면 무겁고 lightweight-charts가 스트리밍용으로 `update()`를 따로 제공하는 이유이기도 함. 15초 폴링은 그대로 남겨서 서버 authoritative 값으로 주기적으로 보정(놓친 틱·재연결 후 드리프트 방지)
- `chartData`(React state)를 매초 갱신하지 않고 `liveBarRef`(ref)로 처리한 이유: 이 컴포넌트 안에서 `chartData`를 읽는 곳은 차트 렌더링 effect 하나뿐이라, 매초 리렌더를 유발할 필요가 없음 — ref로 처리하고 차트에는 `series.update()`로 직접 반영
- 일봉(`interval=0`)은 틱 단위 갱신 대상에서 제외한 이유: 날짜 경계 계산(타임존 등)까지 다뤄야 해서 복잡도가 커지는 데 비해, "실시간으로 끊겨 보인다"는 불만은 분봉(1/3/15/60분) 인트라데이 차트를 보고 있을 때 해당하는 얘기라 일봉까지 다룰 필요가 크지 않다고 판단

## 구현 중 추가된 범위 (사용자 요청, Plan 대비 확장)
- **캔들/영역 차트 타입 토글** 추가(2026-09-17) — `lightweight-charts`가 `CandlestickSeries`와 동일한 방식으로 `LineSeries`/`AreaSeries`도 지원함을 확인. 처음엔 `LineSeries`로 만들었다가 사용자 요청으로 `AreaSeries`(그라데이션 채움, `topColor`/`bottomColor`/`lineColor`)로 교체. 둘 다 항상 생성해서 데이터를 같이 채워두고 `applyOptions({ visible })`로만 토글(차트 재생성 없음). 위에서 구현한 실시간 틱 반영 로직(`liveBarRef`)을 그대로 재사용해 영역 시리즈도 매초 같이 갱신됨. 선 색상은 브랜드 프라이머리(`#2B8CFE`)
- **캔들 호버 툴팁** 추가(2026-09-17, 사용자 제공 참고 스크린샷 기준) — `chart.subscribeCrosshairMove()`로 호버 중인 봉의 시각(요일 포함)/시작/마지막/최고/최저/거래량/등락률을 커스텀 카드로 표시. `chartDataRef`(chartData 미러 ref)와 `liveBarRef`를 같이 조회해 진행 중인 실시간 봉도 커버. 화면 오른쪽 절반에서는 좌우 반전해 잘리지 않게 함. 렌더 중 `containerRef.current` 접근이 React 19 lint 규칙(`react-hooks/refs`)에 걸려서, 폭 값을 크로스헤어 이벤트 핸들러에서 미리 읽어 tooltip state에 포함시키는 방식으로 우회

## 안 할 일
- 일봉(`period="week"`, `interval=0`) 차트의 실시간 틱 반영 — 위 이유로 범위 밖, 15초 폴링만 적용됨(기존과 동일)
- 틱 사이 보간(interpolation)/트랜지션 애니메이션 — 1초 간격이 이미 촘촘해서 `series.update()` 반영만으로 충분히 매끄러울 것으로 예상. 적용 후에도 부족하면 별도 후속 작업으로 검토
- `StockListTable`/`StockRankingPreview` 등 차트가 아닌 다른 실시간 가격 표시 — 이미 WS로 즉시 갱신되고 있어 대상 아님
- 백엔드 변경 — 이미 1초 주기로 필요한 데이터(`currentPrice`)가 오고 있어 프론트 단독으로 가능

## 테스트 방법
- `pnpm check`(lint+typecheck+build) 통과
- 장 운영시간(09:00~18:00 KST)에 `/stock/list/:stockId`에서 1분/3분/15분/60분 각 interval마다: 매초 마지막 봉이 실시간으로 갱신되는지(15초 기다리지 않아도 바로 움직이는지), 봉 경계를 넘을 때 새 봉이 제대로 생기는지
- interval/period 탭 전환 시 정상적으로 새 데이터로 리셋되는지(폴링 결과와 어긋나지 않는지)
- 종목 전환 시(다른 `stockId` 선택) 이전 종목의 실시간 갱신이 새 종목에 안 섞이는지
- 회귀: 기존 15초 폴링 갱신, 확대/이동한 뷰가 폴링 때문에 리셋되지 않는 기존 동작 유지되는지

## 상태
```
implementation: complete
verification: eslint/tsc --noEmit/build-nolog 통과, 장 운영시간 수동 확인 필요
commit: pending
next_task: -
```
