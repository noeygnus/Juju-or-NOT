#!/usr/bin/env python3
"""API·DB 변경 요약(api-db-changes.sh 출력)을 SSAFY GMS(OpenAI 호환)로 보내 팀원용 한국어 요약을 받는다.

사용: GMS_KEY=... python3 backend/scripts/ai-summary.py changes.md > ai-summary.md
성공하면 요약 Markdown 을 stdout 에 쓰고 0, 실패하면 이유를 stderr 에 쓰고 1 로 끝난다.
(호출 측은 실패 시 요약 없이 원본만 보낸다 — AI 때문에 알림이 막히면 안 된다)
표준 라이브러리만 사용한다. (Jenkins 호스트에 별도 패키지 설치 없이 실행)
"""
import json
import os
import sys
import urllib.request

GMS_URL = os.environ.get("GMS_URL", "https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions")
GMS_MODEL = os.environ.get("GMS_MODEL", "gpt-4.1-mini")
TIMEOUT_SECONDS = 60
# 입력이 지나치게 길면 비용·지연만 늘고 요약 품질은 비슷하다. 앞부분(DB → API 순)만 넘긴다.
MAX_INPUT_CHARS = 20000
MAX_OUTPUT_CHARS = 2000

SYSTEM_PROMPT = """너는 주식 게임 서비스 joojoo 팀의 변경 알림 도우미다.
dev 브랜치에 반영된 API·DB 변경 내역(자동 생성된 Markdown)을 받아, 프론트엔드·백엔드 팀원이 바로 이해할 수 있게 한국어로 요약한다.

규칙:
- 입력에 있는 사실만 쓴다. 입력에 없는 필드명·화면·원인·의도는 추측하지 않는다.
- 아래 두 소제목을 쓰고, 해당 내용이 없으면 그 소제목은 생략한다.
  **프론트 영향** — API 경로·파라미터·요청/응답 필드 변화와, 프론트에서 수정이 필요한지
  **DB 변경** — 테이블·컬럼 추가/변경과, 기존 API 응답에 영향이 있는지 (입력으로 판단할 수 없으면 "영향 여부는 원본 확인 필요")
- 호환이 깨지는 변경(경로 삭제, 필수 파라미터 추가, 응답 필드 삭제 등)은 맨 앞에 🚨 를 붙인다.
- 마이그레이션 파일 수정·삭제 경고가 있으면 반드시 포함한다.
- 각 항목은 "- " 로 시작하는 한 줄, 전체 8줄 이내. 인사말·서론·결론 없이 본문만 쓴다."""


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: ai-summary.py <changes.md>", file=sys.stderr)
        return 2

    api_key = os.environ.get("GMS_KEY")
    if not api_key:
        print("GMS_KEY 가 설정되지 않았습니다.", file=sys.stderr)
        return 1

    with open(sys.argv[1], encoding="utf-8") as f:
        changes = f.read().strip()
    if not changes:
        print("요약할 변경이 없습니다.", file=sys.stderr)
        return 1

    payload = {
        "model": GMS_MODEL,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": changes[:MAX_INPUT_CHARS]},
        ],
        "max_tokens": 800,
        # 같은 변경에 매번 다른 표현이 나오지 않도록 낮게 둔다.
        "temperature": 0.2,
    }
    request = urllib.request.Request(
        GMS_URL,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"},
        method="POST",
    )

    try:
        with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as response:
            body = json.loads(response.read().decode("utf-8"))
        summary = body["choices"][0]["message"]["content"].strip()
    except Exception as e:  # 네트워크·HTTP·응답 형식 오류 모두 "요약 없음"으로 처리한다.
        print(f"GMS 요약 실패: {type(e).__name__}: {e}", file=sys.stderr)
        return 1

    if not summary:
        print("GMS 가 빈 요약을 반환했습니다.", file=sys.stderr)
        return 1

    print(summary[:MAX_OUTPUT_CHARS])
    return 0


if __name__ == "__main__":
    sys.exit(main())
