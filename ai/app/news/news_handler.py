from __future__ import annotations

import re

from app.news.article_fetcher import (
    ArticleFetcher,
)

from app.news.evidence_expander import (
    EvidenceExpander,
)

from app.common.llm_client import (
    LLMClient,
)

from app.news.prompts import (
    SYSTEM_PROMPT,
    build_news_context,
    build_user_prompt,
)

from app.news.temporal_retriever import (
    TemporalNewsRetriever,
)

from app.common.stock_mapper import (
    StockMapper,
)


class NewsHandler:

    def __init__(
        self,
        stock_mapper,
        debug: bool = False,
    ):
        self.stock_mapper = stock_mapper
        self.debug = debug

        # =================================================
        # Stage 1
        # =================================================

        self.retriever = (
            TemporalNewsRetriever()
        )

        # =================================================
        # Stage 2
        # =================================================

        self.article_fetcher = (
            ArticleFetcher(
                timeout=5.0,
                max_chars=5000,
            )
        )

        self.evidence_expander = (
            EvidenceExpander(
                fetcher=self.article_fetcher,
                stock_mapper=self.stock_mapper,
                max_fulltext_articles=1,
            )
        )

        # =================================================
        # Generation
        # =================================================

        self.llm = (
            LLMClient(
                # debug=debug
            )
        )


    # =====================================================
    # Lookback Resolver
    # =====================================================

    def _resolve_lookback_days(
        self,
        query: str,
        lookback_days,
    ) -> int | None:

        # 사용자가 직접 지정
        if lookback_days != "auto":

            return lookback_days

        query_lower = (
            query.lower()
        )

        recent_keywords = [
            "최근",
            "요즘",
            "최근 뉴스",
            "최근 이슈",
        ]

        if any(
            keyword in query_lower
            for keyword in recent_keywords
        ):

            return 7

        # 일반 사건 검색
        # → GAME DATE 이전 전체
        return None

    # =====================================================
    # Sources
    # =====================================================

    def _build_sources(
        self,
        evidence_df,
    ) -> list[dict]:

        sources = []

        for rank, (_, row) in enumerate(
            evidence_df.iterrows(),
            start=1,
        ):

            sources.append(
                {
                    "rank":
                        rank,

                    "news_id":
                        str(
                            row[
                                "news_id"
                            ]
                        ),

                    "date":
                        str(
                            row[
                                "news_date"
                            ].date()
                        ),

                    "publisher":
                        str(
                            row[
                                "publisher"
                            ]
                        ),

                    "title":
                        self.stock_mapper.to_alias_name(
                            str(
                                row[
                                    "title"
                                ]
                            )
                        ),

                    "url":
                        str(
                            row.get(
                                "original_url",
                                "",
                            )
                        ),

                    "evidence_source":
                        str(
                            row.get(
                                "evidence_source",
                                "BIGKINDS_SNIPPET",
                            )
                        ),
                }
            )

        return sources


    def _normalize_llm_answer(
        self,
        answer: str,
    ) -> str:

        answer = str(answer).strip()


        # JSON 형태 제거
        try:
            import json

            parsed = json.loads(answer)


            if isinstance(parsed, dict):

                for key in [
                    "answer",
                    "content",
                    "reply",
                    "message",
                    "response",
                    "decision",
                ]:

                    if key in parsed:
                        return str(
                            parsed[key]
                        )


            if isinstance(parsed, list):

                if len(parsed) > 0:

                    item = parsed[0]

                    if isinstance(item, dict):

                        for key in [
                            "answer",
                            "content",
                            "reply",
                            "message",
                            "response",
                        ]:

                            if key in item:
                                return str(
                                    item[key]
                                )

        except Exception:
            pass


        return answer

    def _clean_alias_text(
        self,
        text: str,
    ) -> str:

        """
        LLM이 생성한 불필요한 기업명 괄호 제거

        예:
        드래곤전자(드래곤전자)
        드래곤전자(실제 기업명)
        """

        if not text:
            return text


        aliases = (
            self.stock_mapper
            .entity_aliases
        )


        for alias in aliases:

            # (가명)
            text = re.sub(
                rf"\s*\({re.escape(alias)}\)",
                "",
                text,
            )


            # (뉴스 내 가명: 가명)
            text = re.sub(
                rf"\(뉴스 내 가명:\s*{re.escape(alias)}\)",
                "",
                text,
            )


        return text.strip()

    # =====================================================
    # Answer
    # =====================================================

    def answer(
        self,
        query: str,
        game_date: str,
        market_phase: str,
        stock_names: list[str] | None = None,
        lookback_days: int | None | str = "auto",
    ) -> dict:

        # =================================================
        # 0. Input
        # =================================================

        original_query = str(
            query
        ).strip()

        if not original_query:

            raise ValueError(
                "query가 비어 있습니다."
            )

        market_phase = str(
            market_phase
        ).upper()

        if market_phase not in {
            "TRADING",
            "CLOSED",
        }:

            raise ValueError(
                "market_phase는 "
                "TRADING 또는 CLOSED여야 합니다."
            )

        # =================================================
        # 1. Stock Alias
        # =================================================

        normalized_query = (
            self.stock_mapper
            .to_real_name(
                original_query
            )
        )

        # =================================================
        # 2. Stock Detection
        # =================================================

        if stock_names is None:

            stock_names = (
                self.stock_mapper
                .find_mentioned_stocks(
                    original_query
                )
            )

        # =================================================
        # 3. Temporal Policy
        # =================================================

        include_current_day = (
            market_phase
            ==
            "CLOSED"
        )

        resolved_lookback = (
            self._resolve_lookback_days(
                query=
                    normalized_query,

                lookback_days=
                    lookback_days,
            )
        )

        # -------------------------------------------------
        # "오늘" 질문 + 장중
        #
        # 당일 뉴스가 정책상 차단되므로
        # 이전 날짜 뉴스를 오늘 뉴스처럼 반환하지 않는다.
        # -------------------------------------------------

        if (
            "오늘"
            in
            normalized_query
            and
            market_phase
            ==
            "TRADING"
        ):

            return {
                "query":
                    original_query,

                "route":
                    "NEWS",

                "sub_route":
                    None,

                "status":
                    "NO_DATA",

                "answer":
                    (
                        "현재 장이 진행 중이므로 "
                        "현재 게임 날짜에 발행된 뉴스는 "
                        "아직 사용할 수 없습니다."
                    ),

                "sources":
                    [],

                "data":
                    None,

                "meta":
                    {
                        "game_date":
                            game_date,

                        "market_phase":
                            market_phase,

                        "mentioned_stocks":
                            stock_names,
                    },
            }

        # =================================================
        # Stage 1. News Retrieval
        # =================================================

        retrieved_df = (
            self.retriever.search(

                query=
                    normalized_query,

                game_date=
                    game_date,

                top_k=
                    5,

                include_current_day=
                    include_current_day,

                lookback_days=
                    resolved_lookback,

                candidate_pool_size=
                    50,

                semantic_prefilter_size=
                    500,

                duplicate_threshold=
                    0.85,

                stock_names=
                    stock_names,

                debug=
                    self.debug,
            )
        )

        # =================================================
        # No Retrieval Result
        # =================================================

        if retrieved_df.empty:

            return {
                "query":
                    original_query,

                "route":
                    "NEWS",

                "sub_route":
                    None,

                "status":
                    "NO_DATA",

                "answer":
                    (
                        "현재 게임 시점에서 "
                        "질문과 관련된 뉴스를 "
                        "확인하기 어렵습니다."
                    ),

                "sources":
                    [],

                "data":
                    None,

                "meta":
                    {
                        "game_date":
                            game_date,

                        "market_phase":
                            market_phase,

                        "mentioned_stocks":
                            stock_names,

                        "lookback_days":
                            resolved_lookback,
                    },
            }

        # =================================================
        # Stage 2. Evidence Expansion
        # =================================================

        evidence_df = (
            self.evidence_expander.expand(
                news_df=
                    retrieved_df,

                debug=
                    self.debug,
            )
        )

        # =================================================
        # Stage 3. Prompt
        # =================================================

        news_context = (
            build_news_context(
                evidence_df
            )
        )

        user_prompt = (
            build_user_prompt(

                query=
                    normalized_query,

                game_date=
                    game_date,

                market_phase=
                    market_phase,

                news_context=
                    news_context,
            )
        )

        # =================================================
        # Stage 4. Generation
        # =================================================

        try:

            answer = (
                self.llm.generate(

                    system_prompt=
                        SYSTEM_PROMPT,

                    user_prompt=
                        user_prompt,
                )
            )

            answer = (
                self._normalize_llm_answer(
                    answer
                )
            )

            answer = (
                self.stock_mapper
                .to_alias_name(
                    answer
                )
            )

            answer = (
                self._clean_alias_text(
                    answer
                )
            )

        except Exception as e:

            if self.debug:

                print(
                    "[NEWS GENERATION ERROR]",
                    repr(e),
                )

            return {
                "query":
                    original_query,

                "route":
                    "NEWS",

                "sub_route":
                    None,

                "status":
                    "ERROR",

                "answer":
                    (
                        "뉴스 답변을 생성하는 과정에서 "
                        "오류가 발생했습니다."
                    ),

                "sources":
                    self._build_sources(
                        evidence_df
                    ),

                "data":
                    None,

                "meta":
                    {
                        "game_date":
                            game_date,

                        "market_phase":
                            market_phase,

                        "mentioned_stocks":
                            stock_names,
                    },
            }

        # =================================================
        # Sources
        # =================================================

        sources = (
            self._build_sources(
                evidence_df
            )
        )

        fulltext_count = int(
            (
                evidence_df[
                    "evidence_source"
                ]
                ==
                "ARTICLE_FULLTEXT"
            )
            .sum()
        )

        # =================================================
        # Final
        # =================================================

        return {
            "query":
                original_query,

            "route":
                "NEWS",

            "sub_route":
                None,

            "status":
                "OK",

            "answer":
                answer,

            "sources":
                sources,

            "data":
                {
                    "retrieved_count":
                        len(
                            evidence_df
                        ),

                    "fulltext_count":
                        fulltext_count,

                    "snippet_count":
                        (
                            len(
                                evidence_df
                            )
                            -
                            fulltext_count
                        ),
                },

            "meta":
                {
                    "game_date":
                        game_date,

                    "market_phase":
                        market_phase,

                    "mentioned_stocks":
                        stock_names,

                    "normalized_query":
                        normalized_query,

                    "lookback_days":
                        resolved_lookback,
                },
        }