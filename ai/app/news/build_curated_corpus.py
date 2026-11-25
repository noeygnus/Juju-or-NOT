from __future__ import annotations

import json
from pathlib import Path

import pandas as pd


# =========================================================
# Path
# =========================================================

ROOT_DIR = (
    Path(__file__)
    .resolve()
    .parents[2]
)


CURATED_DIR = (
    ROOT_DIR
    / "data"
    / "curated_news"
)


OUTPUT_DIR = (
    ROOT_DIR
    / "data"
    / "news"
    / "corpus"
)


OUTPUT_PATH = (
    OUTPUT_DIR
    / "curated_news_corpus.csv"
)


# =========================================================
# Build Curated Corpus
# =========================================================

def build_curated_corpus():

    rows = []

    seen_news_ids = set()


    json_files = sorted(
        CURATED_DIR.glob(
            "*.json"
        )
    )


    print(
        "[CURATED JSON COUNT]",
        len(json_files)
    )


    for json_path in json_files:


        with open(
            json_path,
            "r",
            encoding="utf-8",
        ) as f:

            data = json.load(f)


        game_date = (
            data.get(
                "game_date",
                "",
            )
        )


        source_date = (
            data.get(
                "source_date",
                "",
            )
        )


        for issue in data.get(
            "issues",
            [],
        ):

            issue_rank = (
                issue.get(
                    "issue_rank",
                    "",
                )
            )


            issue_title = (
                issue.get(
                    "representative_title",
                    "",
                )
            )


            for article in issue.get(
                "articles",
                [],
            ):


                news_id = (
                    article.get(
                        "news_id",
                        "",
                    )
                )

                matched_keywords = (
                    article.get(
                        "matched_keywords",
                        []
                    )
                )


                keyword_text = ",".join(
                    matched_keywords
                )


                if not news_id:
                    continue


                # -----------------------------------------
                # 중복 기사 제거
                # -----------------------------------------

                if news_id in seen_news_ids:
                    continue


                seen_news_ids.add(
                    news_id
                )


                title = (
                    article.get(
                        "original_title",
                        "",
                    )
                )


                body_snippet = (
                    article.get(
                        "body_snippet",
                        "",
                    )
                )


                publisher = (
                    article.get(
                        "publisher",
                        "",
                    )
                )


                original_url = (
                    article.get(
                        "original_url",
                        "",
                    )
                )


                news_date = (
                    article.get(
                        "published_date",
                        "",
                    )
                )


                # -----------------------------------------
                # BGE-M3 embedding input
                # 기존 retrieval_text 구조와 유사하게 구성
                # -----------------------------------------

                retrieval_text = (
                    f"이슈: {issue_title}\n\n"
                    f"기사 제목: {title}\n\n"
                    f"관련 키워드: {keyword_text}\n\n"
                    f"기사 내용: {body_snippet}"
                )


                rows.append(

                    {

                        # ================================
                        # 기존 metadata 호환
                        # ================================

                        "news_id":
                            news_id,

                        "news_date":
                            news_date,

                        "publisher":
                            publisher,

                        "title":
                            title,


                        "category_1":
                            "",

                        "category_2":
                            "",

                        "category_3":
                            "",


                        "persons":
                            "",

                        "locations":
                            "",


                        # stock filter 호환용
                        # 현재 Curated JSON에는
                        # organizations 정보가 없으므로
                        # keyword 기반 저장
                        "organizations":
                            keyword_text,


                        "feature_terms":
                            keyword_text,


                        "body_snippet":
                            body_snippet,

                        "original_url":
                            original_url,


                        "search_groups":
                            "CURATED",


                        "analysis_excluded":
                            False,


                        # ================================
                        # Curated 추가 정보
                        # ================================

                        "game_date":
                            game_date,

                        "source_date":
                            source_date,

                        "issue_rank":
                            issue_rank,

                        "issue_title":
                            issue_title,


                        # ================================
                        # Embedding 입력
                        # ================================

                        "retrieval_text":
                            retrieval_text,

                    }

                )


    df = pd.DataFrame(
        rows
    )


    if len(df) == 0:

        raise ValueError(
            "Curated corpus 생성 결과가 없습니다."
        )


    # embedding index
    df[
        "embedding_row"
    ] = range(
        len(df)
    )


    # =====================================================
    # Column order
    # =====================================================

    columns = [

        # 기존 metadata
        "news_id",
        "news_date",
        "publisher",
        "title",

        "category_1",
        "category_2",
        "category_3",

        "persons",
        "locations",
        "organizations",
        "feature_terms",

        "body_snippet",
        "original_url",

        "search_groups",
        "analysis_excluded",

        "retrieval_text",

        # Curated 정보
        "game_date",
        "source_date",
        "issue_rank",
        "issue_title",

        # embedding
        "embedding_row",

    ]


    df = df[
        columns
    ]


    OUTPUT_DIR.mkdir(
        parents=True,
        exist_ok=True,
    )


    df.to_csv(
        OUTPUT_PATH,
        index=False,
        encoding="utf-8-sig",
    )


    print()
    print(
        "[CURATED CORPUS COMPLETE]"
    )

    print(
        "saved =",
        OUTPUT_PATH,
    )

    print(
        "article_count =",
        len(df),
    )

    print(
        "unique_news_id =",
        df["news_id"].nunique(),
    )


    print()
    print(
        "[COLUMN CHECK]"
    )

    print(
        list(df.columns)
    )


    return df



# =========================================================
# Main
# =========================================================

if __name__ == "__main__":

    build_curated_corpus()
