-- 지정가 예약 주문(LIMIT) 도입을 위한 스키마 확장.
-- 이 마이그레이션은 컬럼만 추가하고 동작은 바꾸지 않는다(기존 시장가 경로 그대로).
-- 실제 접수/매칭/취소/만료 로직은 후속 PR에서 얹는다.

-- 1) 주문에 주문유형·지정가·만료시각 추가.
--    order_type: 기존 행은 전부 시장가였으므로 DEFAULT 'MARKET' 로 백필한다.
--    limit_price: LIMIT 주문에만 존재하는 사용자 지정가(원). MARKET 은 NULL.
--    expires_at : LIMIT 주문의 유효기간(당일 마감). 이 시각을 넘긴 미체결분은 만료된다. MARKET 은 NULL.
ALTER TABLE orders ADD COLUMN order_type VARCHAR(10) NOT NULL DEFAULT 'MARKET';
ALTER TABLE orders ADD COLUMN limit_price BIGINT;
ALTER TABLE orders ADD COLUMN expires_at TIMESTAMPTZ;

-- 매칭 스케줄러는 "체결 대기(PENDING) + 특정 종목" 조합만 매 초 조회하므로,
-- PENDING 행만 담는 부분 인덱스로 스캔 대상을 최소화한다(체결 완료 이력이 쌓여도 인덱스는 작게 유지).
CREATE INDEX idx_orders_pending_match ON orders (stock_id) WHERE status = 'PENDING';
-- 만료 sweeper 는 "PENDING + expires_at 경과" 를 조회하므로 동일하게 PENDING 부분 인덱스를 둔다.
CREATE INDEX idx_orders_pending_expiry ON orders (expires_at) WHERE status = 'PENDING';

-- 2) 지갑에 예약(선점) 잔액 추가.
--    예약 매수 접수 시 (지정가 × 수량)만큼 이 컬럼으로 잠근다. 총잔액(balance)은 그대로 두고,
--    가용현금 = balance - reserved_balance 로 계산해 다른 주문의 이중 사용을 막는다.
--    체결 시 실제 체결액을 balance 에서 차감하고 예약을 해제하며, 취소/만료 시 예약만 해제한다.
ALTER TABLE wallets ADD COLUMN reserved_balance BIGINT NOT NULL DEFAULT 0;

-- 3) 보유에 예약(선점) 수량 추가.
--    예약 매도 접수 시 매도 수량만큼 잠근다. 가용수량 = quantity - reserved_quantity 로,
--    같은 보유분을 시장가나 다른 예약으로 이중 매도하지 못하게 한다.
ALTER TABLE holdings ADD COLUMN reserved_quantity BIGINT NOT NULL DEFAULT 0;
