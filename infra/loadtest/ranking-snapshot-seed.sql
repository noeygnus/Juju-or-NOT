-- 랭킹 스냅샷(RankingSnapshotService.refresh) 부하 측정용 더미 유저 적재. **로컬/개발 DB 전용 — 운영 금지.**
--
-- refresh() 는 활성 유저마다 일별 이력 조회·유입액 합산·스냅샷 upsert 를 수행하므로(N+1),
-- 유저 수와 유저당 이력 일수를 조절해 실행 시간·쿼리 수가 어떻게 늘어나는지 본다.
--
-- 사용법 (compose.dev 의 Postgres 기준):
--   docker exec -i joojoo-postgres-dev psql -U <DB_USERNAME> -d <DB_NAME> \
--       -v n=1000 -v days=30 < infra/loadtest/ranking-snapshot-seed.sql
--
--   n    : 적재할 더미 유저 수        (기본 1000)
--   days : 유저당 과거 일별 스냅샷 수  (기본 30, 오늘 이전 날짜로 채움)
--
-- 더미 유저는 nickname 'lt_' 접두어로 구분한다. 되돌리려면 ranking-snapshot-cleanup.sql 을 실행한다.
-- 재적재 시에는 cleanup 을 먼저 실행한다(닉네임 UNIQUE).
--
-- 실제 랭킹 대상 조건을 맞춘다: ACTIVE 상태 + 체결 이력(trade) 보유 + 지갑·보유종목·게임 보상 유입.

\if :{?n}
\else
  \set n 1000
\endif
\if :{?days}
\else
  \set days 30
\endif

\set ON_ERROR_STOP on
\timing on

BEGIN;

-- 종목이 있어야 보유·체결을 만들 수 있다(백필이 된 DB 전제).
DO $$
BEGIN
    IF (SELECT count(*) FROM stocks) < 3 THEN
        RAISE EXCEPTION '종목(stocks)이 3개 이상 필요합니다. 백필을 먼저 실행하세요.';
    END IF;
END $$;

CREATE TEMP TABLE lt_stock ON COMMIT DROP AS
SELECT stock_id, row_number() OVER (ORDER BY stock_id) - 1 AS idx, count(*) OVER () AS cnt
FROM stocks;

-- 1) 유저
INSERT INTO users (nickname, character_id, status, created_at, updated_at)
SELECT 'lt_' || g, 1, 'ACTIVE', now() - make_interval(days => :days + 1), now()
FROM generate_series(1, :n) AS g;

CREATE TEMP TABLE lt_user ON COMMIT DROP AS
SELECT user_id, row_number() OVER (ORDER BY user_id) AS seq
FROM users WHERE nickname LIKE 'lt\_%';

-- 2) 지갑 (현금 잔액)
INSERT INTO wallets (user_id, balance, version, reserved_balance, created_at, updated_at)
SELECT user_id, (1000000 + (seq * 7919) % 9000000), 0, 0, now(), now()
FROM lt_user;

-- 3) 게임 보상 유입: 유저당 이력 기간 동안 하루 1건 (누적 원금·구간 유입액 산정 대상)
INSERT INTO money_transactions (request_id, user_id, trade_id, change_amount, wallet_after,
                                transaction_type, reversed_transaction_id, transacted_at, created_at)
SELECT gen_random_uuid(), u.user_id, NULL, 100000, 100000 * d, 'GAME_REWARD', NULL,
       (current_date - d) + time '12:00', now()
FROM lt_user u, generate_series(1, :days) AS d;

-- 4) 보유종목: 유저당 3종목 (종목은 유저 순번으로 분산)
INSERT INTO holdings (user_id, stock_id, quantity, average_price, reserved_quantity, created_at, updated_at)
SELECT u.user_id, s.stock_id, 10 + (u.seq % 50), 50000 + (u.seq * 31) % 50000, 0, now(), now()
FROM lt_user u
JOIN lt_stock s ON s.idx IN ((u.seq) % s.cnt, (u.seq + 1) % s.cnt, (u.seq + 2) % s.cnt);

-- 5) 체결 이력: 보유종목마다 체결된 매수 주문 1건 + trade 1건 (랭킹 게시판 대상 조건)
CREATE TEMP TABLE lt_order ON COMMIT DROP AS
SELECT gen_random_uuid() AS order_id, h.user_id, h.stock_id, h.quantity, h.average_price
FROM holdings h JOIN lt_user u ON u.user_id = h.user_id;

INSERT INTO orders (order_id, user_id, stock_id, side, quantity, price, status, order_type,
                    created_at, updated_at)
SELECT order_id, user_id, stock_id, 'BUY', quantity, average_price, 'FILLED', 'MARKET',
       now() - interval '1 day', now() - interval '1 day'
FROM lt_order;

INSERT INTO trades (order_id, user_id, stock_id, trade_type, quantity, price, traded_at, created_at)
SELECT order_id, user_id, stock_id, 'BUY', quantity, average_price, now() - interval '1 day', now()
FROM lt_order;

-- 6) 과거 일별 성과 스냅샷: 유저당 days 일치 (오늘 이전). refresh() 가 유저마다 전체 이력을 읽는 부분의 부하원.
--    updated_at 은 그날 장 마감 무렵으로 둔다(다음 구간 유입액 산정 기준 시각).
INSERT INTO portfolio_daily_snapshots (snapshot_date, user_id, total_asset, daily_pnl, daily_return_rate,
                                       created_at, updated_at)
SELECT current_date - d, u.user_id,
       5000000 + (u.seq * 131 + d * 17) % 1000000, (u.seq + d) % 20000 - 10000, 0.1000,
       (current_date - d) + time '18:00', (current_date - d) + time '18:00'
FROM lt_user u, generate_series(1, :days) AS d;

COMMIT;

SELECT count(*) AS lt_users FROM users WHERE nickname LIKE 'lt\_%';
SELECT count(*) AS lt_daily_snapshots
FROM portfolio_daily_snapshots p JOIN users u ON u.user_id = p.user_id
WHERE u.nickname LIKE 'lt\_%';
