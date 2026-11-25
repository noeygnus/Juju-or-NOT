package com.nhyh.joojoo.domain.game.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteItem;
import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteResponse;
import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteSort;
import com.nhyh.joojoo.domain.game.entity.GameQuiz;
import com.nhyh.joojoo.domain.game.entity.GameSessionStatus;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.entity.QuizCategory;
import com.nhyh.joojoo.domain.game.entity.QuizChoice;
import com.nhyh.joojoo.domain.game.entity.WrongAnswerNote;
import com.nhyh.joojoo.domain.game.repository.GameQuizRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionQuizResultRepository;
import com.nhyh.joojoo.domain.game.repository.QuizChoiceRepository;
import com.nhyh.joojoo.domain.game.repository.QuizWrongRateProjection;
import com.nhyh.joojoo.domain.game.repository.WrongAnswerNoteRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class WrongAnswerNoteServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long SESSION_ID = 100L;
    private static final Instant T1 = Instant.parse("2026-09-01T00:00:00Z");
    private static final Instant T2 = Instant.parse("2026-09-02T00:00:00Z");
    private static final Instant T3 = Instant.parse("2026-09-03T00:00:00Z");

    @Mock UserRepository userRepository;
    @Mock GameQuizRepository gameQuizRepository;
    @Mock QuizChoiceRepository quizChoiceRepository;
    @Mock GameSessionQuizResultRepository gameSessionQuizResultRepository;
    @Mock WrongAnswerNoteRepository wrongAnswerNoteRepository;

    @InjectMocks WrongAnswerNoteService wrongAnswerNoteService;

    @Test
    @DisplayName("정상 조회: 퀴즈 단위 항목에 선지 내용·글로벌 오답률·오답 횟수를 채워 최신순으로 반환한다")
    void 정상_조회_LATEST() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        // 입력 순서를 뒤섞어 서비스의 정렬을 검증한다.
        given(wrongAnswerNoteRepository.findByUserId(USER_ID))
                .willReturn(List.of(
                        note(15L, 3, T1, 1),
                        note(11L, 2, T3, 2)));
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(any()))
                .willReturn(choicesFor(11L, 15L));
        given(gameSessionQuizResultRepository.findGlobalWrongRates(
                eq(GameType.ECONOMY_RUNNING_QUIZ), eq(GameSessionStatus.FINISHED), any()))
                .willReturn(List.of(rate(11L, 3, 2), rate(15L, 4, 1)));

        WrongAnswerNoteResponse response =
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.LATEST);

        assertThat(response.content()).hasSize(2);
        assertThat(response.content())
                .extracting(WrongAnswerNoteItem::gameQuizId, WrongAnswerNoteItem::wrongAt)
                .containsExactly(
                        tuple(11L, T3),
                        tuple(15L, T1));

        WrongAnswerNoteItem first = response.content().get(0);
        assertThat(first.wrongAnswerNoteId()).isEqualTo(1011L);
        assertThat(first.question()).isEqualTo("문제 11");
        assertThat(first.correctChoiceNo()).isEqualTo(1);
        assertThat(first.correctChoiceContent()).isEqualTo("선지 11-1");
        assertThat(first.userAnswerNo()).isEqualTo(2);
        assertThat(first.userAnswerContent()).isEqualTo("선지 11-2");
        assertThat(first.explanation()).isEqualTo("해설 11");
        assertThat(first.wrongRate()).isEqualByComparingTo(new BigDecimal("66.67"));
        assertThat(first.wrongCount()).isEqualTo(2);

        assertThat(response.content().get(1).wrongRate()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(response.content().get(1).wrongCount()).isEqualTo(1);

        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.totalPages()).isEqualTo(1);
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isTrue();
        assertThat(response.hasNext()).isFalse();
    }

    @Test
    @DisplayName("OLDEST 정렬: 최신 오답 시각 오름차순으로 반환한다")
    void 정렬_OLDEST() {
        stubActiveUserWithTwoQuizzes();

        WrongAnswerNoteResponse response =
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.OLDEST);

        assertThat(response.content())
                .extracting(WrongAnswerNoteItem::wrongAt)
                .containsExactly(T1, T3);
    }

    @Test
    @DisplayName("HIGHEST_WRONG_RATE 정렬: 글로벌 오답률 내림차순으로 반환한다 (시각 순서와 무관)")
    void 정렬_오답률높은순() {
        stubActiveUserWithTwoQuizzes();

        WrongAnswerNoteResponse response =
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.HIGHEST_WRONG_RATE);

        // 11번(66.67%)이 더 오래됐지만 오답률이 높아 먼저 온다.
        assertThat(response.content())
                .extracting(WrongAnswerNoteItem::gameQuizId)
                .containsExactly(11L, 15L);
    }

    @Test
    @DisplayName("페이지네이션: size보다 오답 퀴즈가 많으면 페이지 메타데이터를 올바르게 계산한다")
    void 페이지네이션() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findByUserId(USER_ID))
                .willReturn(List.of(
                        note(11L, 2, T3, 1),
                        note(15L, 3, T2, 1),
                        note(21L, 1, T1, 1)));
        given(gameQuizRepository.findAllById(any()))
                .willReturn(List.of(quiz(11L), quiz(15L), quiz(21L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(any()))
                .willReturn(choicesFor(11L, 15L, 21L));
        given(gameSessionQuizResultRepository.findGlobalWrongRates(
                eq(GameType.ECONOMY_RUNNING_QUIZ), eq(GameSessionStatus.FINISHED), any()))
                .willReturn(List.of(rate(11L, 3, 2), rate(15L, 4, 1), rate(21L, 5, 1)));

        WrongAnswerNoteResponse response =
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 2, WrongAnswerNoteSort.LATEST);

        assertThat(response.content()).hasSize(2);
        assertThat(response.page()).isEqualTo(0);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(2);
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isFalse();
        assertThat(response.hasNext()).isTrue();
    }

    @Test
    @DisplayName("오답이 없으면 빈 목록을 반환하고 문제·오답률을 조회하지 않는다")
    void 오답_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findByUserId(USER_ID)).willReturn(List.of());

        WrongAnswerNoteResponse response =
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.LATEST);

        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        assertThat(response.totalPages()).isZero();
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isTrue();
        assertThat(response.hasNext()).isFalse();
        then(gameQuizRepository).should(never()).findAllById(any());
        then(gameSessionQuizResultRepository).should(never())
                .findGlobalWrongRates(any(), any(), any());
    }

    @Test
    @DisplayName("존재하지 않는 사용자면 USER_NOT_FOUND 예외를 던진다")
    void 사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() ->
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.LATEST))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    @Test
    @DisplayName("온보딩을 완료하지 않은 사용자면 USER_NOT_ACTIVE 예외를 던진다")
    void 비활성_사용자() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(User.createPending()));

        assertThatThrownBy(() ->
                wrongAnswerNoteService.getWrongAnswerNotes(USER_ID, 0, 4, WrongAnswerNoteSort.LATEST))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
    }

    @Test
    @DisplayName("삭제: 소유한 오답노트를 삭제하면 해당 항목을 제거한다")
    void 정상_삭제() {
        WrongAnswerNote target = note(11L, 2, T1, 1);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findById(target.getId())).willReturn(Optional.of(target));

        wrongAnswerNoteService.deleteWrongAnswerNote(USER_ID, target.getId());

        then(wrongAnswerNoteRepository).should().delete(target);
    }

    @Test
    @DisplayName("삭제: 존재하지 않는 사용자면 USER_NOT_FOUND 예외를 던진다")
    void 삭제_사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> wrongAnswerNoteService.deleteWrongAnswerNote(USER_ID, 1011L))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
        then(wrongAnswerNoteRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("삭제: 온보딩을 완료하지 않은 사용자면 USER_NOT_ACTIVE 예외를 던진다")
    void 삭제_비활성_사용자() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(User.createPending()));

        assertThatThrownBy(() -> wrongAnswerNoteService.deleteWrongAnswerNote(USER_ID, 1011L))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(wrongAnswerNoteRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("삭제: 다른 사용자의 오답노트면 WRONG_ANSWER_NOTE_ACCESS_DENIED 예외를 던지고 삭제하지 않는다")
    void 다른_사용자_오답노트() {
        WrongAnswerNote otherUsersNote = note(11L, 2, T1, 1);
        ReflectionTestUtils.setField(otherUsersNote, "userId", 999L);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findById(otherUsersNote.getId()))
                .willReturn(Optional.of(otherUsersNote));

        assertThatThrownBy(() ->
                wrongAnswerNoteService.deleteWrongAnswerNote(USER_ID, otherUsersNote.getId()))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.WRONG_ANSWER_NOTE_ACCESS_DENIED);
        then(wrongAnswerNoteRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("삭제: 존재하지 않는 오답노트면 예외 없이 멱등하게 성공하고 삭제하지 않는다")
    void 존재하지_않는_오답노트_멱등() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findById(1011L)).willReturn(Optional.empty());

        wrongAnswerNoteService.deleteWrongAnswerNote(USER_ID, 1011L);

        then(wrongAnswerNoteRepository).should(never()).delete(any());
    }

    // ----- helpers -----

    private void stubActiveUserWithTwoQuizzes() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(wrongAnswerNoteRepository.findByUserId(USER_ID))
                .willReturn(List.of(
                        note(11L, 2, T1, 1),   // 오래됨, 오답률 66.67%
                        note(15L, 1, T3, 1))); // 최신, 오답률 25.00%
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(any()))
                .willReturn(choicesFor(11L, 15L));
        given(gameSessionQuizResultRepository.findGlobalWrongRates(
                eq(GameType.ECONOMY_RUNNING_QUIZ), eq(GameSessionStatus.FINISHED), any()))
                .willReturn(List.of(rate(11L, 3, 2), rate(15L, 4, 1)));
    }

    private WrongAnswerNote note(long quizId, int selectedChoiceNo, Instant lastWrongAt, int wrongCount) {
        WrongAnswerNote note = WrongAnswerNote.firstWrong(USER_ID, quizId, selectedChoiceNo, SESSION_ID, lastWrongAt);
        // 오답노트 PK 는 퀴즈 id + 1000 으로 구분되게 부여해 응답 매핑(wrongAnswerNoteId)을 검증한다.
        ReflectionTestUtils.setField(note, "id", 1000L + quizId);
        ReflectionTestUtils.setField(note, "wrongCount", wrongCount);
        return note;
    }

    private QuizWrongRateProjection rate(long quizId, long answeredCount, long wrongCount) {
        return new QuizWrongRateProjection() {
            @Override
            public Long getGameQuizId() {
                return quizId;
            }

            @Override
            public long getAnsweredCount() {
                return answeredCount;
            }

            @Override
            public long getWrongCount() {
                return wrongCount;
            }
        };
    }

    private User activeUser() {
        User user = User.createPending();
        user.completeOnboarding("주주", 1L);
        return user;
    }

    private GameQuiz quiz(Long id) {
        GameQuiz quiz = GameQuiz.builder()
                .question("문제 " + id)
                .correctChoiceNo(1)
                .explanation("해설 " + id)
                .category(QuizCategory.ECONOMY)
                .build();
        ReflectionTestUtils.setField(quiz, "id", id);
        return quiz;
    }

    private List<QuizChoice> choicesFor(Long... quizIds) {
        List<QuizChoice> choices = new ArrayList<>();
        long choiceId = 1;
        for (Long quizId : quizIds) {
            for (int no = 1; no <= 3; no++) {
                QuizChoice choice = QuizChoice.builder()
                        .gameQuizId(quizId)
                        .choiceNo(no)
                        .content("선지 " + quizId + "-" + no)
                        .build();
                ReflectionTestUtils.setField(choice, "id", choiceId++);
                choices.add(choice);
            }
        }
        return choices;
    }
}
