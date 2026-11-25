from __future__ import annotations

import re
from enum import Enum
import json

class QueryRoute(str, Enum):
    NEWS = "NEWS"
    KNOWLEDGE = "KNOWLEDGE"
    GAME_DATA = "GAME_DATA"


class QueryRouter:

    def __init__(
        self,
        llm_client=None,
    ):
        self.llm_client = llm_client

    # =====================================================
    # NEWS
    # =====================================================

    NEWS_KEYWORDS = [
        "최근",
        "뉴스",
        "이슈",
        "당시",
        "무슨 일",
        "무슨일",
        "시장 분위기",
        "시장 상황",
        "증시 분위기",
        "실적 발표",
        "실적발표",
    ]

    # 특정 종목이 언급된 상황에서
    # 사건성 질문으로 볼 표현
    STOCK_EVENT_KEYWORDS = [
        "왜 올랐",
        "왜 내렸",
        "왜 떨어졌",
        "왜 상승",
        "왜 하락",
        "실적",
        "공장",
        "봉쇄",
        "록다운",
        "호재",
        "악재",
        "전망",
        "상황",
    ]

    # =====================================================
    # KNOWLEDGE
    # =====================================================

    KNOWLEDGE_KEYWORDS = [
        "뭐야",
        "무슨 뜻",
        "뜻이 뭐",
        "정의",
        "설명해줘",
        "차이가 뭐",
        "차이점",
        "원리",
        "어떻게 작동",
        "왜 그래",
        "왜 그런",
    ]

    # =====================================================
    # GAME DATA
    # =====================================================

    GAME_DATA_PATTERNS = [
        # 평균 매수가 / 평단
        r"(내|내가)\s*.*평균\s*매수가",
        r"(내|내가)\s*.*평단",

        # 보유량
        r"(내|내가)\s*.*보유",
        r"(내|내가)\s*.*몇\s*주",
        r"(내|내가)\s*.*몇주",
        r"(내|내가)\s*.*갖고\s*있",
        r"(내|내가)\s*.*가지고\s*있",

        # 수익 / 손익
        r"(내|내가)\s*.*수익",
        r"(내|내가)\s*.*손익",

        # 잔액
        r"(내|내가)\s*.*잔액",
        r"(내|내가)\s*.*코인",

        # 거래
        r"(내|내가)\s*.*거래",
        r"(내|내가)\s*.*매수",
        r"(내|내가)\s*.*매도",
        r"(내|내가)\s*.*포트폴리오",

        # 오늘의 개인 게임 정보
        r"오늘\s*.*벌었",
        r"오늘\s*.*잃었",
        r"오늘\s*.*손익",
        r"오늘\s*.*수익",
    ]

    def _llm_intent_classify(
        self,
        query: str,
    ) -> str:

        if self.llm_client is None:
            return QueryRoute.KNOWLEDGE.value


        prompt = f"""
사용자의 금융 질문 의도를 분류하세요.

가능한 route:

- NEWS
: 특정 기업, 종목, 시장 상황, 산업 분위기,
    주가 변화 이유, 최근 이슈에 대한 질문

- KNOWLEDGE
: 금융 개념, 용어, 원리, 정의를 묻는 질문

- GAME_DATA
: 사용자의 보유 종목, 수익, 코인,
    거래 내역 등 개인 게임 정보 질문


질문:
{query}


반드시 JSON만 출력하세요.

형식:
{{
"route": "NEWS"
}}
"""


        response = self.llm_client.generate(
            system_prompt=(
                "너는 금융 챗봇의 질문 분류기이다. "
                "사용자 질문을 NEWS, KNOWLEDGE, GAME_DATA 중 하나로 분류한다."
            ),
            user_prompt=prompt,
            response_schema={
                "type": "object",
                "properties": {
                    "route": {
                        "type": "string",
                        "enum": [
                            "NEWS",
                            "KNOWLEDGE",
                            "GAME_DATA"
                        ]
                    }
                },
                "required": [
                    "route"
                ]
            }
        )


        try:

            result = json.loads(
                response
            )

            route = result.get(
                "route"
            )

            if route in [
                QueryRoute.NEWS.value,
                QueryRoute.KNOWLEDGE.value,
                QueryRoute.GAME_DATA.value,
            ]:
                return route


        except Exception:
            pass


        return QueryRoute.KNOWLEDGE.value

    def route(
        self,
        query: str,
        mentioned_stocks: list[str] | None = None,
    ) -> dict:

        query = str(query).strip()
        query_lower = query.lower()

        mentioned_stocks = (
            mentioned_stocks or []
        )

        # =================================================
        # 1. GAME_DATA
        #
        # 사용자 개인 게임 정보를 묻는 질문은
        # 가장 먼저 검사
        # =================================================

        for pattern in self.GAME_DATA_PATTERNS:

            if re.search(
                pattern,
                query_lower,
            ):

                return {
                    "route": QueryRoute.GAME_DATA.value,
                    "reason": (
                        f"game_data_pattern: {pattern}"
                    ),
                }

        # =================================================
        # 2. 명확한 NEWS 표현
        # =================================================

        for keyword in self.NEWS_KEYWORDS:

            if keyword in query_lower:

                return {
                    "route": QueryRoute.NEWS.value,
                    "reason": (
                        f"news_keyword: {keyword}"
                    ),
                }

        # =================================================
        # 3. 특정 종목 + 사건성 질문
        # =================================================

        if mentioned_stocks:

            for keyword in self.STOCK_EVENT_KEYWORDS:

                if keyword in query_lower:

                    return {
                        "route": QueryRoute.NEWS.value,
                        "reason": (
                            "stock_event: "
                            f"{keyword}"
                        ),
                    }

        # =================================================
        # 4. 금융 지식 질문
        # =================================================

        for keyword in self.KNOWLEDGE_KEYWORDS:

            if keyword in query_lower:

                return {
                    "route": (
                        QueryRoute
                        .KNOWLEDGE
                        .value
                    ),
                    "reason": (
                        f"knowledge_keyword: {keyword}"
                    ),
                }
        # =================================================
        # Temporal Knowledge Rule
        # =================================================

        temporal_keywords = [
            "기준금리",
            "금리",
            "환율",
            "물가",
            "인플레이션",
            "CPI",
            "GDP",
            "경제성장률",
            "실업률",
        ]


        for keyword in temporal_keywords:
            if keyword in query_lower:
                return {
                    "route": QueryRoute.KNOWLEDGE.value,
                    "reason": (
                        f"temporal_keyword: {keyword}"
                    ),
                }

        # =================================================
        # 5. 종목이 명시되어 있다면 NEWS fallback
        #
        # PoC 정책:
        # 특정 기업을 묻는데 분류가 애매하면
        # 우선 뉴스/기업정보 Route로 보냄
        # =================================================

        if mentioned_stocks:

            return {
                "route": QueryRoute.NEWS.value,
                "reason": (
                    "stock_mentioned_fallback"
                ),
            }


        # =================================================
        # 6. 기본값
        #
        # 회사/개인 데이터가 아니면
        # 우선 금융 Knowledge 질문으로 처리
        # =================================================

        llm_route = self._llm_intent_classify(
            query
        )

        return {
            "route": llm_route,
            "reason": "llm_intent_classifier",
        }