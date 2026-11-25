-- 러닝 퀴즈 게임 종료 시 새 충돌 횟수를 저장한다.
-- 충돌 횟수 × 3,000 만큼 보상이 차감되며, 기존 데이터 호환을 위해 기본값 0을 둔다.
ALTER TABLE game_results
    ADD COLUMN collision_count INTEGER NOT NULL DEFAULT 0;
