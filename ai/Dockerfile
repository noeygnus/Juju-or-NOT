# syntax=docker/dockerfile:1

# =========================================================
# Stage 1: builder — 의존성 설치 (uv, 프로즌 락)
# =========================================================
FROM ghcr.io/astral-sh/uv:python3.14-bookworm-slim AS builder

# uv 캐시/링크 동작 (컨테이너 빌드에 적합한 copy 모드)
ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy

WORKDIR /app

# 의존성 메타만 먼저 복사 → 레이어 캐시 (앱 코드 변경 시 재설치 방지)
COPY pyproject.toml uv.lock ./

# 앱 자체는 아직 없으므로 의존성만 설치 (--no-install-project)
RUN --mount=type=cache,target=/root/.cache/uv \
    uv sync --frozen --no-install-project --no-dev

# =========================================================
# Stage 2: runtime — venv + 앱 + data + HF 모델 baking
# =========================================================
# builder(uv 이미지)가 bookworm-slim 기반이므로 런타임도 동일 베이스로 맞춰
# 복사한 .venv의 파이썬 인터프리터 경로가 어긋나지 않게 한다
FROM python:3.14-slim-bookworm AS runtime

# 런타임 편의 도구 (헬스체크 curl)
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# HuggingFace 모델 캐시 위치 고정 (빌드 시 baking → 런타임 다운로드 불필요)
ENV HF_HOME=/opt/hf-cache \
    PATH="/app/.venv/bin:$PATH" \
    PYTHONUNBUFFERED=1

WORKDIR /app

# builder에서 설치된 가상환경 복사
COPY --from=builder /app/.venv /app/.venv

# 앱 코드와 데이터 파일 복사 (data/는 소스트리 상대경로로 읽히므로 필수)
COPY app ./app
COPY data ./data
COPY pyproject.toml uv.lock ./

# 임베딩 모델 2개를 빌드 시점에 미리 받아 이미지에 baking
# (bge-m3 ~2GB, MiniLM ~470MB) → 런타임 네트워크 의존/콜드 스타트 완화
RUN python -c "from sentence_transformers import SentenceTransformer; \
SentenceTransformer('BAAI/bge-m3'); \
SentenceTransformer('sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2')"

EXPOSE 8000

# 컨테이너 내부 8000 listen. main.py에 uvicorn.run이 없어 여기서 host/port 지정
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
