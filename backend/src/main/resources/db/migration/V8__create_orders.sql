-- 매수/매도 주문. order_id(UUID, 클라이언트 생성)를 PK 로 하여 멱등성을 보장한다.
-- 접수 시 status=ACCEPTED 로 기록되며, 이후 비동기 체결 결과로 FILLED/REJECTED 로 전이된다.
-- price 는 접수 시점의 시장가 스냅샷이며, 최종 체결가는 체결 단계에서 다시 결정된다.
CREATE TABLE orders (
                        order_id   UUID         NOT NULL,
                        user_id    BIGINT       NOT NULL REFERENCES users (user_id),
                        stock_id   BIGINT       NOT NULL REFERENCES stocks (stock_id),
                        side       VARCHAR(4)   NOT NULL,
                        quantity   BIGINT       NOT NULL,
                        price      BIGINT       NOT NULL,
                        status     VARCHAR(20)  NOT NULL,
                        created_at TIMESTAMPTZ  NOT NULL,
                        updated_at TIMESTAMPTZ  NOT NULL,
                        PRIMARY KEY (order_id)
);

CREATE INDEX idx_orders_user_id ON orders (user_id);
