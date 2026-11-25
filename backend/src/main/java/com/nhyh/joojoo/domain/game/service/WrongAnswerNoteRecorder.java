package com.nhyh.joojoo.domain.game.service;

import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.WrongAnswerNote;
import com.nhyh.joojoo.domain.game.repository.WrongAnswerNoteRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 게임 종료 시 해당 세션에서 틀린 문제들을 사용자 오답노트(wrong_answer_notes)에 upsert 한다.
 * 이미 오답노트에 있는 퀴즈면 최신 오답으로 갱신하고 오답 횟수를 누적하며, 없으면 새로 기록한다.
 *
 * <p>별도 트랜잭션을 열지 않고 호출부({@code GameSettlementWriter.settle})의 정산 트랜잭션 안에서 실행되어,
 * 종료 처리가 실패하면 오답노트 기록도 함께 롤백된다.
 */
@Component
@RequiredArgsConstructor
public class WrongAnswerNoteRecorder {

    private final WrongAnswerNoteRepository wrongAnswerNoteRepository;

    /**
     * 세션에서 틀린 답안 기록들을 사용자 오답노트에 반영한다.
     * 전달되는 {@code wrongResults} 는 답안을 제출했고(is_correct=false) 오답인 결과만 포함한다.
     */
    public void record(Long userId, List<GameSessionQuizResult> wrongResults) {
        for (GameSessionQuizResult r : wrongResults) {
            wrongAnswerNoteRepository.findByUserIdAndGameQuizId(userId, r.getGameQuizId())
                    .ifPresentOrElse(
                            note -> note.recordWrongAgain(
                                    r.getGameSessionId(), r.getSelectedChoiceNo(), r.getAnsweredAt()),
                            () -> wrongAnswerNoteRepository.save(WrongAnswerNote.firstWrong(
                                    userId, r.getGameQuizId(), r.getSelectedChoiceNo(),
                                    r.getGameSessionId(), r.getAnsweredAt())));
        }
    }
}
