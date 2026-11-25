from __future__ import annotations

import re
from enum import Enum


class KnowledgeRoute(str, Enum):
    STATIC = "STATIC"
    TEMPORAL = "TEMPORAL"


class KnowledgeRouter:

    # =====================================================
    # 시점에 따라 값 / 상태 / 제도가 변할 수 있는 Topic
    #
    # key   = 내부 topic 이름
    # value = 사용자 질문에서 탐지할 표현
    # =====================================================

    TEMPORAL_TOPICS = {

        # -------------------------------------------------
        # 한국 기준금리
        # -------------------------------------------------

        "base_rate_kr": [
            "한국은행 기준금리",
            "한국 기준금리",
            "기준금리",
        ],


        # -------------------------------------------------
        # 국내 공매도 제도
        # -------------------------------------------------

        "short_selling_policy_kr": [
            "공매도 제도",
            "공매도 규정",
            "공매도 금지",
            "공매도 재개",
            "공매도",
        ],


        # -------------------------------------------------
        # 국내 증권거래세
        # -------------------------------------------------

        "stock_transaction_tax_kr": [
            "증권거래세",
            "주식 거래세",
            "거래세",
        ],
    }


    # =====================================================
    # 명확한 현재 / 과거 시점 표현
    # =====================================================

    TEMPORAL_TIME_KEYWORDS = [
        "지금",
        "현재",
        "오늘",
        "당시",
        "그때",
        "그 시점",
        "이 시점",
        "게임 시점",
        "현재 시점",
    ]


    # =====================================================
    # 실제 값 / 상태를 요구하는 표현
    # =====================================================

    TEMPORAL_VALUE_KEYWORDS = [

        # 숫자형
        "얼마",
        "몇 %",
        "몇%",
        "수준",
        "몇이야",
        "몇 이야",
        "세율",

        # 제도 / 정책형
        "적용",
        "시행",
        "현황",
        "가능",
        "허용",
        "금지",
        "대상",
    ]


    # =====================================================
    # 변화 / 이력 관련 표현
    # =====================================================

    TEMPORAL_CHANGE_KEYWORDS = [
        "인상",
        "인하",
        "변경",
        "변동",
        "추이",
        "올랐",
        "내렸",
        "올라갔",
        "내려갔",
        "재개",
        "중단",
        "금지",
        "허용",
    ]


    # =====================================================
    # STATIC 개념 질문 표현
    # =====================================================

    STATIC_KEYWORDS = [
        "뭐야",
        "무슨 뜻",
        "뜻이 뭐",
        "정의",
        "개념",
        "설명해줘",
        "설명해 줘",
        "왜 중요",
        "원리",
        "어떤 의미",
    ]


    # =====================================================
    # 1. Temporal Topic Detection
    # =====================================================

    def _detect_temporal_topic(
        self,
        query: str,
    ) -> str | None:

        query_lower = (
            str(query)
            .lower()
            .strip()
        )


        # 긴 표현을 먼저 검사할 수 있도록
        # alias 길이 기준 정렬
        for topic, aliases in (
            self.TEMPORAL_TOPICS.items()
        ):

            sorted_aliases = sorted(
                aliases,
                key=len,
                reverse=True,
            )

            for alias in sorted_aliases:

                if (
                    alias.lower()
                    in query_lower
                ):

                    return topic


        return None


    # =====================================================
    # 2. Explicit Date Detection
    #
    # 지원:
    #
    # 2022년
    # 2022년 1월
    # 2022년 1월 14일
    # 2022-01-14
    # 2022.01.14
    # =====================================================

    @staticmethod
    def _has_explicit_date(
        query: str,
    ) -> bool:

        patterns = [

            # 2022년 1월 14일
            (
                r"\d{4}\s*년\s*"
                r"\d{1,2}\s*월\s*"
                r"\d{1,2}\s*일"
            ),

            # 2022년 1월
            (
                r"\d{4}\s*년\s*"
                r"\d{1,2}\s*월"
            ),

            # 2022년
            r"\d{4}\s*년",

            # 2022-01-14
            r"\d{4}-\d{1,2}-\d{1,2}",

            # 2022.01.14
            r"\d{4}\.\d{1,2}\.\d{1,2}",
        ]


        for pattern in patterns:

            if re.search(
                pattern,
                query,
            ):

                return True


        return False


    # =====================================================
    # 3. Keyword Detection Helper
    # =====================================================

    @staticmethod
    def _find_keyword(
        query: str,
        keywords: list[str],
    ) -> str | None:

        query_lower = (
            str(query)
            .lower()
        )


        for keyword in keywords:

            if (
                keyword.lower()
                in query_lower
            ):

                return keyword


        return None


    # =====================================================
    # 4. Main Route
    # =====================================================

    def route(
        self,
        query: str,
    ) -> dict:

        query = (
            str(query)
            .strip()
        )


        # =================================================
        # 4-1. Temporal Topic 탐지
        # =================================================

        topic = (
            self._detect_temporal_topic(
                query
            )
        )


        # =================================================
        # 4-2. Temporal Topic이 없는 일반 금융 개념
        #
        # PER, ETF, 펀드, 평단 등
        # → STATIC
        # =================================================

        if topic is None:

            return {
                "route":
                    KnowledgeRoute.STATIC.value,

                "topic":
                    None,

                "reason":
                    "no_temporal_topic",
            }


        # =================================================
        # 4-3. 날짜가 명시됨
        #
        # 2022년 기준금리
        # 2023년 공매도
        # 2024년 증권거래세
        #
        # → 무조건 TEMPORAL
        # =================================================

        if self._has_explicit_date(
            query
        ):

            return {
                "route":
                    KnowledgeRoute.TEMPORAL.value,

                "topic":
                    topic,

                "reason":
                    "explicit_date",
            }


        # =================================================
        # 4-4. 현재 / 당시 시점 표현
        #
        # 지금 기준금리
        # 현재 공매도
        # 당시 증권거래세
        #
        # → TEMPORAL
        # =================================================

        time_keyword = (
            self._find_keyword(
                query=query,
                keywords=(
                    self
                    .TEMPORAL_TIME_KEYWORDS
                ),
            )
        )


        if time_keyword is not None:

            return {
                "route":
                    KnowledgeRoute.TEMPORAL.value,

                "topic":
                    topic,

                "reason": (
                    "temporal_time_keyword: "
                    f"{time_keyword}"
                ),
            }


        # =================================================
        # 4-5. STATIC 개념 질문 먼저 확인
        #
        # 기준금리가 뭐야?
        # 공매도가 뭐야?
        # 증권거래세가 뭐야?
        #
        # 단,
        # "증권거래세 세율이 뭐야?"는
        # 실제 값을 요구하므로 TEMPORAL이어야 함.
        # =================================================

        static_keyword = (
            self._find_keyword(
                query=query,
                keywords=(
                    self.STATIC_KEYWORDS
                ),
            )
        )


        value_keyword = (
            self._find_keyword(
                query=query,
                keywords=(
                    self
                    .TEMPORAL_VALUE_KEYWORDS
                ),
            )
        )


        change_keyword = (
            self._find_keyword(
                query=query,
                keywords=(
                    self
                    .TEMPORAL_CHANGE_KEYWORDS
                ),
            )
        )


        # -------------------------------------------------
        # 개념 표현이 있고
        # 실제 값 / 상태 / 변화 요구가 없다면 STATIC
        # -------------------------------------------------

        if (
            static_keyword is not None
            and value_keyword is None
            and change_keyword is None
        ):

            return {
                "route":
                    KnowledgeRoute.STATIC.value,

                "topic":
                    None,

                "reason": (
                    "static_keyword: "
                    f"{static_keyword}"
                ),
            }


        # =================================================
        # 4-6. 실제 값 / 상태 질문
        #
        # 기준금리 얼마야?
        # 증권거래세 세율이 뭐야?
        # 공매도 가능해?
        #
        # → TEMPORAL
        # =================================================

        if value_keyword is not None:

            return {
                "route":
                    KnowledgeRoute.TEMPORAL.value,

                "topic":
                    topic,

                "reason": (
                    "temporal_value_keyword: "
                    f"{value_keyword}"
                ),
            }


        # =================================================
        # 4-7. 변화 / 이력 질문
        #
        # 언제 인상됐어?
        # 공매도 언제 재개됐어?
        # 증권거래세 변동 추이
        #
        # → TEMPORAL
        # =================================================

        if change_keyword is not None:

            return {
                "route":
                    KnowledgeRoute.TEMPORAL.value,

                "topic":
                    topic,

                "reason": (
                    "temporal_change_keyword: "
                    f"{change_keyword}"
                ),
            }


        # =================================================
        # 4-8. STATIC 표현이 남아 있으면 STATIC
        # =================================================

        if static_keyword is not None:

            return {
                "route":
                    KnowledgeRoute.STATIC.value,

                "topic":
                    None,

                "reason": (
                    "static_keyword: "
                    f"{static_keyword}"
                ),
            }


        # =================================================
        # 4-9. 애매한 경우
        #
        # PoC에서는 개념 설명 우선
        # =================================================

        return {
            "route":
                KnowledgeRoute.STATIC.value,

            "topic":
                None,

            "reason":
                "default_static",
        }