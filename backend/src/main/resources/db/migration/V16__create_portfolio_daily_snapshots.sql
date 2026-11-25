-- 유저별 "하루" 투자 성과 스냅샷. (snapshot_date, user_id) 당 1행.
-- 랭킹 스케줄러가 1시간 주기로 "오늘" 행을 재계산해 upsert 하며(과거 행은 확정되어 변하지 않는다),
-- 이 일별 이력이 누적 성과 계산의 원천이 된다:
--   누적 수익률 = Π(1 + 일별수익률) - 1   (Time-Weighted Return, 자본 유입 영향 제거)
--   누적 손익금 = Σ(일별 손익금)
--
-- total_asset       = 현금 잔액 + Σ(보유수량 × 현재가)          (스냅샷 시점 총자산)
-- daily_pnl         = total_asset - 전일 total_asset - 당일 코인 유입액  (당일 순수 주식 손익)
-- daily_return_rate = daily_pnl / 전일 total_asset × 100        (당일 주식 수익률 %)
--   * 당일 코인 유입(GAME_REWARD)은 외부 자본 유입으로 취급해 분자에서 제외한다.
--     이래야 "게임을 많이 한 사람"과 "투자를 잘한 사람"이 분리 평가된다.
CREATE TABLE portfolio_daily_snapshots (
                        snapshot_date     DATE           NOT NULL,
                        user_id           BIGINT         NOT NULL REFERENCES users (user_id),
                        total_asset       BIGINT         NOT NULL,
                        daily_pnl         BIGINT         NOT NULL,
                        daily_return_rate NUMERIC(19, 4) NOT NULL,
                        created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
                        updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
                        PRIMARY KEY (snapshot_date, user_id)
);

-- 누적 성과 계산 시 특정 유저의 일별 이력 전체를 날짜순으로 훑기 위한 인덱스.
CREATE INDEX idx_portfolio_daily_snapshots_user_id ON portfolio_daily_snapshots (user_id);
