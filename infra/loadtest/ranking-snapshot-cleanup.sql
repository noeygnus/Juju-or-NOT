-- ranking-snapshot-seed.sql 로 적재한 더미 유저('lt_' 닉네임)와 그 데이터를 모두 지운다. **로컬/개발 DB 전용.**
--
--   docker exec -i joojoo-postgres-dev psql -U <DB_USERNAME> -d <DB_NAME> < infra/loadtest/ranking-snapshot-cleanup.sql
--
-- refresh() 가 만든 오늘자 스냅샷(portfolio_daily_snapshots·ranking_snapshots)도 함께 지운다. FK 역순으로 삭제한다.
--
-- money_transactions.reversed_transaction_id 는 자기 참조 FK 인데 인덱스가 없어, 행을 지울 때마다 FK 검사가
-- 테이블 전체를 훑는다(1만 명 × 31건 = 31만 행 삭제에 10분 이상). 더미 행은 서로 참조하지 않으므로 이 세션에서만
-- FK 트리거를 끄고 지운다(session_replication_role = replica, 슈퍼유저 필요 — compose.dev 의 기본 계정은 슈퍼유저).

\set ON_ERROR_STOP on
\timing on

BEGIN;
SET LOCAL session_replication_role = replica;

CREATE TEMP TABLE lt_user ON COMMIT DROP AS
SELECT user_id FROM users WHERE nickname LIKE 'lt\_%';

DELETE FROM ranking_snapshots         WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM portfolio_daily_snapshots WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM trades                    WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM orders                    WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM holdings                  WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM money_transactions        WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM wallets                   WHERE user_id IN (SELECT user_id FROM lt_user);
DELETE FROM users                     WHERE user_id IN (SELECT user_id FROM lt_user);

COMMIT;

SELECT count(*) AS remaining_lt_users FROM users WHERE nickname LIKE 'lt\_%';
