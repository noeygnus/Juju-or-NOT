# Google Analytics 4 측정 기준

운영 빌드에서만 측정 ID `G-EF9QEN23GK`로 이벤트를 전송한다. 환경별로 다른 스트림을 사용할 때는 빌드 환경변수 `VITE_GA_MEASUREMENT_ID`를 지정한다.

## GA4에서 먼저 설정할 항목

이 프로젝트는 React Router 경로를 코드에서 직접 `page_view`로 전송한다. 중복 집계를 막으려면 **관리 → 데이터 스트림 → 주주 될래말래 → 향상된 측정의 설정(톱니바퀴) → 페이지 조회 → 고급 설정 표시**에서 **브라우저 방문 기록 이벤트를 기반으로 한 페이지 변경사항**을 끈다.

## 자동 수집 및 페이지 측정

- GA4 기본 수집: 사용자, 신규/재방문 사용자, 세션, 참여 시간, 재방문율
- `page_view`: React Router 경로가 바뀔 때 전송
- OAuth 콜백의 인증 코드와 검색어 원문은 전송하지 않는다.
- 페이지 이동 흐름은 GA4 탐색의 경로 탐색에서 `page_view` 순서로 확인한다.

## 맞춤 이벤트

| 이벤트 | 측정 시점 | 주요 매개변수 |
| --- | --- | --- |
| `game_start` | 카테고리 선택 후 게임 시작 | `game_category` |
| `game_quiz_answer` | 각 문제 답변 제출 | `game_category`, `question_number`, `is_correct`, `response_time_seconds` |
| `game_item_collect` | 코인 또는 돈주머니 획득 | `game_category`, `item_type`, `item_value` |
| `game_obstacle_collision` | 새 장애물 충돌 | `game_category`, `obstacle_type` |
| `game_complete` | 결과 화면 진입 | `game_category`, `duration_seconds`, 정답·수집·충돌 횟수, `reward_value` |
| `stock_search` | 종목 검색 입력 후 0.5초 | `result_count` |
| `stock_detail_view` | 종목 상세 조회 성공 | `stock_id`, `stock_name` |
| `investment_click` | 매수·매도 버튼 클릭 | 종목, `side`, `quantity`, `valid_quantity` |
| `investment_order_submitted` | 주문 API 접수 성공 | 종목, `side`, `quantity`, `value`, `currency` |
| `investment_completed` | 웹소켓 체결 완료 수신 | 종목, `side`, `quantity`, `value`, `currency` |
| `investment_rejected` | 웹소켓 주문 거부 수신 | 종목, `side`, `reason` |
| `news_issue_click` | 뉴스 이슈 카드 클릭 | `issue_id`, `issue_rank`, `category` |
| `news_detail_view` | 뉴스 상세 조회 성공 | `issue_id` |
| `news_article_click` | 기사 원문 링크 클릭 | `issue_id`, `article_rank`, `publisher` |
| `portfolio_view` | 내 자산 화면 진입 | 없음 |

## GA4 맞춤 정의

맞춤 매개변수를 보고서와 탐색에서 사용하려면 **관리 → 데이터 표시 → 맞춤 정의**에서 등록한다.

- 이벤트 범위 측정기준: `game_category`, `is_correct`, `item_type`, `obstacle_type`, `stock_id`, `stock_name`, `side`, `valid_quantity`, `reason`, `issue_id`, `category`, `publisher`
- 맞춤 측정항목: `response_time_seconds`, `duration_seconds`, `correct_count`, `question_count`, `coin_collect_count`, `bag_collect_count`, `obstacle_collision_count`, `reward_value`, `result_count`, `quantity`

상세 조회에서 매수 완료까지의 이탈은 **탐색 → 유입경로 탐색**에서 `stock_detail_view` → `investment_click` → `investment_completed` 순서로 구성한다. 게임 이용 여부에 따른 투자 행동은 `game_start` 발생 사용자 세그먼트와 미발생 사용자 세그먼트를 만든 뒤 `investment_completed` 이벤트 수를 비교한다.

현재 관심종목 등록 기능은 구현되어 있지 않아 관련 이벤트도 없다. 기능 추가 시 실제 등록 API가 성공한 뒤 `watchlist_add` 이벤트를 전송한다.
