package com.nhyh.joojoo.domain.game.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.game.entity.GameResult;
import com.nhyh.joojoo.domain.game.entity.GameSession;
import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.GameSessionStatus;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.repository.GameResultRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionRepository;
import com.nhyh.joojoo.domain.portfolio.event.PortfolioChangedEvent;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransaction;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GameSettlementWriterTest {

    private static final Long USER_ID = 7L;
    private static final Long SESSION_ID = 100L;

    @Mock
    GameSessionRepository gameSessionRepository;
    @Mock
    GameResultRepository gameResultRepository;
    @Mock
    WalletRepository walletRepository;
    @Mock
    MoneyTransactionRepository moneyTransactionRepository;
    @Mock
    WrongAnswerNoteRecorder wrongAnswerNoteRecorder;
    @Mock
    ApplicationEventPublisher eventPublisher;

    @InjectMocks
    GameSettlementWriter gameSettlementWriter;

    @Test
    @DisplayName("정상 정산: 결과를 저장하고 보상을 지갑에 적립하며 원장을 기록한 뒤 세션을 FINISHED로 전이하고 자산 push 이벤트를 발행한다")
    void 정상_정산() {
        GameSession session = playingSession(GameType.ECONOMY_RUNNING_QUIZ);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));
        given(gameResultRepository.save(any(GameResult.class))).willAnswer(inv -> inv.getArgument(0));
        Wallet wallet = Wallet.createEmpty(USER_ID);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));
        List<GameSessionQuizResult> wrongResults = List.of(wrongResult(15L));

        GameSettlementWriter.Settlement settlement =
                gameSettlementWriter.settle(USER_ID, SESSION_ID, result(160_500L), wrongResults);

        // 세션 전이
        assertThat(settlement.session().getStatus()).isEqualTo(GameSessionStatus.FINISHED);
        assertThat(settlement.session().getFinishedAt()).isNotNull();
        assertThat(settlement.result().getTotalReward()).isEqualTo(160_500L);

        // 지갑 적립
        assertThat(wallet.getBalance()).isEqualTo(160_500L);

        // 원장 기록: 세션 기반 결정적 request_id 로 중복 기록을 차단한다
        ArgumentCaptor<MoneyTransaction> txCaptor = ArgumentCaptor.forClass(MoneyTransaction.class);
        then(moneyTransactionRepository).should().save(txCaptor.capture());
        MoneyTransaction tx = txCaptor.getValue();
        assertThat(tx.getUserId()).isEqualTo(USER_ID);
        assertThat(tx.getChangeAmount()).isEqualTo(160_500L);
        assertThat(tx.getWalletAfter()).isEqualTo(160_500L);
        assertThat(tx.getTransactionType()).isEqualTo(MoneyTransactionType.GAME_REWARD);
        assertThat(tx.getTradeId()).isNull();
        assertThat(tx.getReversedTransactionId()).isNull();
        assertThat(tx.getRequestId()).isEqualTo(UUID.nameUUIDFromBytes(
                ("GAME_REWARD:" + SESSION_ID).getBytes(StandardCharsets.UTF_8)));

        // 경제 러닝 퀴즈는 오답노트에 기록하고, 보상이 있으므로 자산 push 이벤트를 발행한다
        then(wrongAnswerNoteRecorder).should().record(USER_ID, wrongResults);
        then(eventPublisher).should().publishEvent(new PortfolioChangedEvent(USER_ID));
    }

    @Test
    @DisplayName("엔터테인먼트 러닝 퀴즈는 오답노트 대상이 아니므로 오답노트를 기록하지 않는다")
    void 엔터테인먼트_오답노트_미기록() {
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(GameType.ENTERTAINMENT_RUNNING_QUIZ)));
        given(gameResultRepository.save(any(GameResult.class))).willAnswer(inv -> inv.getArgument(0));
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(Wallet.createEmpty(USER_ID)));

        gameSettlementWriter.settle(USER_ID, SESSION_ID, result(113_000L), List.of(wrongResult(15L)));

        then(wrongAnswerNoteRecorder).should(never()).record(any(), anyList());
    }

    @Test
    @DisplayName("보상이 0이면 정산은 되지만 자산 변화가 없어 push 이벤트를 발행하지 않는다")
    void 보상_0_이벤트_미발행() {
        GameSession session = playingSession(GameType.ECONOMY_RUNNING_QUIZ);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));
        given(gameResultRepository.save(any(GameResult.class))).willAnswer(inv -> inv.getArgument(0));
        Wallet wallet = Wallet.createEmpty(USER_ID);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        gameSettlementWriter.settle(USER_ID, SESSION_ID, result(0L), List.of());

        assertThat(session.getStatus()).isEqualTo(GameSessionStatus.FINISHED);
        assertThat(wallet.getBalance()).isZero();
        then(eventPublisher).should(never()).publishEvent(any());
    }

    @Test
    @DisplayName("결과 저장이 UNIQUE 제약(동시 중복 종료)으로 실패하면 지갑·원장을 건드리지 않고 예외를 그대로 던진다")
    void 결과_저장_중복_충돌_예외_전파() {
        GameSession session = playingSession(GameType.ECONOMY_RUNNING_QUIZ);
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));
        given(gameResultRepository.save(any(GameResult.class)))
                .willThrow(new DataIntegrityViolationException("uk_game_results_game_session_id"));

        assertThatThrownBy(() -> gameSettlementWriter.settle(
                USER_ID, SESSION_ID, result(160_500L), List.of()))
                .isInstanceOf(DataIntegrityViolationException.class);

        then(walletRepository).should(never()).findByUserIdForUpdate(any());
        then(moneyTransactionRepository).should(never()).save(any());
        then(wrongAnswerNoteRecorder).should(never()).record(any(), anyList());
        then(eventPublisher).should(never()).publishEvent(any());
        assertThat(session.getStatus()).isNotEqualTo(GameSessionStatus.FINISHED);
    }

    @Test
    @DisplayName("정산 대상 게임 세션이 없으면 GAME_SESSION_NOT_FOUND 예외를 던지고 결과를 저장하지 않는다")
    void 세션_없음() {
        given(gameSessionRepository.findById(SESSION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSettlementWriter.settle(
                USER_ID, SESSION_ID, result(160_500L), List.of()))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GAME_SESSION_NOT_FOUND);

        then(gameResultRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("지갑이 없으면 WALLET_NOT_FOUND 예외를 던지고 원장을 기록하지 않는다")
    void 지갑_없음() {
        given(gameSessionRepository.findById(SESSION_ID))
                .willReturn(Optional.of(playingSession(GameType.ECONOMY_RUNNING_QUIZ)));
        given(gameResultRepository.save(any(GameResult.class))).willAnswer(inv -> inv.getArgument(0));
        given(walletRepository.findByUserIdForUpdate(eq(USER_ID))).willReturn(Optional.empty());

        assertThatThrownBy(() -> gameSettlementWriter.settle(
                USER_ID, SESSION_ID, result(160_500L), List.of()))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.WALLET_NOT_FOUND);

        then(moneyTransactionRepository).should(never()).save(any());
    }

    // ----- helpers -----

    private GameSession playingSession(GameType gameType) {
        GameSession session = GameSession.start(USER_ID, gameType, Instant.now());
        ReflectionTestUtils.setField(session, "id", SESSION_ID);
        return session;
    }

    private GameResult result(long totalReward) {
        return GameResult.builder()
                .gameSessionId(SESSION_ID)
                .correctCount(2)
                .wrongCount(1)
                .collectedCoinCount(7)
                .collectedMoneyBagCount(0)
                .collisionCount(0)
                .totalReward(totalReward)
                .build();
    }

    private GameSessionQuizResult wrongResult(Long quizId) {
        GameSessionQuizResult result = GameSessionQuizResult.serve(SESSION_ID, quizId, 1);
        result.submitAnswer(2, false, Instant.now());
        return result;
    }
}
