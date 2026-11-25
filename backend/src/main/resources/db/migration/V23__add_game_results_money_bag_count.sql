-- 러닝 퀴즈 게임 종료 시 획득한 돈주머니 개수를 저장한다.
-- 돈주머니 개수 × 5,000 만큼 보상에 가산되며, 기존 데이터 호환을 위해 기본값 0을 둔다.
ALTER TABLE game_results
    ADD COLUMN collected_money_bag_count INTEGER NOT NULL DEFAULT 0;
