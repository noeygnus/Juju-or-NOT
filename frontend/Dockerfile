# ---- 1) builder: node 환경에서 pnpm 으로 빌드 -------------------------------
FROM node:22-alpine AS builder

WORKDIR /app

# package.json 에 명시된 버전과 동일한 pnpm 사용 (재현성)
RUN corepack enable && corepack prepare pnpm@12.3.4 --activate

# 의존성 설치 레이어를 먼저 만들어 캐시 활용
# (lock/manifest 가 안 바뀌면 install 단계는 캐시 재사용)
COPY pnpm-lock.yaml package.json pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile

# 나머지 소스 복사
# (이때 CI 가 만들어 둔 .env.production 도 함께 복사되어 Vite 가 자동 로드한다)
COPY . .

# 운영 빌드. `build` 대신 `build-nolog` 를 쓰는 이유:
#   - build 스크립트는 log.js 로 외부(gryzor.co) 텔레메트리를 보내고 `&` 로
#     백그라운드 실행하여 컨테이너 빌드에 부적합하다.
#   - build-nolog 는 순수하게 `vite build --config vite/config.prod.mjs` 만 실행.
RUN pnpm build-nolog

# ---- 2) artifact: dist 만 담은 최소 스테이지 -------------------------------
# --output type=local 로 이 스테이지의 파일시스템을 호스트로 그대로 내보낸다.
FROM scratch AS artifact
COPY --from=builder /app/dist /dist
