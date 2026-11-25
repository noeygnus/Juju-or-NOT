from __future__ import annotations

from pathlib import Path

import re
import pandas as pd


ROOT_DIR = (
    Path(__file__)
    .resolve()
    .parents[2]
)


# =========================================================
# Top10 Stock Mapping
# =========================================================

STOCK_PATH = (
    ROOT_DIR
    / "data"
    / "stocks.csv"
)


# =========================================================
# 전체 기업 / 금융회사 / 브랜드 Mapping
# =========================================================

ENTITY_ALIAS_PATH = (
    ROOT_DIR
    / "data"
    / "entity_aliases_final.csv"
)


class StockMapper:

    def __init__(self):

        # =================================================
        # 1. Top10 Stock Mapping
        # =================================================

        if not STOCK_PATH.exists():

            raise FileNotFoundError(
                "stocks.csv를 찾을 수 없습니다.\n"
                f"path = {STOCK_PATH}"
            )


        self.stock_df = (
            pd.read_csv(
                STOCK_PATH,
                dtype={
                    "stock_code": str,
                },
                keep_default_na=False,
            )
        )


        # 기존 코드와의 호환성 유지
        self.df = self.stock_df


        required_stock_columns = {
            "stock_code",
            "real_name",
            "alias_name",
        }


        missing_stock_columns = (
            required_stock_columns
            -
            set(
                self.stock_df.columns
            )
        )


        if missing_stock_columns:

            raise ValueError(
                "stocks.csv 필수 컬럼이 없습니다.\n"
                f"missing = {sorted(missing_stock_columns)}"
            )


        self.stock_alias_to_real = dict(
            zip(
                self.stock_df[
                    "alias_name"
                ],
                self.stock_df[
                    "real_name"
                ],
            )
        )


        # self.stock_real_to_alias = dict(
        #     zip(
        #         self.stock_df[
        #             "real_name"
        #         ],
        #         self.stock_df[
        #             "alias_name"
        #         ],
        #     )
        # )


        # =================================================
        # 2. 전체 Entity Alias Mapping
        # =================================================

        if not ENTITY_ALIAS_PATH.exists():

            raise FileNotFoundError(
                "entity_aliases_final.csv를 "
                "찾을 수 없습니다.\n"
                f"path = {ENTITY_ALIAS_PATH}"
            )


        self.entity_df = (
            pd.read_csv(
                ENTITY_ALIAS_PATH,
                dtype=str,
                keep_default_na=False,
            )
        )


        required_entity_columns = {
            "canonical_name",
            "variant",
            "alias_name",
        }


        missing_entity_columns = (
            required_entity_columns
            -
            set(
                self.entity_df.columns
            )
        )


        if missing_entity_columns:

            raise ValueError(
                "entity_aliases_final.csv "
                "필수 컬럼이 없습니다.\n"
                f"missing = {sorted(missing_entity_columns)}"
            )


        # -------------------------------------------------
        # 실제 표현 / 약칭 → 가명
        #
        # 예:
        #
        # LG에너지솔루션 → XXX
        # LG엔솔         → XXX
        #
        # NAVER          → NEVER
        # 네이버         → NEVER
        # -------------------------------------------------

        self.variant_to_alias: dict[
            str,
            str,
        ] = {}


        # -------------------------------------------------
        # 가명 → canonical 실제 이름
        #
        # 사용자 질문:
        # XXX 실적 어때?
        #
        # 검색용:
        # LG에너지솔루션 실적 어때?
        # -------------------------------------------------

        self.entity_alias_to_real: dict[
            str,
            str,
        ] = {}


        for _, row in (
            self.entity_df
            .iterrows()
        ):

            canonical_name = (
                str(
                    row[
                        "canonical_name"
                    ]
                )
                .strip()
            )


            variant = (
                str(
                    row[
                        "variant"
                    ]
                )
                .strip()
            )


            alias_name = (
                str(
                    row[
                        "alias_name"
                    ]
                )
                .strip()
            )


            if (
                not canonical_name
                or
                not variant
                or
                not alias_name
            ):

                continue


            # ---------------------------------------------
            # 같은 variant가 서로 다른 가명으로
            # 매핑되는 경우 방지
            # ---------------------------------------------

            if (
                variant
                in
                self.variant_to_alias
                and
                self.variant_to_alias[
                    variant
                ]
                !=
                alias_name
            ):

                raise ValueError(
                    "Entity variant 충돌이 발생했습니다.\n"
                    f"variant = {variant}\n"
                    f"existing alias = "
                    f"{self.variant_to_alias[variant]}\n"
                    f"new alias = {alias_name}"
                )


            self.variant_to_alias[
                variant
            ] = alias_name


            # ---------------------------------------------
            # Alias → canonical
            # ---------------------------------------------

            if (
                alias_name
                in
                self.entity_alias_to_real
                and
                self.entity_alias_to_real[
                    alias_name
                ]
                !=
                canonical_name
            ):

                raise ValueError(
                    "Entity alias 충돌이 발생했습니다.\n"
                    f"alias = {alias_name}\n"
                    f"existing entity = "
                    f"{self.entity_alias_to_real[alias_name]}\n"
                    f"new entity = {canonical_name}"
                )


            self.entity_alias_to_real[
                alias_name
            ] = canonical_name


        # =================================================
        # 3. Top10을 Entity Mapping에도 보강
        #
        # entity_aliases_final.csv에서 빠져도
        # stocks.csv 기준으로 반드시 동작
        # =================================================

        for _, row in (
            self.stock_df
            .iterrows()
        ):

            real_name = (
                str(
                    row[
                        "real_name"
                    ]
                )
                .strip()
            )


            alias_name = (
                str(
                    row[
                        "alias_name"
                    ]
                )
                .strip()
            )


            if (
                not real_name
                or
                not alias_name
            ):

                continue


            self.variant_to_alias.setdefault(
                real_name,
                alias_name,
            )


            self.entity_alias_to_real.setdefault(
                alias_name,
                real_name,
            )


        # =================================================
        # 4. 긴 이름부터 처리
        #
        # 삼성바이오로직스
        # →
        # 삼성
        #
        # 같은 부분 문자열 문제 방지
        # =================================================

        self.entity_variants = sorted(
            self.variant_to_alias.keys(),
            key=len,
            reverse=True,
        )


        self.entity_aliases = sorted(
            self.entity_alias_to_real.keys(),
            key=len,
            reverse=True,
        )


    # =====================================================
    # 내부 Helper
    # =====================================================

    @staticmethod
    def _is_ascii_token(
        value: str,
    ) -> bool:

        """
        ACE / ARM / TSMC 등 영문 약칭이
        다른 영어 단어 내부에서 우연히 치환되는 것을 방지한다.
        """

        return bool(
            re.fullmatch(
                r"[A-Za-z0-9._+\-]+",
                value,
            )
        )


    @classmethod
    def _contains_key(
        cls,
        text: str,
        key: str,
    ) -> bool:

        if not text or not key:

            return False


        if cls._is_ascii_token(
            key
        ):

            pattern = (
                rf"(?<![A-Za-z0-9])"
                rf"{re.escape(key)}"
                rf"(?![A-Za-z0-9])"
            )


            return bool(
                re.search(
                    pattern,
                    text,
                )
            )


        return (
            key
            in
            text
        )


    @classmethod
    def _replace_many(
        cls,
        text: str,
        mapping: dict[
            str,
            str,
        ],
    ) -> str:

        """
        한 번 가명화된 문자열이
        뒤쪽 replace 규칙에 의해 다시 변형되는
        cascading replacement를 방지한다.
        """

        if text is None:

            return ""


        result = str(
            text
        )


        keys = sorted(
            mapping.keys(),
            key=len,
            reverse=True,
        )


        replacements = {}


        for index, key in enumerate(
            keys
        ):

            if not key:

                continue


            placeholder = (
                f"__ENTITY_REPLACE_{index}__"
            )


            replaced = False


            if cls._is_ascii_token(
                key
            ):

                pattern = (
                    rf"(?<![A-Za-z0-9])"
                    rf"{re.escape(key)}"
                    rf"(?![A-Za-z0-9])"
                )


                result, count = (
                    re.subn(
                        pattern,
                        placeholder,
                        result,
                    )
                )


                replaced = (
                    count
                    >
                    0
                )


            else:

                if (
                    key
                    in
                    result
                ):

                    result = (
                        result.replace(
                            key,
                            placeholder,
                        )
                    )


                    replaced = True


            if replaced:

                replacements[
                    placeholder
                ] = mapping[
                    key
                ]


        for (
            placeholder,
            replacement,
        ) in replacements.items():

            result = (
                result.replace(
                    placeholder,
                    replacement,
                )
            )


        return result


    # =====================================================
    # 사용자 가명 → 실제 이름
    #
    # Retrieval / 검색용
    # =====================================================

    def to_real_name(
        self,
        text: str,
    ) -> str:

        """
        예:

        드래곤전자 전망 어때?
        →
        삼성전자 전망 어때?

        기타 비상장/해외기업 가명도
        canonical 실제 이름으로 복원한다.
        """

        return (
            self._replace_many(
                text=
                    text,

                mapping=
                    self.entity_alias_to_real,
            )
        )


    # =====================================================
    # 실제 기업명 / 약칭 → 사용자용 가명
    #
    # 최종 사용자 노출용
    # =====================================================

    def to_alias_name(
        self,
        text: str,
    ) -> str:

        """
        예:

        삼성전자와 네이버 관련 뉴스
        →
        드래곤전자와 NEVER 관련 뉴스

        모든 등록된
        기업 / 금융회사 / 브랜드에 적용된다.
        """

        return (
            self._replace_many(
                text=
                    text,

                mapping=
                    self.variant_to_alias,
            )
        )


    # =====================================================
    # 게임에서 거래 가능한 Top10 검색
    # =====================================================

    def find_mentioned_stocks(
        self,
        text: str,
    ) -> list[str]:

        """
        사용자 질문에 포함된
        서비스명 / 실제 종목명 / 등록된 약칭을 찾아

        실제 Top10 종목명 리스트로 반환한다.

        예:

        "드래곤전자랑 NEVER 비교해줘"

        →
        ["삼성전자", "NAVER"]
        """

        found = []


        for _, row in (
            self.stock_df
            .iterrows()
        ):

            real_name = (
                str(
                    row[
                        "real_name"
                    ]
                )
                .strip()
            )


            alias_name = (
                str(
                    row[
                        "alias_name"
                    ]
                )
                .strip()
            )


            candidates = {
                real_name,
                alias_name,
            }


            # 해당 stock의 variant 추가
            entity_rows = (
                self.entity_df[
                    self.entity_df[
                        "canonical_name"
                    ]
                    ==
                    real_name
                ]
            )


            for variant in (
                entity_rows[
                    "variant"
                ]
                .tolist()
            ):

                variant = (
                    str(
                        variant
                    )
                    .strip()
                )


                if variant:

                    candidates.add(
                        variant
                    )


            if any(
                self._contains_key(
                    text,
                    candidate,
                )

                for candidate
                in candidates
            ):

                found.append(
                    real_name
                )


        # 순서 유지 중복 제거
        return list(
            dict.fromkeys(
                found
            )
        )