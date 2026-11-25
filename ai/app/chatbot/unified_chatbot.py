from __future__ import annotations

from typing import Any

from app.router.query_router import QueryRouter
from app.common.stock_mapper import StockMapper

from app.knowledge.static.knowledge_handler import (
    KnowledgeHandler,
)

from app.router.knowledge_router import (
    KnowledgeRouter,
)

from app.knowledge.temporal.temporal_knowledge_handler import (
    TemporalKnowledgeHandler,
)

from app.game_data.game_data_handler import (
    GameDataHandler,
)


class UnifiedChatbot:
    """
    최종 챗봇 상위 Router.

    USER QUERY
        ↓
    Query Router
        ├─ NEWS
        ├─ KNOWLEDGE
        │    ├─ STATIC
        │    └─ TEMPORAL
        └─ GAME_DATA

    모든 Route는 최종적으로 동일한 응답 형식을 반환한다.

    {
        "query": ...,
        "route": ...,
        "sub_route": ...,
        "status": ...,
        "answer": ...,
        "sources": [...],
        "data": ...,
        "meta": {...}
    }
    """

    def __init__(
        self,
        news_handler: Any,
        knowledge_handler: KnowledgeHandler,
        temporal_knowledge_handler: TemporalKnowledgeHandler,
        game_data_handler: GameDataHandler,
        knowledge_router: KnowledgeRouter,
        stock_mapper: StockMapper,
        query_router: QueryRouter,
    ):

        self.news_handler = (
            news_handler
        )

        self.knowledge_handler = (
            knowledge_handler
        )

        self.temporal_knowledge_handler = (
            temporal_knowledge_handler
        )

        self.game_data_handler = (
            game_data_handler
        )

        self.knowledge_router = (
            knowledge_router
        )

        self.stock_mapper = (
            stock_mapper
        )

        self.query_router = (
            query_router
        )


    # =====================================================
    # 1. Handler Result → Common Data
    # =====================================================

    @staticmethod
    def _extract_data(
        result: dict | None,
    ) -> Any:
        """
        각 Handler마다 반환하는 세부 값이 다를 수 있으므로
        answer / status / sources를 제외한 나머지를
        data에 넣어 공통 Schema를 유지한다.

        GAME_DATA처럼 result["data"]가 명시되어 있으면
        해당 값을 그대로 사용한다.
        """

        if not result:

            return None


        # =================================================
        # Handler가 이미 data를 명시한 경우
        # =================================================

        if "data" in result:

            return result.get(
                "data"
            )


        # =================================================
        # 나머지 Handler의 부가 Metadata 보존
        # =================================================

        common_keys = {
            "answer",
            "status",
            "sources",
        }


        extra_data = {
            key: value

            for key, value in (
                result.items()
            )

            if key not in common_keys
        }


        if not extra_data:

            return None


        return extra_data


    # =====================================================
    # 2. Sources Normalize
    # =====================================================

    @staticmethod
    def _extract_sources(
        result: dict | None,
    ) -> list:

        if not result:

            return []


        sources = (
            result.get(
                "sources"
            )
        )


        if sources is None:

            return []


        if isinstance(
            sources,
            list,
        ):

            return sources


        # 혹시 단일 dict가 들어온 경우
        return [
            sources
        ]


    # =====================================================
    # 3. Common Response Builder
    # =====================================================

    def _build_response(
        self,
        *,
        query: str,
        route: str,
        sub_route: str | None,
        route_reason: str,
        mentioned_stocks: list,
        result: dict | None,
        knowledge_route_reason: str | None = None,
        topic: str | None = None,
    ) -> dict:

        result = (
            result
            if result is not None
            else {}
        )


        status = (
            result.get(
                "status"
            )
            or
            "OK"
        )


        answer = (
            result.get(
                "answer"
            )
            or
            ""
        )


        sources = (
            self._extract_sources(
                result
            )
        )

        # =================================================
        # NEWS 사용자 출력용 종목 별칭 변환
        # =================================================

        if route == "NEWS":

            # answer = (
            #     self.stock_mapper
            #     .to_alias_name(
            #         answer
            #     )
            # )


            alias_sources = []

            for source in sources:

                if not isinstance(
                    source,
                    dict,
                ):

                    alias_sources.append(
                        source
                    )

                    continue


                source_copy = (
                    source.copy()
                )


                # 기사 제목에 등장하는 실제 종목명
                # → 서비스 별칭
                if isinstance(
                    source_copy.get(
                        "title"
                    ),
                    str,
                ):

                    source_copy[
                        "title"
                    ] = (
                        self.stock_mapper
                        .to_alias_name(
                            source_copy[
                                "title"
                            ]
                        )
                    )


                alias_sources.append(
                    source_copy
                )


            sources = (
                alias_sources
            )


        data = (
            self._extract_data(
                result
            )
        )


        return {
            # =================================================
            # Common Response
            # =================================================

            "query":
                query,

            "route":
                route,

            "sub_route":
                sub_route,

            "status":
                status,

            "answer":
                answer,

            "sources":
                sources,

            "data":
                data,


            # =================================================
            # Debug / Router Metadata
            #
            # FE가 반드시 사용할 필요는 없지만
            # PoC 검증 및 로그 추적에 유용
            # =================================================

            "meta": {

                "route_reason":
                    route_reason,

                "knowledge_route_reason":
                    knowledge_route_reason,

                "mentioned_stocks":
                    mentioned_stocks,

                "topic":
                    topic,
            },
        }


    # =====================================================
    # 4. Main Chat
    # =====================================================

    def ask(
        self,
        query: str,
        game_date: str | None = None,
        market_status: str | None = None,
        game_data: dict | None = None,
        fetch_top_n: int = 3,
        knowledge_top_k: int = 3,
    ) -> dict:

        query = (
            str(query)
            .strip()
        )


        if not query:

            raise ValueError(
                "query가 비어 있습니다."
            )


        # =================================================
        # 1. 종목 감지
        # =================================================

        mentioned_stocks = (
            self.stock_mapper
            .find_mentioned_stocks(
                query
            )
        )


        # =================================================
        # 2. Query Routing
        # =================================================

        route_result = (
            self.query_router.route(
                query=query,
                mentioned_stocks=(
                    mentioned_stocks
                ),
            )
        )


        route = (
            route_result[
                "route"
            ]
        )


        route_reason = (
            route_result[
                "reason"
            ]
        )


        print()

        print(
            "=" * 80
        )

        print(
            "[QUERY ROUTER]"
        )

        print(
            "query =",
            query,
        )

        print(
            "stocks =",
            mentioned_stocks,
        )

        print(
            "route =",
            route,
        )

        print(
            "reason =",
            route_reason,
        )

        print(
            "=" * 80
        )


        # =================================================
        # 3-1. NEWS
        # =================================================

        if route == "NEWS":

            if game_date is None:

                raise ValueError(
                    "NEWS Route에는 "
                    "game_date가 필요합니다."
                )


            if market_status is None:

                raise ValueError(
                    "NEWS Route에는 "
                    "market_status가 필요합니다."
                )


            # =================================================
            # NEWS 내부 검색용 실제 종목명 변환
            # =================================================

            normalized_query = (
                self.stock_mapper
                .to_real_name(
                    query
                )
            )


            news_result = (
                self.news_handler
                .answer(
                    query=normalized_query,

                    game_date=game_date,

                    market_phase=(
                        market_status
                    ),

                    stock_names=(
                        mentioned_stocks
                        if mentioned_stocks
                            else None
                    ),
                )
)


            return (
                self._build_response(
                    query=query,

                    route="NEWS",

                    sub_route=None,

                    route_reason=(
                        route_reason
                    ),

                    mentioned_stocks=(
                        mentioned_stocks
                    ),

                    result=(
                        news_result
                    ),
                )
            )


        # =================================================
        # 3-2. KNOWLEDGE
        # =================================================

        if route == "KNOWLEDGE":

            knowledge_route_result = (
                self.knowledge_router.route(
                    query=query
                )
            )


            knowledge_route = (
                knowledge_route_result[
                    "route"
                ]
            )


            topic = (
                knowledge_route_result[
                    "topic"
                ]
            )


            knowledge_route_reason = (
                knowledge_route_result[
                    "reason"
                ]
            )


            print()

            print(
                "[KNOWLEDGE ROUTER]"
            )

            print(
                "knowledge_route =",
                knowledge_route,
            )

            print(
                "topic =",
                topic,
            )

            print(
                "reason =",
                knowledge_route_reason,
            )


            # =================================================
            # STATIC
            # =================================================

            if (
                knowledge_route
                ==
                "STATIC"
            ):

                result = (
                    self.knowledge_handler
                    .answer(
                        query=query,
                        top_k=(
                            knowledge_top_k
                        ),
                    )
                )


                return (
                    self._build_response(
                        query=query,

                        route="KNOWLEDGE",

                        sub_route="STATIC",

                        route_reason=(
                            route_reason
                        ),

                        knowledge_route_reason=(
                            knowledge_route_reason
                        ),

                        mentioned_stocks=(
                            mentioned_stocks
                        ),

                        topic=None,

                        result=result,
                    )
                )


            # =================================================
            # TEMPORAL
            # =================================================

            if (
                knowledge_route
                ==
                "TEMPORAL"
            ):

                if game_date is None:

                    raise ValueError(
                        "TEMPORAL Knowledge에는 "
                        "game_date가 필요합니다."
                    )


                result = (
                    self.temporal_knowledge_handler
                    .answer(
                        query=query,
                        topic=topic,
                        game_date=(
                            game_date
                        ),
                    )
                )


                return (
                    self._build_response(
                        query=query,

                        route="KNOWLEDGE",

                        sub_route="TEMPORAL",

                        route_reason=(
                            route_reason
                        ),

                        knowledge_route_reason=(
                            knowledge_route_reason
                        ),

                        mentioned_stocks=(
                            mentioned_stocks
                        ),

                        topic=topic,

                        result=result,
                    )
                )


            raise ValueError(
                "지원하지 않는 "
                f"Knowledge Route: "
                f"{knowledge_route}"
            )


        # =================================================
        # 3-3. GAME_DATA
        # =================================================

        if route == "GAME_DATA":

            # =================================================
            # 실제 서비스에서는 BE에서 전달
            #
            # PoC에서는 MOCK_GAME_DATA 전달
            # =================================================

            game_result = (
                self.game_data_handler
                .answer(
                    query=query,

                    game_data=(
                        game_data
                        if game_data is not None
                        else {}
                    ),
                )
            )


            return (
                self._build_response(
                    query=query,

                    route="GAME_DATA",

                    sub_route=(
                        game_result.get(
                            "sub_route"
                        )
                    ),

                    route_reason=(
                        route_reason
                    ),

                    mentioned_stocks=(
                        mentioned_stocks
                    ),

                    result=(
                        game_result
                    ),
                )
            )


        # =================================================
        # 4. Unexpected Route
        # =================================================

        raise ValueError(
            "지원하지 않는 "
            f"Route입니다: {route}"
        )