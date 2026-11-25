-- 랭킹 조회 API가 읽는 hot 읽기 모델. (ranking_date, user_id) 당 1행.
-- 스케줄러가 1시간 주기로 전 활성 유저의 누적 손익금(profit)·누적 수익률(return_rate)을 계산해
-- 각각 내림차순 순위를 미리 매겨 upsert 한다. 조회 API는 이 테이블만 읽어 정렬·페이징·내 순위를 처리한다.
--
-- 지금은 RDB 로 두지만, 이후 Redis Sorted Set 으로 확장할 수 있게 설계했다:
--   score=profit 또는 return_rate, member=user_id 로 두면 ZREVRANK/ZREVRANGE 가 이 조회를 그대로 대체한다.
--   (profit/return_rate 값 컬럼을 함께 저장하는 이유 = 순위뿐 아니라 값도 화면에 표시해야 하기 때문)
--
-- profit           = 누적 주식 손익금(원) = Σ 일별 daily_pnl (= 총자산 - 총 코인 유입액)
-- return_rate      = 누적 투자 수익률(%) = Π(1 + 일별수익률) - 1  (Time-Weighted Return)
-- profit_rank      = profit 내림차순 순위 (1 = 최고)
-- return_rate_rank = return_rate 내림차순 순위 (1 = 최고)
--
-- 확장 여지(주석): "게임으로 번 코인 순위"(Σ GAME_REWARD 기준)도 여기 컬럼을 더해 낼 수 있으나 이번 범위 제외.
CREATE TABLE ranking_snapshots (
                        ranking_date     DATE           NOT NULL,
                        user_id          BIGINT         NOT NULL REFERENCES users (user_id),
                        profit           BIGINT         NOT NULL,
                        return_rate      NUMERIC(19, 4) NOT NULL,
                        profit_rank      INTEGER        NOT NULL,
                        return_rate_rank INTEGER        NOT NULL,
                        created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
                        updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
                        PRIMARY KEY (ranking_date, user_id)
);

-- 정렬 기준별 페이징(WHERE ranking_date=? ORDER BY *_rank)을 인덱스만으로 처리하기 위한 복합 인덱스.
CREATE INDEX idx_ranking_snapshots_profit ON ranking_snapshots (ranking_date, profit_rank);
CREATE INDEX idx_ranking_snapshots_return_rate ON ranking_snapshots (ranking_date, return_rate_rank);
