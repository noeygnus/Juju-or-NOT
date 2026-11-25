from __future__ import annotations

import pandas as pd

from app.news.article_fetcher import ArticleFetcher
from app.common.stock_mapper import StockMapper

class EvidenceExpander:

    def __init__(
        self,
        fetcher: ArticleFetcher | None = None,
        stock_mapper: StockMapper | None = None,
        max_fulltext_articles: int = 1,
    ):
        """
        Parameters
        ----------
        fetcher:
            기사 원문 Fetcher.

        max_fulltext_articles:
            실제 원문으로 확장할 최대 기사 수.

            기본값 = 1

            Top5 전체 원문을 가져오는 것이 아니라,
            질문과 직접 관련성이 높은 기사부터 시도해서
            최초 1개 원문만 확보한다.

            나머지 기사는 BIGKinds snippet을 사용한다.
        """

        self.fetcher = (
            fetcher
            if fetcher is not None
            else ArticleFetcher()
        )

        self.stock_mapper = (
            stock_mapper
            if stock_mapper is not None
            else StockMapper()
        )

        self.max_fulltext_articles = (
            max_fulltext_articles
        )

    # =====================================================
    # Fetch Priority
    # =====================================================

    def _build_fetch_order(
        self,
        news_df: pd.DataFrame,
    ) -> pd.DataFrame:
        """
        Top-K 기사 중 원문 Fetch 우선순위를 결정한다.

        우선순위:
        1. lexical_bonus 높은 기사
        2. retrieval_score 높은 기사
        3. semantic_score 높은 기사
        4. 기존 retrieval rank

        lexical_bonus는 이미 사용자 query에 대해
        계산된 값이므로 질문의 구체어 관련성을
        다시 계산하지 않고 그대로 활용한다.
        """

        working = (
            news_df
            .copy()
            .reset_index(
                drop=True
            )
        )

        working[
            "_fetch_row"
        ] = range(
            len(working)
        )

        # ---------------------------------------------
        # 숫자형 안전 변환
        # ---------------------------------------------

        for column in [
            "lexical_bonus",
            "retrieval_score",
            "semantic_score",
        ]:

            if column not in working.columns:

                working[
                    column
                ] = 0.0

            working[
                column
            ] = pd.to_numeric(
                working[
                    column
                ],
                errors="coerce",
            ).fillna(
                0.0
            )

        # ---------------------------------------------
        # Priority Sort
        # ---------------------------------------------

        working = (
            working
            .sort_values(
                by=[
                    "lexical_bonus",
                    "retrieval_score",
                    "semantic_score",
                    "_fetch_row",
                ],
                ascending=[
                    False,
                    False,
                    False,
                    True,
                ],
                kind="stable",
            )
            .reset_index(
                drop=True
            )
        )

        return working

    # =====================================================
    # Expand
    # =====================================================

    def expand(
        self,
        news_df: pd.DataFrame,
        debug: bool = False,
    ) -> pd.DataFrame:
        """
        Retriever Top-K 결과에 Evidence 정보를 추가한다.

        기본 상태:
            evidence_text
                = BIGKinds body_snippet

            evidence_source
                = BIGKINDS_SNIPPET

        원문 Fetch 성공:
            evidence_text
                = 기사 원문

            evidence_source
                = ARTICLE_FULLTEXT

        모든 URL Fetch 실패:
            BIGKINDS_SNIPPET 그대로 사용
        """

        if news_df is None:

            return pd.DataFrame()

        if news_df.empty:

            return news_df.copy()

        result = (
            news_df
            .copy()
            .reset_index(
                drop=True
            )
        )

        # =================================================
        # 1. 원래 Retrieval Rank 보존
        # =================================================

        result[
            "retrieval_rank"
        ] = range(
            1,
            len(result) + 1,
        )

        # =================================================
        # 2. 기본 Evidence = BIGKinds Snippet
        # =================================================

        result[
            "evidence_text"
        ] = (
            result[
                "body_snippet"
            ]
            .fillna("")
            .astype(str)
            .apply(self.stock_mapper.to_alias_name)
        )

        result[
            "evidence_source"
        ] = (
            "BIGKINDS_SNIPPET"
        )

        result[
            "fetch_attempted"
        ] = False

        result[
            "fetch_success"
        ] = False

        result[
            "fetch_priority"
        ] = pd.NA

        # =================================================
        # 3. Fetch Priority
        # =================================================

        fetch_order = (
            self._build_fetch_order(
                result
            )
        )

        # =================================================
        # 4. Original Article Fetch
        # =================================================

        success_count = 0

        for priority, (_, candidate) in enumerate(
            fetch_order.iterrows(),
            start=1,
        ):

            # 원하는 원문 수 확보 완료
            if (
                success_count
                >=
                self.max_fulltext_articles
            ):
                break

            original_index = int(
                candidate[
                    "_fetch_row"
                ]
            )

            url = str(
                candidate.get(
                    "original_url",
                    "",
                )
            ).strip()

            result.at[
                original_index,
                "fetch_priority",
            ] = priority

            # ---------------------------------------------
            # URL 없음
            # ---------------------------------------------

            if not url:

                if debug:

                    print(
                        f"[EVIDENCE] "
                        f"rank={candidate['retrieval_rank']} "
                        f"URL 없음"
                    )

                continue

            # ---------------------------------------------
            # Fetch 시도
            # ---------------------------------------------

            result.at[
                original_index,
                "fetch_attempted",
            ] = True

            if debug:

                print()
                print(
                    "[EVIDENCE FETCH]"
                )

                print(
                    "retrieval_rank =",
                    candidate[
                        "retrieval_rank"
                    ],
                )

                print(
                    "fetch_priority =",
                    priority,
                )

                print(
                    "title =",
                    candidate[
                        "title"
                    ],
                )

                print(
                    "url =",
                    url,
                )

            article_text = (
                self.fetcher.fetch(
                    url
                )
            )

            # ---------------------------------------------
            # 실패 → 다음 후보
            # ---------------------------------------------

            if not article_text:

                if debug:

                    print(
                        "result = FAIL "
                        "→ 다음 후보"
                    )

                continue

            # ---------------------------------------------
            # 성공
            # ---------------------------------------------
            masked_article_text = (
                self.stock_mapper.to_alias_name(
                    article_text
                )
            )
            result.at[
                original_index,
                "evidence_text",
            ] = masked_article_text

            result.at[
                original_index,
                "evidence_source",
            ] = "ARTICLE_FULLTEXT"

            result.at[
                original_index,
                "fetch_success",
            ] = True

            success_count += 1

            if debug:

                print(
                    "result = SUCCESS"
                )

                print(
                    "fulltext chars =",
                    len(
                        article_text
                    ),
                )

        # =================================================
        # 5. Debug Summary
        # =================================================

        if debug:

            print(
                "[EVIDENCE EXPANSION RESULT]"
            )

            print(
                "retrieved articles =",
                len(result),
            )

            print(
                "fetch attempted =",
                int(
                    result[
                        "fetch_attempted"
                    ].sum()
                ),
            )

            print(
                "fulltext success =",
                int(
                    result[
                        "fetch_success"
                    ].sum()
                ),
            )

            print(
                "snippet fallback =",
                int(
                    (
                        result[
                            "evidence_source"
                        ]
                        ==
                        "BIGKINDS_SNIPPET"
                    ).sum()
                ),
            )

        return result