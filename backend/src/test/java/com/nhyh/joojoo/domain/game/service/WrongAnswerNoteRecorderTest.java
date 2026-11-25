package com.nhyh.joojoo.domain.game.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.WrongAnswerNote;
import com.nhyh.joojoo.domain.game.repository.WrongAnswerNoteRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WrongAnswerNoteRecorderTest {

    private static final Long USER_ID = 7L;
    private static final Long SESSION_ID = 100L;
    private static final Instant T1 = Instant.parse("2026-09-01T00:00:00Z");
    private static final Instant T2 = Instant.parse("2026-09-02T00:00:00Z");

    @Mock WrongAnswerNoteRepository wrongAnswerNoteRepository;

    @InjectMocks WrongAnswerNoteRecorder wrongAnswerNoteRecorder;

    @Test
    @DisplayName("오답노트에 없는 퀴즈면 오답 횟수 1로 새 항목을 저장한다")
    void 신규_오답_저장() {
        given(wrongAnswerNoteRepository.findByUserIdAndGameQuizId(USER_ID, 11L))
                .willReturn(Optional.empty());

        wrongAnswerNoteRecorder.record(USER_ID, List.of(wrong(11L, 2, T1)));

        ArgumentCaptor<WrongAnswerNote> captor = ArgumentCaptor.forClass(WrongAnswerNote.class);
        then(wrongAnswerNoteRepository).should().save(captor.capture());
        WrongAnswerNote saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getGameQuizId()).isEqualTo(11L);
        assertThat(saved.getSelectedChoiceNo()).isEqualTo(2);
        assertThat(saved.getWrongCount()).isEqualTo(1);
        assertThat(saved.getLastWrongSessionId()).isEqualTo(SESSION_ID);
        assertThat(saved.getLastWrongAt()).isEqualTo(T1);
    }

    @Test
    @DisplayName("이미 있는 퀴즈면 저장 없이 최신 오답으로 갱신하고 오답 횟수를 1 증가시킨다")
    void 기존_오답_갱신() {
        WrongAnswerNote existing = WrongAnswerNote.firstWrong(USER_ID, 11L, 3, 50L, T1);
        given(wrongAnswerNoteRepository.findByUserIdAndGameQuizId(USER_ID, 11L))
                .willReturn(Optional.of(existing));

        wrongAnswerNoteRecorder.record(USER_ID, List.of(wrong(11L, 2, T2)));

        then(wrongAnswerNoteRepository).should(never()).save(existing);
        assertThat(existing.getWrongCount()).isEqualTo(2);
        assertThat(existing.getSelectedChoiceNo()).isEqualTo(2);
        assertThat(existing.getLastWrongSessionId()).isEqualTo(SESSION_ID);
        assertThat(existing.getLastWrongAt()).isEqualTo(T2);
    }

    @Test
    @DisplayName("여러 오답을 신규 저장과 기존 갱신으로 각각 처리한다")
    void 신규와_기존_혼합_처리() {
        // 11번은 신규, 22번은 기존.
        WrongAnswerNote existing = WrongAnswerNote.firstWrong(USER_ID, 22L, 1, 50L, T1);
        given(wrongAnswerNoteRepository.findByUserIdAndGameQuizId(USER_ID, 11L))
                .willReturn(Optional.empty());
        given(wrongAnswerNoteRepository.findByUserIdAndGameQuizId(USER_ID, 22L))
                .willReturn(Optional.of(existing));

        wrongAnswerNoteRecorder.record(USER_ID, List.of(
                wrong(11L, 2, T2),
                wrong(22L, 3, T2)));

        // 신규(11번)만 저장된다.
        ArgumentCaptor<WrongAnswerNote> captor = ArgumentCaptor.forClass(WrongAnswerNote.class);
        then(wrongAnswerNoteRepository).should().save(captor.capture());
        assertThat(captor.getValue().getGameQuizId()).isEqualTo(11L);
        // 기존(22번)은 갱신된다.
        assertThat(existing.getWrongCount()).isEqualTo(2);
        assertThat(existing.getSelectedChoiceNo()).isEqualTo(3);
    }

    // ----- helpers -----

    private GameSessionQuizResult wrong(long quizId, int selectedChoiceNo, Instant answeredAt) {
        GameSessionQuizResult result = GameSessionQuizResult.serve(SESSION_ID, quizId, 1);
        result.submitAnswer(selectedChoiceNo, false, answeredAt);
        return result;
    }
}
