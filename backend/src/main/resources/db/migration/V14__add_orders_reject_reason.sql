-- 체결 실패(REJECTED) 사유를 주문에 보존한다. 접수/FILLED 주문은 NULL.
-- WebSocket 발행을 놓쳐도(오프라인·발행 실패) 사유를 조회·감사할 수 있게 한다.
ALTER TABLE orders ADD COLUMN reject_reason VARCHAR(30);
