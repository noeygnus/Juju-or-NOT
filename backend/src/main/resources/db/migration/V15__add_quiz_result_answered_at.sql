-- 퀴즈 답안 제출 시각 기록 컬럼 추가
ALTER TABLE game_session_quiz_results
    ADD COLUMN answered_at TIMESTAMPTZ;
