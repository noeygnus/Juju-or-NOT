from __future__ import annotations

import re
from typing import Any


class GameDataHandler:

    """
    GAME_DATA Route Handler

    역할
    -------------------------------------------------------
    - BE에서 전달한 포트폴리오 / 거래 / 시장 데이터를 조회
    - 사용자 질문에서 어떤 값을 원하는지 판별
    - BE가 계산한 값을 그대로 설명
    - 평단, 수익률, 손익 등을 직접 계산하지 않음

    지원 질문 예시
    -------------------------------------------------------
    - 내 샘송전자 평균 매수가 얼마야?
    - 내가 샘송전자 몇 주 갖고 있어?
    - 내 샘송전자 수익률 얼마야?
    - 내 샘송전자 손익 얼마야?
    - 내 샘송전자 평가금액 얼마야?
    - 샘송전자 현재가 얼마야?
    - 내 현금 얼마 남았어?
    - 샘송전자 거래 내역 보여줘
    - 샘송전자 지금 거래 가능해?
    """

    # =====================================================
    # 1. Query Intent Pattern
    # =====================================================

    FIELD_PATTERNS = {

        # -------------------------------------------------
        # Portfolio
        # -------------------------------------------------

        "avg_buy_price": [
            r"평단",
            r"평균\s*매수가",
            r"평균\s*매입가",
            r"평균매수가",
            r"평균매입가",
        ],

        "quantity": [
            r"몇\s*주",
            r"보유\s*수량",
            r"보유수량",
            r"보유\s*주식",
            r"몇주",
        ],

        "return_rate": [
            r"수익률",
            r"수익율",
            r"수익\s*퍼센트",
        ],

        "profit_loss": [
            r"평가\s*손익",
            r"평가손익",
            r"손익",
            r"손실",
            r"얼마\s*벌",
            r"얼마\s*잃",
        ],

        "evaluation_amount": [
            r"평가\s*금액",
            r"평가금액",
            r"평가액",
        ],

        # -------------------------------------------------
        # Market
        # -------------------------------------------------

        "current_price": [
            r"현재가",
            r"현재\s*가격",
            r"지금\s*가격",
            r"주가\s*얼마",
            r"가격\s*얼마",
        ],

        "tradable": [
            r"거래\s*가능",
            r"매수\s*가능",
            r"매도\s*가능",
            r"살\s*수\s*있",
            r"팔\s*수\s*있",
        ],

        "market_status": [
            r"장\s*열",
            r"장\s*닫",
            r"시장\s*상태",
            r"거래\s*시간",
        ],

        # -------------------------------------------------
        # User Cash
        # -------------------------------------------------

        "cash": [
            r"현금",
            r"잔액",
            r"예수금",
            r"보유\s*금액",
            r"남은\s*돈",
            r"게임\s*머니",
            r"게임\s*코인",
        ],

        # -------------------------------------------------
        # Trade
        # -------------------------------------------------

        "trade_history": [
            r"거래\s*내역",
            r"거래내역",
            r"매수\s*내역",
            r"매도\s*내역",
            r"언제\s*샀",
            r"언제\s*팔",
        ],
    }


    # =====================================================
    # 2. Public Method
    # =====================================================

    def answer(
        self,
        query: str,
        game_data: dict,
    ) -> dict:

        if not game_data:

            return self._error_response(
                status="NO_GAME_DATA",
                answer=(
                    "현재 게임 데이터를 "
                    "불러올 수 없습니다."
                ),
            )


        # =================================================
        # 사용자가 어떤 값을 원하는지 판별
        # =================================================

        field = (
            self._detect_field(
                query
            )
        )


        if field is None:

            return self._error_response(
                status="UNSUPPORTED_QUERY",
                answer=(
                    "현재는 보유수량, 평균 매수가, "
                    "수익률, 손익, 평가금액, 현재가, "
                    "현금 및 거래 내역을 확인할 수 있습니다."
                ),
            )


        # =================================================
        # Cash는 종목 필요 없음
        # =================================================

        if field == "cash":

            return (
                self._answer_cash(
                    game_data
                )
            )


        # =================================================
        # Trade History
        # =================================================

        if field == "trade_history":

            return (
                self._answer_trade_history(
                    query=query,
                    game_data=game_data,
                )
            )


        # =================================================
        # Market Status는 종목이 없어도 가능
        # =================================================

        if field == "market_status":

            return (
                self._answer_market_status(
                    game_data
                )
            )


        # =================================================
        # 종목 탐색
        # =================================================

        stock = (
            self._find_stock(
                query=query,
                game_data=game_data,
            )
        )


        if stock is None:

            return self._error_response(
                status="STOCK_NOT_FOUND",
                answer=(
                    "질문에서 확인할 종목을 "
                    "찾지 못했습니다."
                ),
            )


        # =================================================
        # Portfolio
        # =================================================

        if field in {
            "avg_buy_price",
            "quantity",
            "return_rate",
            "profit_loss",
            "evaluation_amount",
        }:

            return (
                self._answer_portfolio(
                    field=field,
                    stock=stock,
                )
            )


        # =================================================
        # Market
        # =================================================

        if field in {
            "current_price",
            "tradable",
        }:

            return (
                self._answer_market(
                    field=field,
                    stock=stock,
                    game_data=game_data,
                )
            )


        return self._error_response(
            status="UNSUPPORTED_QUERY",
            answer=(
                "현재 지원하지 않는 "
                "GAME_DATA 질문입니다."
            ),
        )


    # =====================================================
    # 3. Query Field Detection
    # =====================================================

    def _detect_field(
        self,
        query: str,
    ) -> str | None:

        query = (
            str(query)
            .strip()
            .lower()
        )


        # -------------------------------------------------
        # Pattern 순서가 중요함
        #
        # 평단 → quantity → 수익률 ...
        # -------------------------------------------------

        for field, patterns in (
            self.FIELD_PATTERNS.items()
        ):

            for pattern in patterns:

                if re.search(
                    pattern,
                    query,
                    flags=re.IGNORECASE,
                ):

                    return field


        return None


    # =====================================================
    # 4. 모든 종목 후보 수집
    #
    # portfolio + market + trades에서 종목명 확인
    # =====================================================

    @staticmethod
    def _collect_stock_candidates(
        game_data: dict,
    ) -> list[dict]:

        candidates = []
        seen_codes = set()


        # =================================================
        # Portfolio
        # =================================================

        for item in (
            game_data.get(
                "portfolio",
                []
            )
            or []
        ):

            stock_code = (
                item.get(
                    "stock_code"
                )
            )


            if stock_code not in seen_codes:

                candidates.append(
                    item
                )

                if stock_code:

                    seen_codes.add(
                        stock_code
                    )


        # =================================================
        # Market
        # =================================================

        market_data = (
            game_data.get(
                "market",
                []
            )
            or []
        )


        # market가 dict 하나로 올 수도 있음
        if isinstance(
            market_data,
            dict,
        ):

            market_data = [
                market_data
            ]


        for item in market_data:

            stock_code = (
                item.get(
                    "stock_code"
                )
            )


            if stock_code not in seen_codes:

                candidates.append(
                    item
                )

                if stock_code:

                    seen_codes.add(
                        stock_code
                    )


        return candidates


    # =====================================================
    # 5. 질문에서 종목 찾기
    #
    # stock_code
    # real_name
    # display_name
    # 모두 지원
    # =====================================================

    def _find_stock(
        self,
        query: str,
        game_data: dict,
    ) -> dict | None:

        query_lower = (
            str(query)
            .lower()
        )


        candidates = (
            self._collect_stock_candidates(
                game_data
            )
        )


        for stock in candidates:

            names = [
                stock.get(
                    "stock_code"
                ),

                stock.get(
                    "real_name"
                ),

                stock.get(
                    "display_name"
                ),
            ]


            for name in names:

                if not name:

                    continue


                if (
                    str(name).lower()
                    in query_lower
                ):

                    return self._merge_stock_data(
                        stock=stock,
                        game_data=game_data,
                    )


        # -------------------------------------------------
        # 보유 종목이 정확히 하나일 경우
        #
        # "내 평단 얼마야?"처럼 종목명을 생략한 질문 지원
        # -------------------------------------------------

        portfolio = (
            game_data.get(
                "portfolio",
                []
            )
            or []
        )


        if len(portfolio) == 1:

            return self._merge_stock_data(
                stock=portfolio[0],
                game_data=game_data,
            )


        return None


    # =====================================================
    # 6. Portfolio + Market 값 병합
    #
    # 계산하지 않고 동일 종목 데이터를 합쳐서 조회만 함
    # =====================================================

    @staticmethod
    def _merge_stock_data(
        stock: dict,
        game_data: dict,
    ) -> dict:

        merged = (
            stock.copy()
        )


        stock_code = (
            stock.get(
                "stock_code"
            )
        )


        market_data = (
            game_data.get(
                "market",
                []
            )
            or []
        )


        if isinstance(
            market_data,
            dict,
        ):

            market_data = [
                market_data
            ]


        for market_stock in (
            market_data
        ):

            if (
                stock_code
                and
                market_stock.get(
                    "stock_code"
                )
                ==
                stock_code
            ):

                # market 값으로 조회 가능한 필드 추가
                for key, value in (
                    market_stock.items()
                ):

                    if value is not None:

                        merged[
                            key
                        ] = value


                break


        return merged


    # =====================================================
    # 7. Portfolio 응답
    # =====================================================

    def _answer_portfolio(
        self,
        field: str,
        stock: dict,
    ) -> dict:

        display_name = (
            self._stock_display_name(
                stock
            )
        )


        # =================================================
        # 평균 매수가
        # =================================================

        if field == "avg_buy_price":

            value = (
                stock.get(
                    "avg_buy_price"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 {display_name}의 "
                f"평균 매수가는 "
                f"{self._format_money(value)}입니다."
            )


        # =================================================
        # 보유수량
        # =================================================

        elif field == "quantity":

            value = (
                stock.get(
                    "quantity"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 {display_name}을 "
                f"{self._format_number(value)}주 "
                f"보유하고 있습니다."
            )


        # =================================================
        # 수익률
        # =================================================

        elif field == "return_rate":

            value = (
                stock.get(
                    "return_rate"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 {display_name}의 "
                f"수익률은 "
                f"{self._format_percent(value)}입니다."
            )


        # =================================================
        # 평가손익
        # =================================================

        elif field == "profit_loss":

            value = (
                stock.get(
                    "profit_loss"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 {display_name}의 "
                f"평가손익은 "
                f"{self._format_money(value)}입니다."
            )


        # =================================================
        # 평가금액
        # =================================================

        elif field == "evaluation_amount":

            value = (
                stock.get(
                    "evaluation_amount"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 {display_name}의 "
                f"평가금액은 "
                f"{self._format_money(value)}입니다."
            )


        else:

            return self._error_response(
                status="UNSUPPORTED_QUERY",
                answer=(
                    "지원하지 않는 포트폴리오 "
                    "질문입니다."
                ),
            )


        return {
            "status":
                "OK",

            "sub_route":
                "PORTFOLIO",

            "answer":
                answer,

            "sources":
                [],

            "data": {
                "stock_code":
                    stock.get(
                        "stock_code"
                    ),

                "display_name":
                    display_name,

                field:
                    value,
            },
        }


    # =====================================================
    # 8. Cash
    # =====================================================

    def _answer_cash(
        self,
        game_data: dict,
    ) -> dict:

        cash = (
            game_data.get(
                "cash"
            )
        )


        if cash is None:

            return self._error_response(
                status="NO_DATA",
                answer=(
                    "현재 현금 잔액 정보를 "
                    "확인할 수 없습니다."
                ),
            )


        return {
            "status":
                "OK",

            "sub_route":
                "CASH",

            "answer":
                (
                    "현재 사용 가능한 현금은 "
                    f"{self._format_money(cash)}입니다."
                ),

            "sources":
                [],

            "data": {
                "cash":
                    cash,
            },
        }


    # =====================================================
    # 9. Market Data
    # =====================================================

    def _answer_market(
        self,
        field: str,
        stock: dict,
        game_data: dict,
    ) -> dict:

        display_name = (
            self._stock_display_name(
                stock
            )
        )


        # =================================================
        # 현재가
        # =================================================

        if field == "current_price":

            value = (
                stock.get(
                    "current_price"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            answer = (
                f"현재 게임 시점의 "
                f"{display_name} 가격은 "
                f"{self._format_money(value)}입니다."
            )


        # =================================================
        # 거래 가능 여부
        # =================================================

        elif field == "tradable":

            value = (
                stock.get(
                    "tradable"
                )
            )


            if value is None:

                return self._no_data(
                    field=field,
                    stock=stock,
                )


            if value:

                answer = (
                    f"현재 {display_name}은 "
                    "거래 가능한 상태입니다."
                )

            else:

                answer = (
                    f"현재 {display_name}은 "
                    "거래할 수 없는 상태입니다."
                )


        else:

            return self._error_response(
                status="UNSUPPORTED_QUERY",
                answer=(
                    "지원하지 않는 시장 데이터 "
                    "질문입니다."
                ),
            )


        return {
            "status":
                "OK",

            "sub_route":
                "MARKET",

            "answer":
                answer,

            "sources":
                [],

            "data": {
                "game_date":
                    game_data.get(
                        "game_date"
                    ),

                "stock_code":
                    stock.get(
                        "stock_code"
                    ),

                "display_name":
                    display_name,

                field:
                    value,
            },
        }


    # =====================================================
    # 10. Market Status
    # =====================================================

    def _answer_market_status(
        self,
        game_data: dict,
    ) -> dict:

        market_status = (
            game_data.get(
                "market_status"
            )
        )


        if market_status is None:

            return self._error_response(
                status="NO_DATA",
                answer=(
                    "현재 시장 상태 정보를 "
                    "확인할 수 없습니다."
                ),
            )


        normalized = (
            str(market_status)
            .strip()
            .upper()
        )


        status_text_map = {
            "OPEN":
                "장이 열려 있습니다.",

            "TRADING":
                "장이 열려 있습니다.",

            "CLOSED":
                "장이 종료된 상태입니다.",

            "PRE_OPEN":
                "장 시작 전입니다.",
        }


        answer = (
            status_text_map.get(
                normalized,
                (
                    "현재 시장 상태는 "
                    f"{market_status}입니다."
                ),
            )
        )


        return {
            "status":
                "OK",

            "sub_route":
                "MARKET",

            "answer":
                answer,

            "sources":
                [],

            "data": {
                "game_date":
                    game_data.get(
                        "game_date"
                    ),

                "market_status":
                    market_status,
            },
        }


    # =====================================================
    # 11. Trade History
    # =====================================================

    def _answer_trade_history(
        self,
        query: str,
        game_data: dict,
    ) -> dict:

        trades = (
            game_data.get(
                "trades",
                []
            )
            or []
        )


        if not trades:

            return self._error_response(
                status="NO_DATA",
                answer=(
                    "현재 확인할 수 있는 "
                    "거래 내역이 없습니다."
                ),
            )


        # =================================================
        # 질문에 종목명이 있으면 해당 종목만 필터
        # =================================================

        stock = (
            self._find_stock(
                query=query,
                game_data=game_data,
            )
        )


        selected_trades = (
            trades
        )


        display_name = None


        if stock is not None:

            stock_code = (
                stock.get(
                    "stock_code"
                )
            )


            display_name = (
                self._stock_display_name(
                    stock
                )
            )


            selected_trades = [
                trade

                for trade in trades

                if (
                    trade.get(
                        "stock_code"
                    )
                    ==
                    stock_code
                )
            ]


        if not selected_trades:

            return self._error_response(
                status="NO_DATA",
                answer=(
                    "해당 종목의 거래 내역을 "
                    "확인할 수 없습니다."
                ),
            )


        # -------------------------------------------------
        # PoC에서는 거래 건수/평균 등을 새로 계산하지 않음.
        # BE에서 받은 거래 내역을 그대로 반환.
        # -------------------------------------------------

        if display_name:

            answer = (
                f"{display_name}의 거래 내역을 "
                "확인했습니다."
            )

        else:

            answer = (
                "현재 저장된 거래 내역을 "
                "확인했습니다."
            )


        return {
            "status":
                "OK",

            "sub_route":
                "TRADE_HISTORY",

            "answer":
                answer,

            "sources":
                [],

            "data": {
                "stock_code":
                    (
                        stock.get(
                            "stock_code"
                        )
                        if stock
                        else None
                    ),

                "display_name":
                    display_name,

                "trades":
                    selected_trades,
            },
        }


    # =====================================================
    # 12. No Data
    # =====================================================

    def _no_data(
        self,
        field: str,
        stock: dict,
    ) -> dict:

        display_name = (
            self._stock_display_name(
                stock
            )
        )


        return {
            "status":
                "NO_DATA",

            "sub_route":
                None,

            "answer":
                (
                    f"{display_name}의 해당 정보를 "
                    "현재 게임 데이터에서 "
                    "확인할 수 없습니다."
                ),

            "sources":
                [],

            "data": {
                "stock_code":
                    stock.get(
                        "stock_code"
                    ),

                "display_name":
                    display_name,

                "requested_field":
                    field,
            },
        }


    # =====================================================
    # 13. Error Response
    # =====================================================

    @staticmethod
    def _error_response(
        status: str,
        answer: str,
    ) -> dict:

        return {
            "status":
                status,

            "sub_route":
                None,

            "answer":
                answer,

            "sources":
                [],

            "data":
                None,
        }


    # =====================================================
    # 14. Stock Display Name
    # =====================================================

    @staticmethod
    def _stock_display_name(
        stock: dict,
    ) -> str:

        return (
            stock.get(
                "display_name"
            )
            or
            stock.get(
                "real_name"
            )
            or
            stock.get(
                "stock_code"
            )
            or
            "해당 종목"
        )


    # =====================================================
    # 15. Formatting
    #
    # 값을 새로 계산하지 않고
    # 전달받은 숫자의 표시 형식만 변경
    # =====================================================

    @staticmethod
    def _format_number(
        value: Any,
    ) -> str:

        if isinstance(
            value,
            int,
        ):

            return (
                f"{value:,}"
            )


        if isinstance(
            value,
            float,
        ):

            if value.is_integer():

                return (
                    f"{int(value):,}"
                )


            return (
                f"{value:,}"
            )


        return str(
            value
        )


    def _format_money(
        self,
        value: Any,
    ) -> str:

        return (
            f"{self._format_number(value)}원"
        )


    @staticmethod
    def _format_percent(
        value: Any,
    ) -> str:

        return (
            f"{value}%"
        )