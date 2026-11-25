from __future__ import annotations

from pathlib import Path

import pandas as pd


ROOT_DIR = Path(__file__).resolve().parents[3]

DATA_PATH = (
    ROOT_DIR
    / "data"
    / "knowledge"
    / "temporal"
    / "temporal_knowledge.csv"
)


class TemporalKnowledgeRetriever:

    def __init__(self):

        self.df = pd.read_csv(
            DATA_PATH,
            parse_dates=[
                "published_date",
                "effective_from",
                "effective_to",
            ],
        )


    # =====================================================
    # 1. GAME DATE까지 공개된 정보만 추출
    # =====================================================

    def _get_visible_rows(
        self,
        topic: str,
        knowledge_cutoff: str,
    ) -> pd.DataFrame:

        knowledge_cutoff = pd.Timestamp(
            knowledge_cutoff
        )

        df = self.df.copy()


        # -------------------------------------------------
        # GAME DATE까지 공개된 정보만 사용
        # -------------------------------------------------

        df = df[
            df["published_date"]
            <= knowledge_cutoff
        ]


        # -------------------------------------------------
        # Topic
        # -------------------------------------------------

        df = df[
            df["topic"]
            == topic
        ]


        return (
            df.sort_values(
                "effective_from"
            )
            .reset_index(
                drop=True
            )
        )


    # =====================================================
    # 2. 현재 GAME DATE의 값
    # =====================================================

    def get_current_value(
        self,
        topic: str,
        game_date: str,
    ) -> pd.DataFrame:

        return self.get_value_at_date(
            topic=topic,
            target_date=game_date,
            knowledge_cutoff=game_date,
        )


    # =====================================================
    # 3. 특정 날짜의 값
    #
    # target_date:
    # 사용자가 실제로 묻는 날짜
    #
    # knowledge_cutoff:
    # 현재 GAME DATE
    #
    # 중요:
    # 미래 날짜를 물었을 경우
    # 현재 정책을 미래까지 임의로 연장하지 않음.
    #
    # GAME DATE 이전에 이미 공식 발표된
    # "미래 시행 정보"가 있는 경우만 반환.
    # =====================================================

    def get_value_at_date(
        self,
        topic: str,
        target_date: str,
        knowledge_cutoff: str,
    ) -> pd.DataFrame:

        target_date = pd.Timestamp(
            target_date
        )

        knowledge_cutoff = pd.Timestamp(
            knowledge_cutoff
        )


        df = self._get_visible_rows(
            topic=topic,
            knowledge_cutoff=knowledge_cutoff,
        )


        if df.empty:
            return pd.DataFrame()


        # =================================================
        # 3-1. 현재/과거 날짜
        # =================================================

        if target_date <= knowledge_cutoff:

            df = df[
                (
                    df["effective_from"]
                    <= target_date
                )
                &
                (
                    df["effective_to"].isna()
                    |
                    (
                        df["effective_to"]
                        >= target_date
                    )
                )
            ]


        # =================================================
        # 3-2. 미래 날짜
        #
        # 현재 적용 정책을 미래까지 임의 연장하지 않는다.
        #
        # GAME DATE 이후에 시행될 예정이지만
        # GAME DATE까지 이미 공개된 행만 허용한다.
        # =================================================

        else:

            df = df[
                (
                    df["effective_from"]
                    > knowledge_cutoff
                )
                &
                (
                    df["effective_from"]
                    <= target_date
                )
            ]


        if df.empty:
            return pd.DataFrame()


        # =================================================
        # 3-3. 질문 시점에 가장 가까운 최신 정보
        # =================================================

        return (
            df.sort_values(
                "effective_from",
                ascending=False,
            )
            .head(1)
            .reset_index(
                drop=True
            )
        )


    # =====================================================
    # 4. 기간 조회
    #
    # 예:
    # 2022년 1월 기준금리
    # 2023년 공매도 제도
    # 2024년 증권거래세
    #
    # GAME DATE까지 공개된 정보만 이용한다.
    #
    # 단, 미래 시행 예정 정보가 GAME DATE 전에
    # 공식 발표되어 있다면 그 행은 포함할 수 있다.
    # =====================================================

    def get_values_in_period(
        self,
        topic: str,
        period_start: str,
        period_end: str,
        knowledge_cutoff: str,
    ) -> pd.DataFrame:

        period_start = pd.Timestamp(
            period_start
        )

        period_end = pd.Timestamp(
            period_end
        )

        knowledge_cutoff = pd.Timestamp(
            knowledge_cutoff
        )


        # =================================================
        # 잘못된 기간 방지
        # =================================================

        if period_start > period_end:
            return pd.DataFrame()


        df = self._get_visible_rows(
            topic=topic,
            knowledge_cutoff=knowledge_cutoff,
        )


        if df.empty:
            return pd.DataFrame()


        # =================================================
        # 4-1. 기간 전체가 미래
        #
        # 현재 정책을 미래까지 임의 연장하지 않는다.
        #
        # GAME DATE 이후 시행 예정이면서
        # 이미 발표된 정보만 사용.
        # =================================================

        if period_start > knowledge_cutoff:

            df = df[
                (
                    df["effective_from"]
                    > knowledge_cutoff
                )
                &
                (
                    df["effective_from"]
                    <= period_end
                )
            ]


        # =================================================
        # 4-2. 과거 또는 현재를 포함한 기간
        #
        # period_end까지 적용되는 정보 후보를 가져온다.
        #
        # published_date 필터는 이미 적용되었기 때문에
        # 미래 시행 행이 포함되더라도
        # GAME DATE까지 이미 발표된 정보다.
        # =================================================

        else:

            df = df[
                df["effective_from"]
                <= period_end
            ]


        if df.empty:
            return pd.DataFrame()


        rows = []


        # =================================================
        # 4-3. 기간 시작 시점에 적용되는 값
        # =================================================

        before_start = df[
            df["effective_from"]
            <= period_start
        ]


        if not before_start.empty:

            current_at_start = (
                before_start
                .sort_values(
                    "effective_from",
                    ascending=False,
                )
                .iloc[0]
            )

            rows.append(
                current_at_start
            )


        # =================================================
        # 4-4. 기간 안에서 새로 시행되는 변경사항
        # =================================================

        changes_in_period = df[
            (
                df["effective_from"]
                > period_start
            )
            &
            (
                df["effective_from"]
                <= period_end
            )
        ].sort_values(
            "effective_from"
        )


        for _, row in (
            changes_in_period
            .iterrows()
        ):

            rows.append(
                row
            )


        if not rows:
            return pd.DataFrame()


        # =================================================
        # 4-5. DataFrame 변환 + 중복 제거
        # =================================================

        result = pd.DataFrame(
            rows
        )


        return (
            result
            .drop_duplicates(
                subset=[
                    "knowledge_id"
                ]
            )
            .sort_values(
                "effective_from"
            )
            .reset_index(
                drop=True
            )
        )