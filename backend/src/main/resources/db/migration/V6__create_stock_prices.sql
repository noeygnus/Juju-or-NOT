-- 시세 엔진이 생성하는 게임 1분봉(OHLCV). 게임분당 1행, append-only.
-- 차트 API는 이 완성 1분봉을 묶어 3/15분·1시간·일봉을 집계한다.
-- DAILY_PRICES(KRX 원천 일봉)와는 별개 테이블이며, 차트는 이 테이블만 읽는다.
CREATE TABLE stock_prices (
                              stock_id     BIGINT       NOT NULL REFERENCES stocks (stock_id),
                              minute_at    TIMESTAMPTZ  NOT NULL,   -- 게임 시각 기준 해당 1분봉의 시작 시각(초 절삭)
                              open_price   BIGINT       NOT NULL,
                              high_price   BIGINT       NOT NULL,
                              low_price    BIGINT       NOT NULL,
                              close_price  BIGINT       NOT NULL,
                              volume       BIGINT       NOT NULL,   -- 해당 1분 동안 발생한 거래량(증분, 누적 아님)
                              created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
                              CONSTRAINT pk_stock_prices PRIMARY KEY (stock_id, minute_at)
);
