# 주주될래말래

경제를 처음 접하는 사용자도 게임과 모의투자를 통해 시장의 흐름을 자연스럽게 익힐 수 있도록 만든 웹 서비스입니다.

경제 퀴즈를 풀어 투자금을 모으고, 뉴스와 종목 정보를 살펴본 뒤 가상 자산을 운용합니다. 매일의 수익률과 랭킹을 보며 내 투자 판단을 돌아볼 수 있습니다.

## 주요 기능

- **경제 퀴즈 게임**: Phaser 기반 미니게임으로 문제를 풀고 보상을 획득합니다. 오답은 오답노트에서 다시 확인할 수 있습니다.
- **모의투자**: 국내 주식·ETF의 시세를 바탕으로 시장가/지정가 주문을 처리하고, 보유 종목과 거래 내역을 확인합니다.
- **실시간 화면 갱신**: 시세, 주문 체결 결과, 자산·랭킹 변동을 WebSocket으로 전달합니다.
- **뉴스와 AI 도우미**: 시장 이슈를 요약해 제공하고, 종목·시장 관련 질문에 답하는 챗봇을 제공합니다.
- **자산·랭킹**: 수익률 캘린더, 보유 자산, 투자 랭킹과 추이를 확인합니다.
- **소셜 로그인**: Google, SSAFY OAuth 로그인을 지원합니다.

## 구성

```text
frontend/  React · TypeScript · Vite · Phaser
backend/   Spring Boot · Java 21 · PostgreSQL · Redis · Kafka
ai/        FastAPI · Python · RAG/LLM
infra/     Docker Compose · Prometheus · Grafana
```

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| Frontend | React 19, TypeScript, Vite, Phaser, TanStack Query, STOMP |
| Backend | Spring Boot 4, Java 21, Spring Data JPA, Spring Security, WebSocket |
| Data / Messaging | PostgreSQL, Redis, Apache Kafka, Flyway |
| AI | FastAPI, Sentence Transformers, GMS(OpenAI 호환 API) |
| Infra | Docker Compose, Jenkins, Nginx, Prometheus, Grafana |

## 로컬 실행

Java 21, Node.js 22, pnpm, Python 3.14, uv, Docker가 필요합니다. 먼저 `infra/.env`에 `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_PASSWORD`를 설정한 뒤 의존 서비스를 실행합니다.

```bash
cd infra
docker compose up -d postgres redis kafka
```

### Backend

DB, Redis, Kafka와 OAuth/JWT·공공데이터 API 환경 변수를 설정한 뒤 실행합니다. 상세 변수는 [빌드·배포 문서](exec/1_빌드_배포_문서.md)를 참고합니다.

```bash
cd backend
./gradlew bootRun
```

Windows에서는 `./gradlew` 대신 `gradlew.bat bootRun`을 사용합니다.

### Frontend

```bash
cd frontend
pnpm install
pnpm dev-nolog
```

`frontend/.env.example`을 `.env`로 복사해 API, WebSocket, OAuth 값을 설정할 수 있습니다. 별도 설정이 없으면 개발 서버가 `/api`, `/ws` 요청을 로컬 백엔드로 프록시합니다.

### AI 서버

```bash
cd ai
uv sync
uv run uvicorn app.main:app --reload --port 8000
```

AI 서버는 `GMS_KEY`가 필요합니다. 외부 연동 정보는 [외부 서비스 문서](exec/2_외부_서비스_정리.md)에 정리했습니다.

## 배포

프로젝트 진행 당시 AWS EC2 한 대에서 운영했습니다.

- Jenkins가 `master` 브랜치 기준으로 테스트와 배포를 수행했습니다.
- 백엔드는 Docker로 빌드한 뒤 8081·8083 포트를 번갈아 사용하는 Blue-Green 방식으로 배포했습니다. Nginx가 `/api`, `/ws` 요청을 정상 컨테이너로 프록시합니다.
- 프런트엔드는 빌드 결과물(`dist`)을 EC2의 Nginx 정적 파일 경로에 릴리스 단위로 배치하고, `current` 심볼릭 링크를 교체했습니다.
- Prometheus와 Grafana로 백엔드, 주문, 랭킹 지표를 모니터링했습니다.

현재는 프로젝트 종료에 따라 EC2 서버를 내려둔 상태라 운영 URL은 접속할 수 없습니다. 위 로컬 실행 방법으로 재현할 수 있습니다.

## 서비스 흐름

```text
경제 퀴즈 → 보상 획득 → 뉴스·종목 탐색 → 모의투자 → 자산·랭킹 확인
```
