CREATE TABLE holdings (
                          user_id       BIGINT       NOT NULL REFERENCES users (user_id),
                          stock_id      BIGINT       NOT NULL REFERENCES stocks (stock_id),
                          quantity      BIGINT       NOT NULL,
                          average_price BIGINT       NOT NULL,
                          created_at    TIMESTAMPTZ  NOT NULL,
                          updated_at    TIMESTAMPTZ  NOT NULL,
                          PRIMARY KEY (user_id, stock_id)
);