-- 오답노트 전용 테이블(V24) 도입 전에 game_session_quiz_results 에 쌓여 있던 기존 오답을 백필한다.
-- 대상: 경제 러닝 퀴즈(ECONOMY_RUNNING_QUIZ) + 종료(FINISHED) 세션에서 틀린(is_correct = false) 답안.
--       (기존 오답노트 조회가 대상으로 하던 범위와 동일)
-- 집계: (user_id, game_quiz_id) 단위로 묶어 wrong_count = 오답 건수,
--       selected_choice_no / last_wrong_session_id / last_wrong_at = 가장 최근(answered_at 최대) 오답 행 값.
--       DISTINCT ON 으로 파티션별 최신 행을 고르고, count(*) OVER 로 같은 파티션의 총 오답 횟수를 함께 얻는다.
-- V24 직후 실행되어 대상 테이블이 비어 있으므로 단순 INSERT 로 충분하다.
INSERT INTO wrong_answer_notes
    (user_id, game_quiz_id, selected_choice_no, wrong_count, last_wrong_session_id, last_wrong_at, created_at, updated_at)
SELECT DISTINCT ON (s.user_id, r.game_quiz_id)
       s.user_id,
       r.game_quiz_id,
       r.selected_choice_no,
       count(*) OVER (PARTITION BY s.user_id, r.game_quiz_id) AS wrong_count,
       r.game_session_id,
       r.answered_at,
       now(),
       now()
FROM game_session_quiz_results r
JOIN game_sessions s ON s.game_session_id = r.game_session_id
WHERE s.game_type = 'ECONOMY_RUNNING_QUIZ'
  AND s.status = 'FINISHED'
  AND r.is_correct = false
  AND r.answered_at IS NOT NULL
ORDER BY s.user_id, r.game_quiz_id, r.answered_at DESC;
