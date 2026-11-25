package com.nhyh.joojoo.domain.game.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.game.dto.AnswerSubmitRequest;
import com.nhyh.joojoo.domain.game.dto.AnswerSubmitResponse;
import com.nhyh.joojoo.domain.game.dto.GameFinishRequest;
import com.nhyh.joojoo.domain.game.dto.GameFinishResponse;
import com.nhyh.joojoo.domain.game.dto.GameSessionStartResponse;
import com.nhyh.joojoo.domain.game.dto.QuestionResponse;
import com.nhyh.joojoo.domain.game.dto.QuizResultResponse;
import com.nhyh.joojoo.domain.game.entity.GameQuiz;
import com.nhyh.joojoo.domain.game.entity.GameResult;
import com.nhyh.joojoo.domain.game.entity.GameSession;
import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.GameSessionStatus;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.entity.QuizCategory;
import com.nhyh.joojoo.domain.game.entity.QuizChoice;
import com.nhyh.joojoo.domain.game.repository.GameQuizRepository;
import com.nhyh.joojoo.domain.game.repository.GameResultRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionQuizResultRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionRepository;
import com.nhyh.joojoo.domain.game.repository.QuizChoiceRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GameSessionServiceTest {

    private static final Long USER_ID = 7L;

    @Mock
    UserRepository userRepository;
    @Mock
    WalletRepository walletRepository;
    @Mock
    GameSessionRepository gameSessionRepository;
    @Mock
    GameQuizRepository gameQuizRepository;
    @Mock
    QuizChoiceRepository quizChoiceRepository;
    @Mock
    GameSessionQuizResultRepository gameSessionQuizResultRepository;
    @Mock
    GameResultRepository gameResultRepository;
    @Mock
    GameSettlementWriter gameSettlementWriter;

    @InjectMocks
    GameSessionService gameSessionService;

    @Test
    @DisplayName("정상 시작: PLAYING 세션을 생성하고 카테고리에 맞는 퀴즈 5개를 출제 순서대로 반환한다")
    void 정상_게임_시작() {
        User user = activeUser();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(walletRepository.existsById(USER_ID)).willReturn(true);
        given(gameSessionRepository.save(any(GameSession.class))).willAnswer(inv -> {
            GameSession s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 100L);
            return s;
        });

        List<GameQuiz> quizzes = List.of(
                quiz(11L), quiz(15L), quiz(21L), quiz(28L), quiz(35L));
        given(gameQuizRepository.findRandomByCategory(eq("ECONOMY"), eq(5))).willReturn(quizzes);
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L, 21L, 28L, 35L));

        GameSessionStartResponse result = gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY);

        assertThat(result.gameSessionId()).isEqualTo(100L);
        assertThat(result.gameType()).isEqualTo("ECONOMY_RUNNING_QUIZ");
        assertThat(result.status()).isEqualTo("PLAYING");
        assertThat(result.startedAt()).isNotNull();
        assertThat(result.questions()).hasSize(5);

        QuestionResponse first = result.questions().get(0);
        assertThat(first.questionId()).isEqualTo(11L);
        assertThat(first.questionOrder()).isEqualTo(1);
        assertThat(first.choices()).hasSize(3);
        assertThat(first.choices().get(0).choiceNo()).isEqualTo(1);
        // 출제 순서가 1~5로 매겨진다
        assertThat(result.questions())
                .extracting(QuestionResponse::questionOrder)
                .containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    @DisplayName("정상 시작: 출제된 퀴즈 5개가 출제 순서와 함께 사전 기록된다")
    void 출제_결과_사전_생성() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(walletRepository.existsById(USER_ID)).willReturn(true);
        given(gameSessionRepository.save(any(GameSession.class))).willAnswer(inv -> {
            GameSession s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 100L);
            return s;
        });
        given(gameQuizRepository.findRandomByCategory(eq("ECONOMY"), eq(5)))
                .willReturn(List.of(quiz(11L), quiz(15L), quiz(21L), quiz(28L), quiz(35L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L, 21L, 28L, 35L));

        gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY);

        ArgumentCaptor<List<GameSessionQuizResult>> captor = ArgumentCaptor.forClass(List.class);
        then(gameSessionQuizResultRepository).should().saveAll(captor.capture());
        List<GameSessionQuizResult> saved = captor.getValue();
        assertThat(saved).hasSize(5);
        assertThat(saved).extracting(GameSessionQuizResult::getQuestionOrder)
                .containsExactly(1, 2, 3, 4, 5);
        assertThat(saved).allSatisfy(r -> {
            assertThat(r.getGameSessionId()).isEqualTo(100L);
            assertThat(r.getSelectedChoiceNo()).isNull();
            assertThat(r.getIsCorrect()).isNull();
        });
    }

    @Test
    @DisplayName("존재하지 않는 사용자면 USER_NOT_FOUND 예외를 던지고 세션을 생성하지 않는다")
    void 사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        then(gameSessionRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("온보딩 미완료(ACTIVE 아님) 사용자면 USER_NOT_ACTIVE 예외를 던진다")
    void 온보딩_미완료() {
        User pending = User.createPending();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pending));

        assertThatThrownBy(() -> gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);

        then(gameSessionRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("지갑이 없으면 WALLET_NOT_FOUND 예외를 던지고 세션을 생성하지 않는다")
    void 지갑_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(walletRepository.existsById(USER_ID)).willReturn(false);

        assertThatThrownBy(() -> gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.WALLET_NOT_FOUND);

        then(gameSessionRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("출제 가능한 퀴즈가 5개 미만이면 INTERNAL_SERVER_ERROR 예외를 던지고 출제 결과를 기록하지 않는다")
    void 퀴즈_부족() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(walletRepository.existsById(USER_ID)).willReturn(true);
        given(gameQuizRepository.findRandomByCategory(eq("ECONOMY"), eq(5)))
                .willReturn(List.of(quiz(11L), quiz(15L), quiz(21L), quiz(28L)));

        assertThatThrownBy(() -> gameSessionService.startGame(USER_ID, QuizCategory.ECONOMY))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INTERNAL_SERVER_ERROR);

        then(gameSessionQuizResultRepository).should(never()).saveAll(anyList());
    }

    // ----- submitAnswer -----

    private static final Long SESSION_ID = 100L;
    private static final Long QUIZ_ID = 11L;
    private static final int ORDER = 1;

    @Test
    @DisplayName("정상 제출(오답): 서버가 채점하여 isCorrect=false 와 정답 선지/해설을 반환하고 결과를 저장한다")
    void 정상_제출_오답() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        GameSessionQuizResult served = servedResult(SESSION_ID, QUIZ_ID, ORDER);
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(served));
        given(gameQuizRepository.findById(QUIZ_ID)).willReturn(Optional.of(quiz(QUIZ_ID)));
        given(quizChoiceRepository.findByGameQuizIdOrderByChoiceNoAsc(QUIZ_ID)).willReturn(choicesFor(QUIZ_ID));

        // correctChoiceNo=1 인데 2번 선택 → 오답
        AnswerSubmitResponse result = gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 2));

        assertThat(result.gameSessionId()).isEqualTo(SESSION_ID);
        assertThat(result.gameQuizId()).isEqualTo(QUIZ_ID);
        assertThat(result.questionOrder()).isEqualTo(ORDER);
        assertThat(result.selectedChoiceNo()).isEqualTo(2);
        assertThat(result.isCorrect()).isFalse();
        assertThat(result.correctChoiceNo()).isEqualTo(1);
        assertThat(result.correctChoice()).isEqualTo("선지 11-1");
        assertThat(result.explanation()).isEqualTo("해설 11");
        // 출제 행에 채점 결과가 반영된다
        assertThat(served.getSelectedChoiceNo()).isEqualTo(2);
        assertThat(served.getIsCorrect()).isFalse();
    }

    @Test
    @DisplayName("정상 제출(정답): 정답 선지를 선택하면 isCorrect=true 를 반환한다")
    void 정상_제출_정답() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(servedResult(SESSION_ID, QUIZ_ID, ORDER)));
        given(gameQuizRepository.findById(QUIZ_ID)).willReturn(Optional.of(quiz(QUIZ_ID)));
        given(quizChoiceRepository.findByGameQuizIdOrderByChoiceNoAsc(QUIZ_ID)).willReturn(choicesFor(QUIZ_ID));

        AnswerSubmitResponse result = gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 1));

        assertThat(result.isCorrect()).isTrue();
        assertThat(result.selectedChoiceNo()).isEqualTo(1);
    }

    @Test
    @DisplayName("존재하지 않는 게임 세션이면 GAME_SESSION_NOT_FOUND 예외를 던진다")
    void 세션_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_NOT_FOUND);
    }

    @Test
    @DisplayName("다른 사용자의 세션에 접근하면 GAME_SESSION_ACCESS_DENIED 예외를 던진다")
    void 다른_사용자_세션() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, 999L)));

        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_ACCESS_DENIED);
    }

    @Test
    @DisplayName("세션이 PLAYING 상태가 아니면 GAME_SESSION_NOT_PLAYING 예외를 던진다")
    void 진행중_아님() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession finished = playingSession(SESSION_ID, USER_ID);
        ReflectionTestUtils.setField(finished, "status", GameSessionStatus.FINISHED);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(finished));

        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_NOT_PLAYING);
    }

    @Test
    @DisplayName("이미 답변한 문제를 같은 선지로 재요청하면 기존 결과를 그대로 반환한다 (멱등)")
    void 같은_선지_재요청_멱등() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        GameSessionQuizResult answered = servedResult(SESSION_ID, QUIZ_ID, ORDER);
        answered.submitAnswer(2, false, Instant.now()); // 이미 2번(오답)으로 답변한 상태
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(answered));
        given(gameQuizRepository.findById(QUIZ_ID)).willReturn(Optional.of(quiz(QUIZ_ID)));
        given(quizChoiceRepository.findByGameQuizIdOrderByChoiceNoAsc(QUIZ_ID)).willReturn(choicesFor(QUIZ_ID));

        AnswerSubmitResponse result = gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 2));

        assertThat(result.selectedChoiceNo()).isEqualTo(2);
        assertThat(result.isCorrect()).isFalse();
        assertThat(result.correctChoiceNo()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 답변한 문제를 다른 선지로 변경 시도하면 QUIZ_ALREADY_ANSWERED 예외를 던진다")
    void 다른_선지_재요청() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        GameSessionQuizResult answered = servedResult(SESSION_ID, QUIZ_ID, ORDER);
        answered.submitAnswer(2, false, Instant.now());
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(answered));
        given(gameQuizRepository.findById(QUIZ_ID)).willReturn(Optional.of(quiz(QUIZ_ID)));
        given(quizChoiceRepository.findByGameQuizIdOrderByChoiceNoAsc(QUIZ_ID)).willReturn(choicesFor(QUIZ_ID));

        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 3)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.QUIZ_ALREADY_ANSWERED);
    }

    @Test
    @DisplayName("유효하지 않은 선지 번호를 제출하면 INVALID_CHOICE_NUMBER 예외를 던진다")
    void 유효하지_않은_선지() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(servedResult(SESSION_ID, QUIZ_ID, ORDER)));
        given(gameQuizRepository.findById(QUIZ_ID)).willReturn(Optional.of(quiz(QUIZ_ID)));
        given(quizChoiceRepository.findByGameQuizIdOrderByChoiceNoAsc(QUIZ_ID)).willReturn(choicesFor(QUIZ_ID));

        // 선지는 1~3번만 존재
        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 9)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_CHOICE_NUMBER);
    }

    @Test
    @DisplayName("세션에 배정되지 않은 퀴즈면 QUIZ_NOT_IN_SESSION 예외를 던진다")
    void 세션_미배정_퀴즈() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, ORDER, 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.QUIZ_NOT_IN_SESSION);
    }

    @Test
    @DisplayName("출제 행은 있으나 questionOrder 가 불일치하면 QUIZ_NOT_IN_SESSION 예외를 던진다")
    void 출제_순서_불일치() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        given(gameSessionQuizResultRepository.findByGameSessionIdAndGameQuizId(SESSION_ID, QUIZ_ID))
                .willReturn(Optional.of(servedResult(SESSION_ID, QUIZ_ID, ORDER)));

        // 배정된 순서는 1인데 요청은 3으로 보냄
        assertThatThrownBy(() -> gameSessionService.submitAnswer(
                USER_ID, SESSION_ID, new AnswerSubmitRequest(QUIZ_ID, 3, 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.QUIZ_NOT_IN_SESSION);
    }

    // ----- finishGame -----

    @Test
    @DisplayName("정상 종료: 정답/오답을 집계하고 미응답은 제외하며, 계산한 결과와 오답 목록으로 정산을 위임하고 FINISHED 결과를 반환한다")
    void 정상_종료() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession session = playingSession(SESSION_ID, USER_ID);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));

        // 정답 2, 오답 1, 미응답 2
        List<GameSessionQuizResult> results = List.of(
                answeredResult(SESSION_ID, 11L, 1, 1, true),
                answeredResult(SESSION_ID, 15L, 2, 2, false),
                answeredResult(SESSION_ID, 21L, 3, 1, true),
                servedResult(SESSION_ID, 28L, 4),
                servedResult(SESSION_ID, 35L, 5));
        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(results);
        stubSettlement(session);
        given(gameQuizRepository.findAllById(any()))
                .willReturn(List.of(quiz(11L), quiz(15L), quiz(21L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L, 21L));

        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, 0));

        // 집계·보상: (2*50000 + 7*1000 + 0*5000 - 0*3000) * 1.5(경제 러닝 퀴즈) = 160500
        assertThat(response.correctCount()).isEqualTo(2);
        assertThat(response.wrongCount()).isEqualTo(1);
        assertThat(response.collectedCoinCount()).isEqualTo(7);
        assertThat(response.collectedMoneyBagCount()).isEqualTo(0);
        assertThat(response.collisionCount()).isEqualTo(0);
        assertThat(response.totalReward()).isEqualTo(160_500L);
        assertThat(response.status()).isEqualTo("FINISHED");
        assertThat(response.gameType()).isEqualTo("ECONOMY_RUNNING_QUIZ");
        assertThat(response.finishedAt()).isNotNull();

        // 응답에는 답한 문제만(미응답 제외) 출제 순서대로 담긴다
        assertThat(response.quizResults()).hasSize(3);
        assertThat(response.quizResults()).extracting(QuizResultResponse::questionOrder)
                .containsExactly(1, 2, 3);
        QuizResultResponse wrong = response.quizResults().get(1);
        assertThat(wrong.gameQuizId()).isEqualTo(15L);
        assertThat(wrong.selectedChoiceNo()).isEqualTo(2);
        assertThat(wrong.selectedChoice()).isEqualTo("선지 15-2");
        assertThat(wrong.correctChoiceNo()).isEqualTo(1);
        assertThat(wrong.correctChoice()).isEqualTo("선지 15-1");
        assertThat(wrong.isCorrect()).isFalse();
        assertThat(wrong.explanation()).isEqualTo("해설 15");

        // 정산에는 계산된 결과와 오답(15번)만 전달된다. (미응답·정답 제외)
        ArgumentCaptor<GameResult> resultCaptor = ArgumentCaptor.forClass(GameResult.class);
        ArgumentCaptor<List<GameSessionQuizResult>> wrongCaptor = ArgumentCaptor.forClass(List.class);
        then(gameSettlementWriter).should()
                .settle(eq(USER_ID), eq(SESSION_ID), resultCaptor.capture(), wrongCaptor.capture());
        GameResult settled = resultCaptor.getValue();
        assertThat(settled.getGameSessionId()).isEqualTo(SESSION_ID);
        assertThat(settled.getCorrectCount()).isEqualTo(2);
        assertThat(settled.getWrongCount()).isEqualTo(1);
        assertThat(settled.getTotalReward()).isEqualTo(160_500L);
        assertThat(wrongCaptor.getValue()).extracting(GameSessionQuizResult::getGameQuizId)
                .containsExactly(15L);
    }

    @Test
    @DisplayName("이미 종료된 세션을 다시 요청하면 재집계·재적립 없이 기존 결과를 그대로 반환한다 (멱등)")
    void 종료_멱등() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession finished = playingSession(SESSION_ID, USER_ID);
        ReflectionTestUtils.setField(finished, "status", GameSessionStatus.FINISHED);
        Instant finishedAt = Instant.parse("2026-09-03T01:01:00Z");
        ReflectionTestUtils.setField(finished, "finishedAt", finishedAt);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(finished));

        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(
                        answeredResult(SESSION_ID, 11L, 1, 1, true),
                        answeredResult(SESSION_ID, 15L, 2, 2, false)));
        given(gameResultRepository.findByGameSessionId(SESSION_ID)).willReturn(Optional.of(storedResult()));
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L));

        // 요청 값(코인 99, 돈주머니 99, 충돌 99)과 무관하게 기존에 저장된 결과를 그대로 반환해야 한다
        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(99, 99, 99));

        assertStoredResult(response);
        assertThat(response.finishedAt()).isEqualTo(finishedAt);

        // 재정산(결과 재저장·재적립·오답노트 재기록·자산 push)이 일어나지 않는다
        then(gameSettlementWriter).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("동시 중복 종료로 정산 중 UNIQUE 제약이 위반되면 먼저 커밋된 결과를 재조회해 같은 결과를 반환한다 (멱등)")
    void 종료_동시_중복_충돌_멱등() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        // 상태 확인 시점에는 두 요청 모두 진행 중으로 보이고, 충돌 후 재조회 시점에는 먼저 커밋된 FINISHED 세션이 보인다
        GameSession playing = playingSession(SESSION_ID, USER_ID);
        GameSession finished = playingSession(SESSION_ID, USER_ID);
        Instant finishedAt = Instant.parse("2026-09-03T01:01:00Z");
        finished.finish(finishedAt);
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playing), Optional.of(finished));

        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(
                        answeredResult(SESSION_ID, 11L, 1, 1, true),
                        answeredResult(SESSION_ID, 15L, 2, 2, false)));
        given(gameSettlementWriter.settle(eq(USER_ID), eq(SESSION_ID), any(GameResult.class), anyList()))
                .willThrow(new DataIntegrityViolationException("uk_game_results_game_session_id"));
        given(gameResultRepository.findByGameSessionId(SESSION_ID)).willReturn(Optional.of(storedResult()));
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L));

        // 이 요청의 입력값(99, 99, 99)이 아니라 먼저 커밋된 결과가 반환되어야 한다
        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(99, 99, 99));

        assertStoredResult(response);
        assertThat(response.finishedAt()).isEqualTo(finishedAt);
        assertThat(response.quizResults()).hasSize(2);
    }

    @Test
    @DisplayName("정산 중 UNIQUE 제약이 위반됐는데 저장된 결과가 없으면 중복 종료가 아니므로 원래 예외를 그대로 던진다")
    void 종료_충돌_후_결과_없으면_예외_전파() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));
        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(answeredResult(SESSION_ID, 11L, 1, 1, true)));
        DataIntegrityViolationException violation = new DataIntegrityViolationException("unexpected");
        given(gameSettlementWriter.settle(eq(USER_ID), eq(SESSION_ID), any(GameResult.class), anyList()))
                .willThrow(violation);
        given(gameResultRepository.findByGameSessionId(SESSION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, 0)))
                .isSameAs(violation);
    }

    @Test
    @DisplayName("획득 코인 개수가 음수이면 INVALID_COIN_COUNT 예외를 던지고 정산하지 않는다")
    void 코인_개수_유효하지_않음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(-1, 0, 0)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_COIN_COUNT);

        then(gameSettlementWriter).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("새 충돌 차감을 보상에서 뺀다: (2*50000 + 7*1000 - 3*3000) * 1.5 = 147000")
    void 종료_충돌_차감() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession session = playingSession(SESSION_ID, USER_ID);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));

        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(
                        answeredResult(SESSION_ID, 11L, 1, 1, true),
                        answeredResult(SESSION_ID, 15L, 2, 2, false),
                        answeredResult(SESSION_ID, 21L, 3, 1, true)));
        stubSettlement(session);
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L), quiz(21L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L, 21L));

        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, 3));

        assertThat(response.collisionCount()).isEqualTo(3);
        assertThat(response.totalReward()).isEqualTo(147_000L);
    }

    @Test
    @DisplayName("돈주머니 획득 보상을 합산한다: 2*50000 + 7*1000 + 3*5000 - 3*3000 = 113000")
    void 종료_돈주머니_보상() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession session = playingSession(SESSION_ID, USER_ID, GameType.ENTERTAINMENT_RUNNING_QUIZ);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));

        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(
                        answeredResult(SESSION_ID, 11L, 1, 1, true),
                        answeredResult(SESSION_ID, 15L, 2, 2, false),
                        answeredResult(SESSION_ID, 21L, 3, 1, true)));
        stubSettlement(session);
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L), quiz(15L), quiz(21L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L, 15L, 21L));

        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 3, 3));

        assertThat(response.collectedCoinCount()).isEqualTo(7);
        assertThat(response.collectedMoneyBagCount()).isEqualTo(3);
        assertThat(response.collisionCount()).isEqualTo(3);
        assertThat(response.totalReward()).isEqualTo(113_000L);

        // 정산에 전달된 GameResult 에도 돈주머니 개수가 반영된다
        ArgumentCaptor<GameResult> resultCaptor = ArgumentCaptor.forClass(GameResult.class);
        then(gameSettlementWriter).should().settle(eq(USER_ID), eq(SESSION_ID), resultCaptor.capture(), anyList());
        assertThat(resultCaptor.getValue().getCollectedMoneyBagCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("획득 돈주머니 개수가 음수이면 INVALID_COIN_COUNT 예외를 던지고 정산하지 않는다")
    void 돈주머니_개수_유효하지_않음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, -1, 0)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_COIN_COUNT);

        then(gameSettlementWriter).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("새 충돌 차감이 보상을 초과하면 최종 보상은 0으로 하한 처리된다")
    void 종료_충돌_차감_0_하한() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        GameSession session = playingSession(SESSION_ID, USER_ID);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));

        // 정답 1(50000) + 코인 0, 충돌 20*3000=60000 → 50000-60000 < 0 → 0 하한
        given(gameSessionQuizResultRepository.findByGameSessionIdOrderByQuestionOrderAsc(SESSION_ID))
                .willReturn(List.of(answeredResult(SESSION_ID, 11L, 1, 1, true)));
        stubSettlement(session);
        given(gameQuizRepository.findAllById(any())).willReturn(List.of(quiz(11L)));
        given(quizChoiceRepository.findByGameQuizIdInOrderByChoiceNoAsc(anyList()))
                .willReturn(choicesFor(11L));

        GameFinishResponse response = gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(0, 0, 20));

        assertThat(response.collisionCount()).isEqualTo(20);
        assertThat(response.totalReward()).isZero();
    }

    @Test
    @DisplayName("새 충돌 횟수가 음수이면 INVALID_COLLISION_COUNT 예외를 던지고 정산하지 않는다")
    void 충돌_횟수_유효하지_않음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, USER_ID)));

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, -1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_COLLISION_COUNT);

        then(gameSettlementWriter).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("종료 시 존재하지 않는 게임 세션이면 GAME_SESSION_NOT_FOUND 예외를 던진다")
    void 종료_세션_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, 0)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_NOT_FOUND);
    }

    @Test
    @DisplayName("종료 시 다른 사용자의 세션에 접근하면 GAME_SESSION_ACCESS_DENIED 예외를 던진다")
    void 종료_다른_사용자_세션() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(SESSION_ID, 999L)));

        assertThatThrownBy(() -> gameSessionService.finishGame(
                USER_ID, SESSION_ID, new GameFinishRequest(7, 0, 0)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_ACCESS_DENIED);
    }

    // ----- finishGame helpers -----

    /** 정산 Writer 가 전달받은 결과를 저장하고 세션을 FINISHED 로 전이한 것처럼 동작하게 한다. */
    private void stubSettlement(GameSession session) {
        given(gameSettlementWriter.settle(eq(USER_ID), eq(SESSION_ID), any(GameResult.class), anyList()))
                .willAnswer(inv -> {
                    session.finish(Instant.now());
                    return new GameSettlementWriter.Settlement(session, inv.getArgument(2));
                });
    }

    private GameResult storedResult() {
        return GameResult.builder()
                .gameSessionId(SESSION_ID)
                .correctCount(1)
                .wrongCount(1)
                .collectedCoinCount(7)
                .collectedMoneyBagCount(3)
                .collisionCount(2)
                .totalReward(66_000L)
                .build();
    }

    private void assertStoredResult(GameFinishResponse response) {
        assertThat(response.correctCount()).isEqualTo(1);
        assertThat(response.wrongCount()).isEqualTo(1);
        assertThat(response.collectedCoinCount()).isEqualTo(7);
        assertThat(response.collectedMoneyBagCount()).isEqualTo(3);
        assertThat(response.collisionCount()).isEqualTo(2);
        assertThat(response.totalReward()).isEqualTo(66_000L);
        assertThat(response.status()).isEqualTo("FINISHED");
    }

    // ----- helpers -----

    private GameSessionQuizResult answeredResult(Long sessionId, Long quizId, int order,
            int selectedChoiceNo, boolean isCorrect) {
        GameSessionQuizResult result = GameSessionQuizResult.serve(sessionId, quizId, order);
        result.submitAnswer(selectedChoiceNo, isCorrect, Instant.now());
        return result;
    }

    private GameSession playingSession(Long id, Long ownerId) {
        return playingSession(id, ownerId, GameType.ECONOMY_RUNNING_QUIZ);
    }

    private GameSession playingSession(Long id, Long ownerId, GameType gameType) {
        GameSession session = GameSession.start(ownerId, gameType, Instant.now());
        ReflectionTestUtils.setField(session, "id", id);
        return session;
    }

    private GameSessionQuizResult servedResult(Long sessionId, Long quizId, int order) {
        return GameSessionQuizResult.serve(sessionId, quizId, order);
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
