from __future__ import annotations

import re
from pathlib import Path

import torch
import numpy as np
import pandas as pd
from sentence_transformers import SentenceTransformer


# =========================================================
# Path / Model
# =========================================================

ROOT_DIR = Path(__file__).resolve().parents[2]

VECTOR_DIR = (
    ROOT_DIR
    / "data"
    / "news"
    / "vector"
    / "bge_m3"
)

MODEL_NAME = "BAAI/bge-m3"

VECTOR_PATH = (
    VECTOR_DIR
    / "curated_embeddings_bge_m3.npy"
)

METADATA_PATH = (
    VECTOR_DIR
    / "curated_metadata_bge_m3.csv"
)

DEVICE = (
    "cuda"
    if torch.cuda.is_available()
    else "cpu"
)

# =========================================================
# Query Stopwords
# =========================================================

QUERY_STOPWORDS = {
    "최근",
    "관련",
    "관련해서",
    "관련된",
    "이슈",
    "이슈가",
    "이슈는",
    "어떤",
    "뭐야",
    "뭐가",
    "알려줘",
    "알려줄래",
    "있었어",
    "있어",
    "어때",
    "대해",
    "대한",
    "상황",
    "상황은",
    "분위기",
    "분위기는"
}


# =========================================================
# Temporal Retriever
# =========================================================

