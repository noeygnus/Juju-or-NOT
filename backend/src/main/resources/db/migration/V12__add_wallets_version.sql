-- 지갑 잔액 동시 갱신 충돌 감지를 위한 낙관적 락(@Version) 컬럼 추가.
ALTER TABLE wallets
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
