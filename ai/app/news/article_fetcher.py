from __future__ import annotations

import re

import httpx
import trafilatura


class ArticleFetcher:

    def __init__(
        self,
        timeout: float = 10.0,
        max_chars: int = 5000,
    ):
        self.timeout = timeout
        self.max_chars = max_chars

        self.headers = {
            "User-Agent": (
                "Mozilla/5.0 "
                "(Windows NT 10.0; Win64; x64) "
                "AppleWebKit/537.36 "
                "(KHTML, like Gecko) "
                "Chrome/120.0 Safari/537.36"
            )
        }

    # =========================================================
    # 동적 콘텐츠 정제
    # =========================================================

    def _clean_dynamic_content(
        self,
        text: str,
    ) -> str:
        """
        기사 페이지에서 현재 시점 기준으로
        동적으로 붙을 가능성이 있는 주가 정보를 제거한다.

        예:
        삼성전자(252,000원 ▼9,000 -3.45%)
        SK하이닉스(1,627,000원 ▲10,000 +2.10%)
        """

        # -----------------------------------------------------
        # 회사명(현재가 등락폭 등락률) 형태 제거
        # -----------------------------------------------------

        text = re.sub(
            r"[가-힣A-Za-z0-9&.\-]+"
            r"\("
            r"[\d,]+원"
            r"\s*[▲▼△▽]?"
            r"\s*[\d,]*"
            r"\s*[+-]?\d+(?:\.\d+)?%"
            r"\)",
            "",
            text,
        )

        # -----------------------------------------------------
        # 여러 공백 정리
        # -----------------------------------------------------

        text = re.sub(
            r"[ \t]+",
            " ",
            text,
        )

        # -----------------------------------------------------
        # 불필요하게 많은 줄바꿈 정리
        # -----------------------------------------------------

        text = re.sub(
            r"\n{3,}",
            "\n\n",
            text,
        )

        return text.strip()

    # =========================================================
    # 기사 본문 Fetch
    # =========================================================

    def fetch(
        self,
        url: str,
    ) -> str | None:
        """
        기사 URL에 접속해서 기사 본문을 추출한다.

        성공:
            정제된 기사 본문 반환

        실패:
            None 반환
        """

        if not url:
            return None

        try:

            # =================================================
            # 1. HTML 요청
            # =================================================

            response = httpx.get(
                url,
                headers=self.headers,
                timeout=self.timeout,
                follow_redirects=True,
            )

            response.raise_for_status()

            html = response.text

            if not html:

                print(
                    "[FETCH ERROR] HTML이 비어 있습니다."
                )

                return None

            # =================================================
            # 2. 기사 본문 추출
            # =================================================

            article_text = trafilatura.extract(
                html,
                include_comments=False,
                include_tables=False,
                include_links=False,
                include_images=False,
                favor_precision=True,
            )

            if not article_text:

                print(
                    "[FETCH ERROR] "
                    "기사 본문을 추출하지 못했습니다."
                )

                return None

            # =================================================
            # 3. 기본 정제
            # =================================================

            article_text = article_text.strip()

            # =================================================
            # 4. 동적 콘텐츠 제거
            # =================================================

            article_text = (
                self._clean_dynamic_content(
                    article_text
                )
            )

            # =================================================
            # 5. 최대 길이 제한
            # =================================================

            if len(article_text) > self.max_chars:

                article_text = article_text[
                    :self.max_chars
                ]

            # =================================================
            # 6. 반환
            # =================================================

            return article_text

        # =====================================================
        # HTTP Status Error
        # =====================================================

        except httpx.HTTPStatusError as e:

            print(
                "[HTTP STATUS ERROR]",
                e.response.status_code,
                url,
            )

        # =====================================================
        # Network Error
        # =====================================================

        except httpx.RequestError as e:

            print(
                "[REQUEST ERROR]",
                repr(e),
            )

        # =====================================================
        # Etc.
        # =====================================================

        except Exception as e:

            print(
                "[ARTICLE FETCH ERROR]",
                repr(e),
            )

        return None