# 주주될래말래

경제를 처음 접하는 사용자도 게임과 모의투자를 통해 시장의 흐름을 자연스럽게 익힐 수 있는 방법이 있으면 좋을 것 같다는 생각에서 시작된 프로젝트입니다.

경제 퀴즈를 풀어 투자금을 모으고, 뉴스와 종목 정보를 살펴본 뒤 가상 자산을 운용합니다. 매일의 수익률과 랭킹을 보며 내 투자 판단을 돌아볼 수 있습니다.

## 주요 기능

- **경제 퀴즈 게임**: Phaser 기반 미니게임으로 문제를 풀고 보상을 획득합니다. 오답은 오답노트에서 다시 확인할 수 있습니다.
- **모의투자**: 국내 주식·ETF의 시세를 바탕으로 시장가/지정가 주문을 처리하고, 보유 종목과 거래 내역을 확인합니다.
- **실시간 화면 갱신**: 시세, 주문 체결 결과, 자산·랭킹 변동을 WebSocket으로 전달합니다.
- **뉴스와 AI 도우미**: 시장 이슈를 요약해 제공하고, 종목·시장 관련 질문에 답하는 챗봇을 제공합니다.
- **자산·랭킹**: 수익률 캘린더, 보유 자산, 투자 랭킹과 추이를 확인합니다.
- **소셜 로그인**: Google, SSAFY OAuth 로그인을 지원합니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| Frontend | React 19, TypeScript, Vite, Phaser, TanStack Query, STOMP |
| Backend | Spring Boot 4, Java 21, Spring Data JPA, Spring Security, WebSocket |
| Data / Messaging | PostgreSQL, Redis, Apache Kafka, Flyway |
| AI | FastAPI, Sentence Transformers, GMS(OpenAI 호환 API) |
| Infra | Docker Compose, Jenkins, Nginx, Prometheus, Grafana |

## 실행 방법 및 순서

인프라부터 실행합니다. `infra/.env`에 `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_PASSWORD`를 설정해야 합니다.

```bash
cd infra
docker compose up -d postgres redis kafka
```
아래 서비스는 각각 별도 터미널에서 실행합니다.

```bash
# backend
cd backend
./gradlew bootRun

# frontend
cd frontend
pnpm install
pnpm dev-nolog

# ai
cd ai
uv sync
uv run uvicorn app.main:app --reload --port 8000
```

## 화면 미리보기

| 홈 | 자산 |
| --- | --- |
| ![홈 화면](frontend/src/features/assets/components/home.jpg) | ![자산 화면](frontend/src/features/assets/components/assets.jpg) |

| 뉴스 브리핑 | AI 챗봇 |
| --- | --- |
| ![뉴스 브리핑 화면](frontend/src/features/assets/components/briefing.jpg) | ![AI 챗봇 화면](frontend/src/features/assets/components/chat.jpg) |

| 서비스 화면 1 | 서비스 화면 2 |
| --- | --- |
| ![서비스 화면 1](frontend/src/features/assets/components/image%2029.png) | ![서비스 화면 2](frontend/src/features/assets/components/image%2039.png) |
