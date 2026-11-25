-- 사용자 지갑(현금 잔액). user_id 당 1행. 온보딩 완료 시 잔액 0원으로 생성된다.
-- 현금은 게임 플레이(수익)로만 적립되며, 초기 자본은 지급하지 않는다.
CREATE TABLE wallets (
                         user_id    BIGINT       NOT NULL REFERENCES users (user_id),
                         balance    BIGINT       NOT NULL,
                         created_at TIMESTAMPTZ  NOT NULL,
                         updated_at TIMESTAMPTZ  NOT NULL,
                         PRIMARY KEY (user_id)
);
