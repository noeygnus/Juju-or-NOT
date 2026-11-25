from __future__ import annotations

import re
from pathlib import Path

import numpy as np
import pandas as pd
from sentence_transformers import SentenceTransformer


ROOT_DIR = Path(__file__).resolve().parents[3]

VECTOR_DIR = (
    ROOT_DIR
    / "data"
    / "knowledge"
    / "vector"
)

MODEL_NAME = (
    "sentence-transformers/"
    "paraphrase-multilingual-MiniLM-L12-v2"
)


class KnowledgeRetriever:

    # 너무 일반적인 단어는
    # exact match만으로 큰 lexical bonus를 주지 않음
    GENERIC_TERMS = {
        "주식",
        "투자",
        "시장",
        "펀드",
        "반도체"
        "stock",
        "investment",
        "market",
    }

    def __init__(self):

        self.df = pd.read_csv(
            VECTOR_DIR
            / "knowledge_metadata.csv"
        )

        self.embeddings = np.load(
            VECTOR_DIR
            / "knowledge_embeddings.npy"
        )

        self.model = SentenceTransformer(
            MODEL_NAME
        )


    # =====================================================
    # Text normalization
    # =====================================================

    @staticmethod
    def _normalize(text: str) -> str:

        text = str(text).lower()

        # 공백 / 특수문자 제거
        text = re.sub(
            r"[^0-9a-z가-힣]",
            "",
            text,
        )

        return text


    # =====================================================
    # Lexical Bonus
    # =====================================================

    def _lexical_bonus(
        self,
        query: str,
        row: pd.Series,
    ) -> float:

        query_norm = self._normalize(query)

        title = str(
            row.get(
                "title",
                "",
            )
        )

        aliases = str(
            row.get(
                "aliases",
                "",
            )
        ).split("|")


        # =====================================================
        # Title exact occurrence
        # =====================================================

        title_norm = self._normalize(
            title
        )

        if (
            title_norm
            and title_norm in query_norm
            and title_norm not in self.GENERIC_TERMS
        ):
            return 0.70


        # =====================================================
        # Alias occurrence
        # =====================================================

        for alias in aliases:

            alias_norm = self._normalize(
                alias
            )

            if not alias_norm:
                continue

            # 너무 일반적인 단어는
            # lexical bonus에서 제외
            if alias_norm in self.GENERIC_TERMS:
                continue

            if alias_norm in query_norm:
                return 0.60


        return 0.0


    # =====================================================
    # Search
    # =====================================================

    def search(
        self,
        query: str,
        top_k: int = 3,
    ) -> pd.DataFrame:

        # ---------------------------------------------
        # Semantic similarity
        # ---------------------------------------------

        query_embedding = (
            self.model.encode(
                [query],
                normalize_embeddings=True,
            )[0]
        )

        semantic_scores = (
            self.embeddings
            @ query_embedding
        )


        # ---------------------------------------------
        # Lexical bonus
        # ---------------------------------------------

        lexical_bonuses = []

        for _, row in self.df.iterrows():

            bonus = self._lexical_bonus(
                query=query,
                row=row,
            )

            lexical_bonuses.append(
                bonus
            )

        lexical_bonuses = np.array(
            lexical_bonuses
        )


        # ---------------------------------------------
        # Final score
        # ---------------------------------------------

        retrieval_scores = (
            semantic_scores
            + lexical_bonuses
        )


        # ---------------------------------------------
        # Ranking
        # ---------------------------------------------

        top_indices = (
            np.argsort(
                retrieval_scores
            )[::-1][:top_k]
        )


        result = (
            self.df
            .iloc[top_indices]
            .copy()
        )

        result[
            "semantic_score"
        ] = semantic_scores[
            top_indices
        ]

        result[
            "lexical_bonus"
        ] = lexical_bonuses[
            top_indices
        ]

        result[
            "retrieval_score"
        ] = retrieval_scores[
            top_indices
        ]


        return result.reset_index(
            drop=True
        )