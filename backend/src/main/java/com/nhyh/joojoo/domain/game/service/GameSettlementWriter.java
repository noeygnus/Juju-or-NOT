package com.nhyh.joojoo.domain.game.service;

import com.nhyh.joojoo.domain.game.entity.GameResult;
import com.nhyh.joojoo.domain.game.entity.GameSession;
import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.repository.GameResultRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionRepository;
import com.nhyh.joojoo.domain.portfolio.event.PortfolioChangedEvent;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransaction;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게임 종료 정산(결과 저장·지갑 적립·원장 기록·세션 FINISHED 전이·오답노트 기록)을 <b>독립 트랜잭션</b>에서 원자적으로 수행한다.
 *
 * <p>동시 중복 종료로 {@code game_results.game_session_id} 또는 원장 {@code request_id} UNIQUE 제약이 위반되면
 * 해당 트랜잭션은 abort(오염) 상태가 되어 그 안에서는 재조회할 수 없다. 정산을 REQUIRES_NEW 로 분리하면
 * 실패 시 이 트랜잭션만 롤백·종료되고, 호출부({@link GameSessionService#finishGame})는 오염되지 않은 커넥션에서
 * 먼저 커밋된 결과를 재조회해 멱등 응답으로 수렴할 수 있다.
 */
@Component
@RequiredArgsConstructor
public class GameSettlementWriter {

    private final GameSessionRepository gameSessionRepository;
    private final GameResultRepository gameResultRepository;
    private final WalletRepository walletRepository;
    private final MoneyTransactionRepository moneyTransactionRepository;
    private final WrongAnswerNoteRecorder wrongAnswerNoteRecorder;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 계산된 게임 결과를 저장하고 보상을 정산한다. 세션과 지갑은 이 트랜잭션 안에서 다시 조회해 갱신한다.
     * UNIQUE 제약 위반 시 {@code DataIntegrityViolationException} 을 던지며 정산 전체가 롤백된다.
     *
     * @param wrongResults 답안을 제출했고 오답인 결과만 포함한다. (경제 러닝 퀴즈 오답노트 기록용)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Settlement settle(Long userId, Long gameSessionId, GameResult gameResult,
            List<GameSessionQuizResult> wrongResults) {
        GameSession session = gameSessionRepository.findById(gameSessionId)
                .orElseThrow(() -> new CustomException(ErrorCode.GAME_SESSION_NOT_FOUND));

        // IDENTITY 전략이라 save 시점에 즉시 INSERT 되어, 동시 중복 종료는 지갑을 건드리기 전에 여기서 차단된다.
        GameResult saved = gameResultRepository.save(gameResult);
        long totalReward = saved.getTotalReward();

        Instant now = Instant.now();

        // 보상을 지갑에 적립하고 자산 변동 원장에 기록한다. (원자적 정산)
        // 주문 체결·지정가 예약/해제와 같은 지갑 행을 바꾸므로, 그쪽과 같이 비관적 쓰기 락(FOR UPDATE)으로 조회해
        // 동시 변경을 직렬화한다. 잠금 없이 읽으면 다른 변경이 먼저 커밋될 때 @Version 충돌로 정산 전체가 실패한다.
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.WALLET_NOT_FOUND));
        wallet.deposit(totalReward);
        UUID requestId = UUID.nameUUIDFromBytes(
                ("GAME_REWARD:" + gameSessionId).getBytes(StandardCharsets.UTF_8));
        moneyTransactionRepository.save(MoneyTransaction.gameReward(
                requestId, userId, totalReward, wallet.getBalance(), now));

        session.finish(now);

        // 경제 러닝 퀴즈에서 틀린 문제를 사용자 오답노트에 반영한다. (같은 퀴즈는 최신 오답으로 갱신·횟수 누적)
        if (session.getGameType() == GameType.ECONOMY_RUNNING_QUIZ) {
            wrongAnswerNoteRecorder.record(userId, wrongResults);
        }

        // 보상 적립으로 총자산·매수 가능 금액이 바뀌었으므로 커밋 이후 최신 자산 현황을 실시간 push 한다.
        // 보상이 0이면 자산 변화가 없어 발행하지 않는다.
        if (totalReward > 0) {
            eventPublisher.publishEvent(new PortfolioChangedEvent(userId));
        }

        return new Settlement(session, saved);
    }

    /** 정산이 끝난(FINISHED) 세션과 저장된 게임 결과. */
    public record Settlement(GameSession session, GameResult result) {
    }
}
