from __future__ import annotations

import calendar
import re
from typing import TYPE_CHECKING

import pandas as pd

from app.knowledge.temporal.temporal_knowledge_retriever import (
    TemporalKnowledgeRetriever,
)

if TYPE_CHECKING:
    from app.common.llm_client import LLMClient


class TemporalKnowledgeHandler:

    def __init__(
        self,
        retriever: TemporalKnowledgeRetriever,
        llm_client: LLMClient,
    ):
        self.retriever = retriever
        self.llm_client = llm_client


    @staticmethod
    def _extract_full_date(
        query: str,
    ) -> str | None:

        match = re.search(
            r"(\d{4})-(\d{1,2})-(\d{1,2})",
            query,
        )

        if match:
            year, month, day = match.groups()

            return (
                f"{int(year):04d}-"
                f"{int(month):02d}-"
                f"{int(day):02d}"
            )


        match = re.search(
            r"(\d{4})\.(\d{1,2})\.(\d{1,2})",
            query,
        )

        if match:
            year, month, day = match.groups()

            return (
                f"{int(year):04d}-"
                f"{int(month):02d}-"
                f"{int(day):02d}"
            )


        match = re.search(
            r"(\d{4})\s*년\s*"
            r"(\d{1,2})\s*월\s*"
            r"(\d{1,2})\s*일",
            query,
        )

        if match:
            year, month, day = match.groups()

            return (
                f"{int(year):04d}-"
                f"{int(month):02d}-"
                f"{int(day):02d}"
            )

        return None


    @staticmethod
    def _extract_month_period(
        query: str,
    ) -> tuple[str, str] | None:

        match = re.search(
            r"(\d{4})\s*년\s*"
            r"(\d{1,2})\s*월",
            query,
        )

        if not match:
            return None

        year = int(
            match.group(1)
        )

        month = int(
            match.group(2)
        )

        if month < 1 or month > 12:
            return None

        last_day = (
            calendar.monthrange(
                year,
                month,
            )[1]
        )

        return (
            f"{year:04d}-{month:02d}-01",
            (
                f"{year:04d}-"
                f"{month:02d}-"
                f"{last_day:02d}"
            ),
        )


    @staticmethod
    def _extract_year_period(
        query: str,
    ) -> tuple[str, str] | None:

        match = re.search(
            r"(\d{4})\s*년",
            query,
        )

        if not match:
            return None

        year = int(
            match.group(1)
        )

        return (
            f"{year:04d}-01-01",
            f"{year:04d}-12-31",
        )


    @staticmethod
    def _build_system_prompt() -> str:

        return """
당신은 과거 국내 주식시장을 기반으로 한 투자 학습 게임의
금융 지식 설명 챗봇입니다.

다음 규칙을 반드시 지키세요.

1. 제공된 TEMPORAL KNOWLEDGE CONTEXT만 근거로 답변합니다.

2. 기준금리, 공매도 제도, 증권거래세 등 시점에 따라 
   달라지는 정보는 모델의 자체 지식으로 보완하거나 추측하지 않습니다.

3. 현실의 현재 날짜가 아니라 GAME DATE를 정보 공개 여부의 기준으로 사용합니다.

4. GAME DATE는 내부 검색 및 정보 제한을 위한 기준일입니다.
   사용자에게 GAME DATE 자체를 노출하지 않습니다.

5. 답변에서는 내부 기준일이나 게임 날짜 표현을 사용하지 않습니다.
   예:
   - "2022년 1월 17일 기준"
   - "GAME DATE 기준"
   - "게임 날짜 기준"
   같은 표현을 사용하지 않습니다.

6. 사용자가 특정 날짜를 직접 요청한 경우에만 날짜를 언급할 수 있습니다.

7. GAME DATE 이후에 공개된 정보는 절대 사용하지 않습니다.

8. 질문 시점이 GAME DATE 이후이더라도,
   GAME DATE까지 이미 공식적으로 공개된 미래 시행 정보라면
   '예정된 정보'임을 분명히 밝히고 설명할 수 있습니다.

9. 아직 GAME DATE까지 공개되지 않은 미래 정보는 추측하거나 언급하지 않습니다.

10. 값, 날짜, 정책 상태, 세율을 Context와 다르게 임의 변경하지 않습니다.

11. 기간 질문에서는 Context에 제공된 변화 내용만 설명하며,
    불필요한 세부 날짜는 출력하지 않습니다.

12. 특정 종목의 매수 또는 매도를 직접 권유하지 않습니다.

13. 질문과 직접 관련된 내용만 간결하게 설명합니다.

14. 출처를 표시할 때는 Context에 명시된
    source_name과 source_url만 사용합니다.
    Context에 없는 출처명은 생성하지 않습니다.

15. 기간 일부만 GAME DATE에 도달한 경우,
    아직 도달하지 않은 미래 기간에 대해
    '정보가 공개되지 않았다'고 단정하지 않습니다.
    대신 '현재 게임 시점에서는 확인할 수 없다'고 표현합니다.

16. Context에 포함된 날짜 정보는 내부 검증 및 시간 순서 판단을 위한 정보입니다.
    사용자가 날짜를 직접 요청하지 않는 한 날짜를 출력하지 않습니다.

17. 다음과 같은 날짜 표현을 생성하지 않습니다.
    - YYYY년 MM월 DD일부터
    - YYYY년 MM월 DD일에 시행
    - YYYY년 MM월 DD일 기준
    - YYYY년 MM월 DD일 발표
    - YYYY년 MM월 DD일 이후

18. 정책, 금리, 세율 등 시점 정보가 필요한 경우에도
    날짜 대신 상태 변화와 값을 중심으로 설명합니다.
""".strip()


    @staticmethod
    def _build_context(
        row: pd.Series,
        target_date: str,
        is_announced_future: bool,
    ) -> str:

        if is_announced_future:
            information_status = (
                "GAME DATE까지 이미 공식적으로 공개된 "
                "미래 시행 예정 정보"
            )
        else:
            information_status = (
                "GAME DATE까지 공개된 적용 정보"
            )

        return f"""
[TEMPORAL KNOWLEDGE]

질문 기준 날짜:
{target_date}

정보 상태:
{information_status}

주제:
{row["title"]}

값:
{row["value"]}

공개일:
{row["published_date"]}

적용 시작일:
{row["effective_from"]}

내용:
{row["content"]}

출처:
{row["source_name"]}
{row["source_url"]}
""".strip()


    @staticmethod
    def _build_history(
        result: pd.DataFrame,
        segment_start_bound: str,
        segment_end_bound: str,
        is_announced_future: bool,
    ) -> list[dict]:

        start_bound_ts = pd.Timestamp(
            segment_start_bound
        )

        end_bound_ts = pd.Timestamp(
            segment_end_bound
        )

        if start_bound_ts > end_bound_ts:
            return []

        result = (
            result
            .sort_values(
                "effective_from"
            )
            .reset_index(
                drop=True
            )
        )

        history = []

        for idx, row in result.iterrows():

            effective_from = pd.Timestamp(
                row["effective_from"]
            )

            segment_start = max(
                start_bound_ts,
                effective_from,
            )

            if idx + 1 < len(result):

                next_effective_from = (
                    pd.Timestamp(
                        result.iloc[
                            idx + 1
                        ]["effective_from"]
                    )
                )

                segment_end = (
                    next_effective_from
                    - pd.Timedelta(
                        days=1
                    )
                )

            else:

                segment_end = (
                    end_bound_ts
                )

            segment_end = min(
                segment_end,
                end_bound_ts,
            )

            if segment_start > segment_end:
                continue

            history.append(
                {
                    "value":
                        row["value"],

                    "from":
                        segment_start.strftime(
                            "%Y-%m-%d"
                        ),

                    "to":
                        segment_end.strftime(
                            "%Y-%m-%d"
                        ),

                    "is_announced_future":
                        is_announced_future,

                    "source_name":
                        row["source_name"],

                    "source_url":
                        row["source_url"],

                    "published_date":
                        str(
                            row["published_date"]
                        ),

                    "effective_from":
                        str(
                            row["effective_from"]
                        ),
                }
            )

        return history


    @staticmethod
    def _build_period_context(
        history: list[dict],
        period_start: str,
        period_end: str,
        game_date: str,
    ) -> str:

        lines = []

        for item in history:

            future_label = (
                " [GAME DATE 이전에 발표된 미래 시행 예정]"
                if item.get(
                    "is_announced_future"
                )
                else ""
            )

            lines.append(
                (
                    f'- {item["from"]}'
                    f' ~ {item["to"]}: '
                    f'{item["value"]}'
                    f'{future_label}\n'
                    f'  출처: {item["source_name"]}\n'
                    f'  URL: {item["source_url"]}'
                )
            )

        history_text = "\n".join(
            lines
        )

        return f"""
[TEMPORAL KNOWLEDGE - PERIOD]

GAME DATE:
{game_date}

질문 기간:
{period_start} ~ {period_end}

GAME DATE까지 공개된 정보를 기준으로 확인 가능한 변화:
{history_text}

주의:
[GAME DATE 이전에 발표된 미래 시행 예정] 표시는
질문 기간 자체는 미래이지만 해당 내용이 GAME DATE까지
이미 공식적으로 공개되어 있었다는 의미입니다.
""".strip()


    @staticmethod
    def _build_sources(
        history: list[dict],
    ) -> list[dict]:

        sources = []
        seen = set()

        for item in history:

            key = (
                item["source_name"],
                item["source_url"],
            )

            if key in seen:
                continue

            seen.add(
                key
            )

            sources.append(
                {
                    "source_name":
                        item["source_name"],

                    "source_url":
                        item["source_url"],
                }
            )

        return sources


    def _answer_period(
        self,
        query: str,
        topic: str,
        game_date: str,
        period_start: str,
        period_end: str,
    ) -> dict:

        game_date_ts = pd.Timestamp(
            game_date
        )

        period_start_ts = pd.Timestamp(
            period_start
        )

        period_end_ts = pd.Timestamp(
            period_end
        )


        result = (
            self.retriever
            .get_values_in_period(
                topic=topic,
                period_start=period_start,
                period_end=period_end,
                knowledge_cutoff=game_date,
            )
        )


        if result.empty:

            if period_start_ts > game_date_ts:

                return {
                    "query": query,
                    "topic": topic,
                    "game_date": game_date,

                    "query_type":
                        "PERIOD",

                    "period_start":
                        period_start,

                    "period_end":
                        period_end,

                    "history": [],

                    "sources": [],

                    "answer": (
                        "현재 게임 시점까지 공개된 정보만으로는 "
                        "해당 미래 기간의 내용을 확인할 수 없습니다."
                    ),

                    "status":
                        "FUTURE_BLOCKED",
                }

            return {
                "query": query,
                "topic": topic,
                "game_date": game_date,

                "query_type":
                    "PERIOD",

                "period_start":
                    period_start,

                "period_end":
                    period_end,

                "history": [],

                "sources": [],

                "answer": (
                    "해당 기간에 대해 현재 게임 시점에서 "
                    "확인할 수 있는 정보를 찾지 못했습니다."
                ),

                "status":
                    "NO_DATA",
            }


        if period_start_ts > game_date_ts:

            future_rows = result[
                result["effective_from"]
                > game_date_ts
            ].copy()

            if future_rows.empty:

                return {
                    "query": query,
                    "topic": topic,
                    "game_date": game_date,

                    "query_type":
                        "PERIOD",

                    "period_start":
                        period_start,

                    "period_end":
                        period_end,

                    "history": [],

                    "sources": [],

                    "answer": (
                        "현재 게임 시점까지 공개된 정보만으로는 "
                        "해당 미래 기간의 내용을 확인할 수 없습니다."
                    ),

                    "status":
                        "FUTURE_BLOCKED",
                }

            history = self._build_history(
                result=future_rows,
                segment_start_bound=period_start,
                segment_end_bound=period_end,
                is_announced_future=True,
            )

            if not history:

                return {
                    "query": query,
                    "topic": topic,
                    "game_date": game_date,

                    "query_type":
                        "PERIOD",

                    "period_start":
                        period_start,

                    "period_end":
                        period_end,

                    "history": [],

                    "sources": [],

                    "answer": (
                        "현재 게임 시점까지 공개된 정보만으로는 "
                        "해당 미래 기간의 내용을 확인할 수 없습니다."
                    ),

                    "status":
                        "FUTURE_BLOCKED",
                }

            status = (
                "ANNOUNCED_FUTURE"
            )


        else:

            observed_end_ts = min(
                period_end_ts,
                game_date_ts,
            )

            observed_rows = result[
                result["effective_from"]
                <= game_date_ts
            ].copy()

            observed_history = []

            if not observed_rows.empty:

                observed_history = (
                    self._build_history(
                        result=observed_rows,

                        segment_start_bound=
                            period_start,

                        segment_end_bound=
                            observed_end_ts.strftime(
                                "%Y-%m-%d"
                            ),

                        is_announced_future=
                            False,
                    )
                )


            future_rows = result[
                result["effective_from"]
                > game_date_ts
            ].copy()

            future_history = []

            if not future_rows.empty:

                future_history = (
                    self._build_history(
                        result=future_rows,

                        segment_start_bound=
                            (
                                game_date_ts
                                + pd.Timedelta(
                                    days=1
                                )
                            ).strftime(
                                "%Y-%m-%d"
                            ),

                        segment_end_bound=
                            period_end,

                        is_announced_future=
                            True,
                    )
                )

            history = (
                observed_history
                + future_history
            )

            if not history:

                return {
                    "query": query,
                    "topic": topic,
                    "game_date": game_date,

                    "query_type":
                        "PERIOD",

                    "period_start":
                        period_start,

                    "period_end":
                        period_end,

                    "history": [],

                    "sources": [],

                    "answer": (
                        "해당 기간에 대해 현재 게임 시점에서 "
                        "확인할 수 있는 정보를 찾지 못했습니다."
                    ),

                    "status":
                        "NO_DATA",
                }

            if period_end_ts > game_date_ts:

                status = (
                    "OK_PARTIAL"
                )

            else:

                status = (
                    "OK"
                )


        context = (
            self._build_period_context(
                history=history,
                period_start=period_start,
                period_end=period_end,
                game_date=game_date,
            )
        )

        system_prompt = (
            self._build_system_prompt()
        )

        user_prompt = f"""
현재 GAME DATE:
{game_date}

사용자 질문:
{query}

TEMPORAL KNOWLEDGE CONTEXT:
{context}

위 Context만을 근거로 질문에 답변하세요.

미래 정보가 포함되어 있다면 반드시
GAME DATE까지 이미 공식적으로 공개된
'예정 정보'라는 점을 명확히 밝혀 주세요.
""".strip()

        answer = (
            self.llm_client.generate(
                system_prompt=system_prompt,
                user_prompt=user_prompt,
            )
        )

        sources = (
            self._build_sources(
                history
            )
        )

        return {
            "query": query,
            "topic": topic,
            "game_date": game_date,

            "query_type":
                "PERIOD",

            "period_start":
                period_start,

            "period_end":
                period_end,

            "history":
                history,

            "answer":
                answer,

            "sources":
                sources,

            "status":
                status,
        }


    def answer(
        self,
        query: str,
        topic: str,
        game_date: str,
    ) -> dict:

        game_date_ts = pd.Timestamp(
            game_date
        )

        explicit_date = (
            self._extract_full_date(
                query
            )
        )

        month_period = (
            self._extract_month_period(
                query
            )
        )

        year_period = (
            self._extract_year_period(
                query
            )
        )

        if explicit_date is not None:

            query_type = (
                "DATE"
            )

        elif month_period is not None:

            query_type = (
                "PERIOD"
            )

        elif year_period is not None:

            query_type = (
                "PERIOD"
            )

        else:

            query_type = (
                "CURRENT"
            )


        if query_type == "PERIOD":

            if month_period is not None:

                (
                    period_start,
                    period_end,
                ) = month_period

            else:

                (
                    period_start,
                    period_end,
                ) = year_period

            return self._answer_period(
                query=query,
                topic=topic,
                game_date=game_date,
                period_start=period_start,
                period_end=period_end,
            )


        target_date = (
            explicit_date
            if explicit_date is not None
            else game_date
        )

        target_date_ts = pd.Timestamp(
            target_date
        )


        result = (
            self.retriever
            .get_value_at_date(
                topic=topic,
                target_date=target_date,
                knowledge_cutoff=game_date,
            )
        )


        if result.empty:

            if target_date_ts > game_date_ts:

                return {
                    "query": query,
                    "query_type":
                        query_type,

                    "topic": topic,

                    "game_date":
                        game_date,

                    "target_date":
                        target_date,

                    "answer": (
                        "현재 게임 시점까지 공개된 정보만으로는 "
                        "해당 미래 시점의 내용을 확인할 수 없습니다."
                    ),

                    "sources": [],

                    "status":
                        "FUTURE_BLOCKED",
                }

            return {
                "query": query,
                "query_type":
                    query_type,

                "topic": topic,

                "game_date":
                    game_date,

                "target_date":
                    target_date,

                "answer": (
                    "해당 게임 시점에서 확인할 수 있는 "
                    "관련 금융 정보를 찾지 못했습니다."
                ),

                "sources": [],

                "status":
                    "NO_DATA",
            }


        row = (
            result.iloc[0]
        )


        is_announced_future = (
            target_date_ts
            > game_date_ts
        )

        if is_announced_future:

            status = (
                "ANNOUNCED_FUTURE"
            )

        else:

            status = (
                "OK"
            )


        context = (
            self._build_context(
                row=row,
                target_date=target_date,
                is_announced_future=
                    is_announced_future,
            )
        )

        system_prompt = (
            self._build_system_prompt()
        )

        user_prompt = f"""
현재 GAME DATE:
{game_date}

사용자 질문:
{query}

TEMPORAL KNOWLEDGE CONTEXT:
{context}

위 Context만을 근거로 사용자의 질문에 답변하세요.

정보 상태가 미래 시행 예정 정보라면,
GAME DATE까지 이미 공식적으로 발표된 예정 정보라는 점을
명확히 밝혀 주세요.
""".strip()

        answer = (
            self.llm_client.generate(
                system_prompt=system_prompt,
                user_prompt=user_prompt,
            )
        )


        return {
            "query": query,
            "query_type":
                query_type,

            "topic":
                topic,

            "game_date":
                game_date,

            "target_date":
                target_date,

            "value":
                row["value"],

            "answer":
                answer,

            "sources": [
                {
                    "title":
                        row["title"],

                    "source_name":
                        row["source_name"],

                    "source_url":
                        row["source_url"],

                    "published_date":
                        str(
                            row[
                                "published_date"
                            ]
                        ),

                    "effective_from":
                        str(
                            row[
                                "effective_from"
                            ]
                        ),
                }
            ],

            "status":
                status,
        }