class TemporalNewsRetriever:

    def __init__(self):

        # -------------------------------------------------
        # 1. Metadata
        # -------------------------------------------------

        print("[1] 뉴스 Metadata 로딩")

        self.df = pd.read_csv(
            METADATA_PATH, dtype=str,
        ).fillna("")

        self.df["news_date"] = pd.to_datetime(
            self.df["news_date"]
        )

        print(
            f"뉴스 수: {len(self.df):,}"
        )

        # -------------------------------------------------
        # 2. Embedding
        # -------------------------------------------------

        print("[2] 뉴스 Embedding 로딩")

        self.embeddings = np.load(
            VECTOR_PATH, mmap_mode='r'
        )

        if len(self.df) != len(self.embeddings):
            raise ValueError(
                "Metadata와 Embedding의 행 개수가 다릅니다."
            )

        if self.embeddings.shape[1] != 1024:
            raise ValueError(
                f"BGE-M3 embedding dimension이 이상합니다: "
                f"{self.embeddings.shape[1]}"
            )

        if "embedding_row" in self.df.columns:

            expected_rows = np.arange(
                len(self.df)
            ).astype(str)

            actual_rows = (
                self.df["embedding_row"]
                .astype(str)
                .to_numpy()
            )

            if not np.array_equal(
                actual_rows,
                expected_rows,
            ):
                raise ValueError(
                    "metadata의 embedding_row 순서가 "
                    "vector row와 일치하지 않습니다."
                )

        print(
            "Embedding shape:",
            self.embeddings.shape
        )

        # -------------------------------------------------
        # 3. Query Embedding Model
        # -------------------------------------------------

        print("[3] Embedding 모델 로딩")

        self.model = SentenceTransformer(
            MODEL_NAME,
            device=DEVICE
        )

        print(
            "Embedding device:",
            DEVICE,
        )

        if DEVICE == "cuda":
            print(
                "GPU:",
                torch.cuda.get_device_name(0),
            )

        # -------------------------------------------------
        # 4. 기사 성격 Tag 생성
        # -------------------------------------------------

        print("[4] 기사 태그 생성")

        self.df["is_market_article"] = (
            self.df.apply(
                self._is_market_article,
                axis=1,
            )
        )

        self.df[
            "is_stock_specific_article"
        ] = (
            self.df.apply(
                self._is_stock_specific_article,
                axis=1,
            )
        )

        self.df["is_noise_article"] = (
            self.df.apply(
                self._is_noise_article,
                axis=1,
            )
        )

        print()
        print(
            "Market 기사:",
            int(
                self.df[
                    "is_market_article"
                ].sum()
            ),
        )

        print(
            "Stock-specific 기사:",
            int(
                self.df[
                    "is_stock_specific_article"
                ].sum()
            ),
        )

        print(
            "Noise 기사:",
            int(
                self.df[
                    "is_noise_article"
                ].sum()
            ),
        )

        print(
            "[완료] TemporalNewsRetriever 준비 완료"
        )

    # =====================================================
    # Article Classification
    # =====================================================

    def _is_market_article(
        self,
        row: pd.Series,
    ) -> bool:
        """
        시장 전체 흐름을 다룰 가능성이 있는 기사인지 판단.

        아직 Intent Classifier가 아니라
        간단한 rule-based metadata tag.
        """

        title = str(
            row.get("title", "")
        ).lower()

        category_text = " ".join(
            [
                str(
                    row.get(
                        "category_1",
                        "",
                    )
                ),
                str(
                    row.get(
                        "category_2",
                        "",
                    )
                ),
                str(
                    row.get(
                        "category_3",
                        "",
                    )
                ),
            ]
        ).lower()

        feature_terms = str(
            row.get(
                "feature_terms",
                "",
            )
        ).lower()

        full_text = (
            title
            + " "
            + category_text
            + " "
            + feature_terms
        )

        market_keywords = [
            "코스피",
            "코스닥",
            "증시",
            "주식시장",
            "증권시장",
            "지수",
            "시황",
            "개장",
            "마감",
            "외국인",
            "기관",
            "개인 순매수",
            "개인 순매도",
            "순매수",
            "순매도",
        ]

        return any(
            keyword in full_text
            for keyword in market_keywords
        )

    def _is_stock_specific_article(
        self,
        row: pd.Series,
    ) -> bool:
        """
        특정 종목/테마 추천 성격이 강한 기사 판단.

        시장 전체 질문에서는 이런 기사들을 제외하기 위함.
        """

        title = str(
            row.get("title", "")
        ).lower()

        stock_specific_keywords = [
            "특징주",
            "급등주",
            "추천주",
            "종목추천",
            "목표주가",
            "상한가",
            "하한가",
            "베스트&워스트",
            "베스트앤워스트",
            "매매의 기술",
        ]

        return any(
            keyword in title
            for keyword in stock_specific_keywords
        )

    def _is_noise_article(
        self,
        row: pd.Series,
    ) -> bool:
        """
        RAG 검색에 사용할 필요가 없는
        광고성 / 클릭 유도성 뉴스 제거.
        """

        title = str(
            row.get("title", "")
        ).lower()

        noise_keywords = [
            "무조건 100%",
            "급등주 (클릭)",
            "급등주(클릭)",
            "무료추천",
            "무료 추천",
            "종목추천",
            "종목 추천",
            "무료종목",
            "무료 종목",
        ]

        return any(
            keyword in title
            for keyword in noise_keywords
        )

    # =====================================================
    # Explicit Market Query
    # =====================================================

    def _is_explicit_market_query(
        self,
        query: str,
    ) -> bool:
        """
        아직 일반적인 Intent Detection은 사용하지 않음.

        '코스피 시장 분위기'처럼
        명백하게 시장 전체를 묻는 경우에만
        Market Guard를 적용.
        """

        query_lower = query.lower()

        market_query_keywords = [
            "코스피",
            "코스닥",
            "시장 분위기",
            "증시 분위기",
            "주식시장",
            "시장 전체",
            "시장 흐름",
            "증시 흐름",
            "시장 상황",
            "증시 상황",
            "지수",
        ]

        return any(
            keyword in query_lower
            for keyword in market_query_keywords
        )

    # =====================================================
    # Query Terms
    # =====================================================

    def _extract_query_terms(
        self,
        query: str,
        stock_names: list[str] | None = None,
    ) -> list[str]:
        """
        구체적인 사건 검색을 위한 단어 추출.

        예:
        삼성전자 중국 시안 공장 관련 이슈가 있었어?

        → 삼성전자는 Stock Filter에서 처리
        → ["중국", "시안", "공장"]
        """

        tokens = re.findall(
            r"[가-힣A-Za-z0-9]+",
            query.lower(),
        )

        stock_names = (
            stock_names or []
        )

        stock_names_lower = {
            str(name).lower()
            for name in stock_names
        }

        terms = []

        for token in tokens:

            if len(token) <= 1:
                continue

            if token in QUERY_STOPWORDS:
                continue

            if token in stock_names_lower:
                continue

            terms.append(
                token
            )

        # 순서 유지 + 중복 제거
        return list(
            dict.fromkeys(
                terms
            )
        )

    # =====================================================
    # Lexical Bonus
    # =====================================================

    def _calculate_lexical_bonus(
        self,
        candidate_indices: np.ndarray,
        query_terms: list[str],
    ) -> np.ndarray:
        """
        사용자 질문의 구체적인 단어가
        기사에 실제 존재하면 추가 점수를 부여.

        제목       +0.05
        feature    +0.03
        body       +0.01

        총 bonus는 최대 0.20.
        """

        bonuses = np.zeros(
            len(candidate_indices),
            dtype=np.float32,
        )

        if not query_terms:
            return bonuses

        for i, idx in enumerate(
            candidate_indices
        ):

            row = self.df.iloc[
                idx
            ]

            title = str(
                row.get(
                    "title",
                    "",
                )
            ).lower()

            feature_terms = str(
                row.get(
                    "feature_terms",
                    "",
                )
            ).lower()

            body = str(
                row.get(
                    "body_snippet",
                    "",
                )
            ).lower()

            bonus = 0.0

            for term in query_terms:

                # 제목 직접 등장
                if term in title:

                    bonus += 0.05

                # BIGKinds 주요어
                elif term in feature_terms:

                    bonus += 0.03

                # 기사 snippet
                elif term in body:

                    bonus += 0.01

            bonuses[i] = min(
                bonus,
                0.20,
            )

        return bonuses

    # =====================================================
    # Semantic Duplicate Removal
    # =====================================================

    def _remove_semantic_duplicates(
        self,
        candidate_indices: np.ndarray,
        top_k: int,
        duplicate_threshold: float,
    ) -> np.ndarray:
        """
        Ranking이 끝난 후보를 위에서부터 확인하면서
        기존 선택 기사와 지나치게 유사하면 제외.

        뉴스 embedding은 normalize_embeddings=True로
        생성했기 때문에:

        dot product == cosine similarity
        """

        selected_indices: list[int] = []

        for idx in candidate_indices:

            idx = int(idx)

            # 첫 기사는 그대로 선택
            if not selected_indices:

                selected_indices.append(
                    idx
                )

            else:

                current_embedding = (
                    self.embeddings[
                        idx
                    ]
                )

                selected_embeddings = (
                    self.embeddings[
                        selected_indices
                    ]
                )

                similarities = (
                    selected_embeddings
                    @ current_embedding
                )

                max_similarity = float(
                    similarities.max()
                )

                # 기존 기사와 너무 비슷하면
                # 같은 사건일 가능성이 높으므로 skip
                if (
                    max_similarity
                    >= duplicate_threshold
                ):
                    continue

                selected_indices.append(
                    idx
                )

            if (
                len(selected_indices)
                >= top_k
            ):
                break

        return np.array(
            selected_indices,
            dtype=int,
        )

    # =====================================================
    # Search
    # =====================================================

    def search(
        self,
        query: str,
        game_date: str,
        top_k: int = 5,
        include_current_day: bool = False,
        lookback_days: int | None = None,

        # 기존 20 → 50으로 확대
        candidate_pool_size: int = 50,
        semantic_prefilter_size: int = 500,
        duplicate_threshold: float = 0.85,
        min_similarity: float | None = None,

        # chatbot.py에서 전달
        stock_names: list[str] | None = None,

        # PoC Debug
        debug: bool = False,
    ) -> pd.DataFrame:

        """
        Parameters
        ----------
        query:
            검색용 사용자 질문.
            alias → real 변환된 질문 사용 권장.

        game_date:
            게임 속 현재 날짜.

        top_k:
            최종 반환 뉴스 수.

        include_current_day:
            False:
                장중 / Morning
                news_date < game_date

            True:
                Closing
                news_date <= game_date

        lookback_days:
            최근 몇 일 범위만 검색할지.

            None이면 과거 전체.

        candidate_pool_size:
            중복 제거 전에 확보할 후보 수.

        duplicate_threshold:
            기사끼리 semantic similarity가
            이 값 이상이면 중복 후보로 간주.

        min_similarity:
            질문과 뉴스의 semantic similarity
            최소값.

            현재 PoC에서는 None 권장.

        stock_names:
            질문에서 감지된 실제 종목명.

            예:
            ["삼성전자"]

        debug:
            True이면 Ranking 디버깅 출력.
        """

        # -------------------------------------------------
        # Query / Date 준비
        # -------------------------------------------------

        query = str(
            query
        ).strip()

        game_date = pd.Timestamp(
            game_date
        )

        stock_names = (
            stock_names or []
        )

        # =================================================
        # 1. Temporal Filter
        # =================================================

        if include_current_day:

            mask = (
                self.df["news_date"]
                <= game_date
            )

        else:

            mask = (
                self.df["news_date"]
                < game_date
            )

        # =================================================
        # 2. Lookback Filter
        # =================================================

        if lookback_days is not None:

            start_date = (
                game_date
                - pd.Timedelta(
                    days=lookback_days
                )
            )

            mask = (
                mask
                & (
                    self.df["news_date"]
                    >= start_date
                )
            )

        # =================================================
        # 3. Noise Filter
        # =================================================

        mask = (
            mask
            & (
                ~self.df[
                    "is_noise_article"
                ]
            )
        )

        # =================================================
        # 4. Stock Filter
        # =================================================
        #
        # 질문에 특정 종목이 명시됐을 때만 적용.
        #
        # 예:
        # 샘송전자 반도체 이슈
        # → 삼성전자 언급 기사를 후보로 제한
        #
        # 코스피 시장 분위기
        # → stock_names가 없으므로 적용 X
        # =================================================

        if stock_names:

            stock_mask = pd.Series(
                False,
                index=self.df.index,
            )

            for stock_name in stock_names:

                stock_name = str(
                    stock_name
                )

                organizations_match = (
                    self.df[
                        "organizations"
                    ]
                    .fillna("")
                    .str.contains(
                        stock_name,
                        regex=False,
                    )
                )

                title_match = (
                    self.df["title"]
                    .fillna("")
                    .str.contains(
                        stock_name,
                        regex=False,
                    )
                )

                body_match = (
                    self.df[
                        "body_snippet"
                    ]
                    .fillna("")
                    .str.contains(
                        stock_name,
                        regex=False,
                    )
                )

                stock_mask |= (
                    organizations_match
                    | title_match
                    | body_match
                )

            mask = (
                mask
                & stock_mask
            )

        # =================================================
        # 5. Market Guard
        # =================================================
        #
        # 아직 Intent Boost는 아님.
        #
        # "코스피 시장 분위기"처럼 명확하게
        # 시장 전체를 묻는 경우에만:
        #
        # - 시장기사 후보 유지
        # - 특징주 / 추천주 기사 제외
        # =================================================

        is_market_query = (
            self._is_explicit_market_query(
                query
            )
        )

        if is_market_query:

            market_mask = (
                self.df[
                    "is_market_article"
                ]
                & (
                    ~self.df[
                        "is_stock_specific_article"
                    ]
                )
            )

            mask = (
                mask
                & market_mask
            )

        # =================================================
        # 6. Candidate Index
        # =================================================

        candidate_indices = np.where(
            mask.to_numpy()
        )[0]

        original_candidate_count = len(
            candidate_indices
        )

        if original_candidate_count == 0:

            return self._empty_result()

        # =================================================
        # 7. Query Embedding
        # =================================================

        query_embedding = self.model.encode(
            [query],
            normalize_embeddings=True,
            convert_to_numpy=True,
        )[0]

        query_embedding = np.asarray(
            query_embedding,
            dtype=np.float32,
        )

        # =================================================
        # 8. Semantic Similarity
        # =================================================

        candidate_embeddings = (
            self.embeddings[
                candidate_indices
            ]
        )

        semantic_scores = (
            candidate_embeddings
            @ query_embedding
        )

        # 메모리 해제
        del candidate_embeddings

        # =================================================
        # 9. Minimum Semantic Similarity
        # =================================================

        if min_similarity is not None:

            similarity_mask = (
                semantic_scores
                >= min_similarity
            )

            candidate_indices = (
                candidate_indices[
                    similarity_mask
                ]
            )

            semantic_scores = (
                semantic_scores[
                    similarity_mask
                ]
            )

            if len(candidate_indices) == 0:
                return self._empty_result()

        # =====================================================
        # 10. Semantic Pre-Filtering
        #
        # 핵심 변경 부분
        #
        # 기존:
        # 모든 candidate → lexical bonus
        #
        # 변경:
        # semantic 상위 N개
        # → lexical bonus
        # =====================================================

        # 최소한 top_k와 candidate_pool_size보다는
        # 많은 후보를 유지하도록 보장
        prefilter_size = max(
            semantic_prefilter_size,
            candidate_pool_size,
            top_k,
        )

        prefilter_size = min(
            prefilter_size,
            len(candidate_indices),
        )

        # -----------------------------------------------------
        # 전체 정렬 대신 argpartition 사용
        #
        # 수만 건을 전부 argsort하는 것보다
        # Top-N 후보만 찾는 데 효율적
        # -----------------------------------------------------

        if (
            len(candidate_indices)
            >
            prefilter_size
        ):

            semantic_top_positions = (
                np.argpartition(
                    semantic_scores,
                    -prefilter_size,
                )[
                    -prefilter_size:
                ]
            )

        else:

            semantic_top_positions = (
                np.arange(
                    len(candidate_indices)
                )
            )

        # -----------------------------------------------------
        # Semantic Top-N 후보
        # -----------------------------------------------------

        prefiltered_indices = (
            candidate_indices[
                semantic_top_positions
            ]
        )

        prefiltered_semantic_scores = (
            semantic_scores[
                semantic_top_positions
            ]
        )

        # 더 이상 전체 semantic score 필요 없음
        del semantic_scores
        del candidate_indices

        # =====================================================
        # 11. Query Term Extraction
        # =====================================================

        query_terms = (
            self._extract_query_terms(
                query=query,
                stock_names=stock_names,
            )
        )

        # =====================================================
        # 12. Lexical Bonus
        #
        # 이제 최대 semantic_prefilter_size개에 대해서만
        # 계산
        # =====================================================

        lexical_bonus = (
            self._calculate_lexical_bonus(
                candidate_indices=(
                    prefiltered_indices
                ),
                query_terms=query_terms,
            )
        )

        # =====================================================
        # 13. Retrieval Score
        # =====================================================

        retrieval_scores = (
            prefiltered_semantic_scores
            +
            lexical_bonus
        )

        # =====================================================
        # 14. Final Ranking
        # =====================================================

        sorted_order = np.argsort(
            retrieval_scores
        )[::-1]

        pool_size = min(
            candidate_pool_size,
            len(sorted_order),
        )

        sorted_order = (
            sorted_order[
                :pool_size
            ]
        )

        ranked_global_indices = (
            prefiltered_indices[
                sorted_order
            ]
        )

        ranked_semantic_scores = (
            prefiltered_semantic_scores[
                sorted_order
            ]
        )

        ranked_lexical_bonus = (
            lexical_bonus[
                sorted_order
            ]
        )

        ranked_retrieval_scores = (
            retrieval_scores[
                sorted_order
            ]
        )

        # =====================================================
        # 15. Debug
        # =====================================================

        if debug:

            print()
            print(
                "[RETRIEVER DEBUG]"
            )

            print(
                "query =",
                query,
            )

            print(
                "game_date =",
                game_date.date(),
            )

            print(
                "stock_names =",
                stock_names,
            )

            print(
                "market_query =",
                is_market_query,
            )

            print(
                "query_terms =",
                query_terms,
            )

            print(
                "original candidate count =",
                original_candidate_count,
            )

            print(
                "semantic prefilter count =",
                len(
                    prefiltered_indices
                ),
            )

            print(
                "candidate pool size =",
                pool_size,
            )

            print()

            debug_df = (
                self.df
                .iloc[
                    ranked_global_indices
                ]
                .copy()
            )

            debug_df[
                "semantic_score"
            ] = (
                ranked_semantic_scores
            )

            debug_df[
                "lexical_bonus"
            ] = (
                ranked_lexical_bonus
            )

            debug_df[
                "retrieval_score"
            ] = (
                ranked_retrieval_scores
            )

            debug_df[
                "rank"
            ] = range(
                1,
                len(debug_df) + 1,
            )

            print(
                debug_df[
                    [
                        "rank",
                        "news_date",
                        "publisher",
                        "title",
                        "semantic_score",
                        "lexical_bonus",
                        "retrieval_score",
                    ]
                ]
                .head(20)
                .to_string(
                    index=False
                )
            )

        # =====================================================
        # 16. Semantic Duplicate Removal
        # =====================================================

        selected_indices = (
            self._remove_semantic_duplicates(
                candidate_indices=(
                    ranked_global_indices
                ),
                top_k=top_k,
                duplicate_threshold=(
                    duplicate_threshold
                ),
            )
        )

        if len(selected_indices) == 0:

            return self._empty_result()

        # =====================================================
        # 17. Score Mapping
        # =====================================================

        semantic_score_map = {

            int(idx):
                float(score)

            for idx, score in zip(
                ranked_global_indices,
                ranked_semantic_scores,
            )
        }

        lexical_bonus_map = {

            int(idx):
                float(score)

            for idx, score in zip(
                ranked_global_indices,
                ranked_lexical_bonus,
            )
        }

        retrieval_score_map = {

            int(idx):
                float(score)

            for idx, score in zip(
                ranked_global_indices,
                ranked_retrieval_scores,
            )
        }

        # =====================================================
        # 18. Result
        # =====================================================

        result = (
            self.df
            .iloc[
                selected_indices
            ]
            .copy()
        )

        result[
            "semantic_score"
        ] = [

            semantic_score_map[
                int(idx)
            ]

            for idx in selected_indices
        ]

        result[
            "lexical_bonus"
        ] = [

            lexical_bonus_map[
                int(idx)
            ]

            for idx in selected_indices
        ]

        result[
            "retrieval_score"
        ] = [

            retrieval_score_map[
                int(idx)
            ]

            for idx in selected_indices
        ]

        # 기존 코드 호환
        result[
            "similarity"
        ] = (
            result[
                "semantic_score"
            ]
        )

        result[
            "days_ago"
        ] = (
            game_date
            -
            result[
                "news_date"
            ]
        ).dt.days

        result = (
            result
            .reset_index(
                drop=True
            )
        )

        return result[
            [
                "news_id",
                "news_date",
                "publisher",
                "title",
                "body_snippet",
                "original_url",
                "search_groups",

                "semantic_score",
                "lexical_bonus",
                "retrieval_score",

                "similarity",
                "days_ago",
            ]
        ]

    # =====================================================
    # Empty Result
    # =====================================================

    def _empty_result(
        self,
    ) -> pd.DataFrame:

        return pd.DataFrame(
            columns=[
                "news_id",
                "news_date",
                "publisher",
                "title",
                "body_snippet",
                "original_url",
                "search_groups",
                "semantic_score",
                "lexical_bonus",
                "retrieval_score",
                "similarity",
                "days_ago",
            ]
        )