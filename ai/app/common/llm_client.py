from __future__ import annotations

import os
from pathlib import Path

import httpx
from dotenv import load_dotenv


# =========================================================
# Path / Env
# =========================================================

ROOT_DIR = (
    Path(__file__)
    .resolve()
    .parents[2]
)

load_dotenv(
    ROOT_DIR
    / ".env"
)


# =========================================================
# LLM Client
#
# GMS
# =========================================================

class LLMClient:

    def __init__(self):

        # =================================================
        # GMS Key
        # =================================================

        self.api_key = (
            os.getenv(
                "GMS_KEY"
            )
        )


        if not self.api_key:

            raise ValueError(
                "GMS_KEY가 .env에 없습니다."
            )


        # =================================================
        # Model
        # =================================================

        self.model = (
            os.getenv(
                "GMS_MODEL",
                "gpt-4.1-mini",
            )
        )


        # =================================================
        # GMS Gemini Base URL
        # =================================================

        self.base_url = (
            os.getenv(
                "GMS_GEMINI_BASE_URL",
                (
                    "https://gms.ssafy.io/gmsapi/"
                    "api.openai.com/v1/chat/completions"
                ),
            )
            .rstrip("/")
        )


        # =================================================
        # HTTP Client
        #
        # 기사 3개 × Fulltext가 들어가므로
        # timeout은 충분히 여유 있게 설정
        # =================================================

        self.client = (
            httpx.Client(
                timeout=httpx.Timeout(
                    120.0
                )
            )
        )


        print(
            "[LLM] provider = GMS"
        )

        print(
            "[LLM] model =",
            self.model,
        )

        print(
            "[LLM] base_url =",
            self.base_url,
        )


    # =====================================================
    # Gemini Generate
    # =====================================================

    def generate(
        self,
        system_prompt: str,
        user_prompt: str,
        response_schema: dict | None = None,
    ) -> str:

        # =================================================
        # Endpoint
        # =================================================

        url = self.base_url


        # =================================================
        # Header
        #
        # 사용자가 제공한 GMS curl 형식 그대로
        # =================================================

        headers = {

            "Content-Type":
                "application/json",

            "Authorization":
                 f"Bearer {self.api_key}",
        }


        # =================================================
        # Generation Config
        # =================================================

        generation_config = {

            "maxOutputTokens":
                8192,

            "responseMimeType":
                "application/json",

            # 뉴스 요약이므로 복잡한 reasoning은 최소화
            "thinkingConfig": {
                "thinkingLevel":
                    "minimal",
            },
        }


        # =================================================
        # Structured Output Schema
        #
        # IssueDetailGenerator에서 schema가 넘어온 경우에만
        # Gemini API에 전달
        # =================================================

        if (
            response_schema
            is not None
        ):

            generation_config[
                "responseSchema"
            ] = response_schema


        # =================================================
        # Payload
        # =================================================

        payload = {

            "model": self.model,

            "messages": [

                {
                    "role": "system",
                    "content": system_prompt,
                },

                {
                    "role": "user",
                    "content": user_prompt,
                },

            ],

            "max_tokens": 8192,

            "temperature": 0.3,
        }

        # =================================================
        # Request
        # =================================================

        try:

            response = (
                self.client.post(
                    url,
                    headers=headers,
                    json=payload,
                )
            )


        except httpx.TimeoutException as exc:

            raise RuntimeError(
                "GMS timeout: "
                f"{exc}"
            ) from exc


        except httpx.HTTPError as exc:

            raise RuntimeError(
                "GMS HTTP error: "
                f"{exc}"
            ) from exc


        # =================================================
        # HTTP Error
        #
        # status code를 문자열에 포함시켜야
        # 기존 Batch Retry의
        # 429 / 502 / 503 판정이 그대로 동작함.
        # =================================================

        if (
            response.status_code
            >=
            400
        ):

            error_text = (
                response.text[
                    :2000
                ]
            )


            raise RuntimeError(
                "GMS request failed. "
                f"status={response.status_code}, "
                f"body={error_text}"
            )


                # =================================================
        # JSON Response
        #
        # GMS OpenAI compatible response
        # =================================================

        try:

            data = (
                response.json()
            )


        except Exception as exc:

            raise RuntimeError(
                "GMS 응답을 JSON으로 "
                "읽지 못했습니다.\n"
                f"response={response.text[:2000]}"
            ) from exc


        # =================================================
        # Debug
        # =================================================

        choices = (
            data.get(
                "choices",
                []
            )
        )


        usage = (
            data.get(
                "usage"
            )
        )


        print()

        print(
            "[LLM DEBUG]"
        )

        print(
            "status_code =",
            response.status_code,
        )

        print(
            "usage =",
            usage,
        )


        if choices:

            finish_reason = (
                choices[0]
                .get(
                    "finish_reason"
                )
            )


            print(
                "finish_reason =",
                finish_reason,
            )


            # ---------------------------------------------
            # 출력이 토큰 제한으로 잘린 경우
            # ---------------------------------------------

            if (
                finish_reason
                ==
                "length"
            ):

                raise RuntimeError(
                    "GMS generation truncated: "
                    "finish_reason=length"
                )


        # =================================================
        # Text Extract
        # =================================================

        if not choices:

            raise RuntimeError(
                "GMS 응답에 choices가 없습니다.\n"
                f"response={data}"
            )


        answer = (
            choices[0]
            .get(
                "message",
                {}
            )
            .get(
                "content",
                ""
            )
            .strip()
        )


        if not answer:

            raise RuntimeError(
                "GMS 빈 응답을 반환했습니다.\n"
                f"response={data}"
            )


        return answer