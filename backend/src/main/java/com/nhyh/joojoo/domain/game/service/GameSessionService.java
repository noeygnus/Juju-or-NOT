package com.nhyh.joojoo.domain.game.service;

import com.nhyh.joojoo.domain.game.dto.AnswerSubmitRequest;
import com.nhyh.joojoo.domain.game.dto.AnswerSubmitResponse;
import com.nhyh.joojoo.domain.game.dto.ChoiceResponse;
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
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GameSessionService {

    private static final int QUESTION_COUNT = 5;
    private static final long REWARD_PER_CORRECT = 50_000L;
    private static final long REWARD_PER_COIN = 1_000L;
    private static final long REWARD_PER_MONEY_BAG = 5_000L;
    private static final long PENALTY_PER_COLLISION = 3_000L;
    private static final long ECONOMY_REWARD_MULTIPLIER_NUMERATOR = 3L;
    private static final long ECONOMY_REWARD_MULTIPLIER_DENOMINATOR = 2L;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final GameSessionRepository gameSessionRepository;
    private final GameQuizRepository gameQuizRepository;
    private final QuizChoiceRepository quizChoiceRepository;
    private final GameSessionQuizResultRepository gameSessionQuizResultRepository;
    private final GameResultRepository gameResultRepository;
    private final GameSettlementWriter gameSettlementWriter;

    /**
     * 게임 세션을 PLAYING 상태로 새로 생성하고, 선택한 카테고리의 퀴즈 5개를 무작위로 출제하여 반환한다.
     * 출제된 퀴즈와 출제 순서는 세션 시작 시점에 사전 기록되어 이후 답안 검증의 기준이 된다.
     */
    @Transactional
    public GameSessionStartResponse startGame(Long userId, QuizCategory category) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }
        if (!walletRepository.existsById(userId)) {
            throw new CustomException(ErrorCode.WALLET_NOT_FOUND);
        }

        GameType gameType = category.toGameType();
        GameSession session = gameSessionRepository.save(
                GameSession.start(userId, gameType, Instant.now()));

        List<GameQuiz> quizzes = gameQuizRepository.findRandomByCategory(category.name(), QUESTION_COUNT);
        if (quizzes.size() < QUESTION_COUNT) {
            throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
        }

        // 출제 퀴즈와 순서를 사전 기록한다. (question_order 1~5, 답안 컬럼은 아직 null)
        List<GameSessionQuizResult> servedResults = new ArrayList<>();
        for (int i = 0; i < quizzes.size(); i++) {
            servedResults.add(GameSessionQuizResult.serve(
                    session.getId(), quizzes.get(i).getId(), i + 1));
        }
        gameSessionQuizResultRepository.saveAll(servedResults);

        // 선지를 한 번에 조회하여 퀴즈별로 묶는다. (N+1 방지)
        List<Long> quizIds = quizzes.stream().map(GameQuiz::getId).toList();
        Map<Long, List<QuizChoice>> choicesByQuiz = quizChoiceRepository
                .findByGameQuizIdInOrderByChoiceNoAsc(quizIds).stream()
                .collect(Collectors.groupingBy(QuizChoice::getGameQuizId));

        List<QuestionResponse> questions = new ArrayList<>();
        for (int i = 0; i < quizzes.size(); i++) {
            GameQuiz quiz = quizzes.get(i);
            List<ChoiceResponse> choices = choicesByQuiz.getOrDefault(quiz.getId(), List.of()).stream()
                    .map(c -> new ChoiceResponse(c.getId(), c.getChoiceNo(), c.getContent()))
                    .toList();
            questions.add(new QuestionResponse(quiz.getId(), i + 1, quiz.getQuestion(), choices));
        }

        return new GameSessionStartResponse(
                session.getId(),
                gameType.name(),
                session.getStatus().name(),
                session.getStartedAt(),
                questions);
    }

    /**
     * 사용자가 선택한 답안을 제출받아 서버가 정답 여부를 판정하고 결과를 저장한다.
     * 같은 선지로 재요청하면 기존 결과를 그대로 반환하고, 다른 선지로 변경을 시도하면 예외를 던져
     * 네트워크 재시도에도 안전하도록 멱등성을 보장한다.
     */
    @Transactional
    public AnswerSubmitResponse submitAnswer(Long userId, Long gameSessionId, AnswerSubmitRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }

        GameSession session = gameSessionRepository.findById(gameSessionId)
                .orElseThrow(() -> new CustomException(ErrorCode.GAME_SESSION_NOT_FOUND));
        if (!session.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.GAME_SESSION_ACCESS_DENIED);
        }
        if (session.getStatus() != GameSessionStatus.PLAYING) {
            throw new CustomException(ErrorCode.GAME_SESSION_NOT_PLAYING);
        }

        // 세션 시작 시 사전 기록된 출제 행. 없으면 해당 세션에 배정되지 않은 문제이다.
        GameSessionQuizResult result = gameSessionQuizResultRepository
                .findByGameSessionIdAndGameQuizId(gameSessionId, request.gameQuizId())
                .orElseThrow(() -> new CustomException(ErrorCode.QUIZ_NOT_IN_SESSION));
        if (!result.getQuestionOrder().equals(request.questionOrder())) {
            throw new CustomException(ErrorCode.QUIZ_NOT_IN_SESSION);
        }

        GameQuiz quiz = gameQuizRepository.findById(request.gameQuizId())
                .orElseThrow(() -> new CustomException(ErrorCode.INTERNAL_SERVER_ERROR));
        List<QuizChoice> choices = quizChoiceRepository
                .findByGameQuizIdOrderByChoiceNoAsc(request.gameQuizId());
        String correctChoice = choices.stream()
                .filter(c -> c.getChoiceNo().equals(quiz.getCorrectChoiceNo()))
                .map(QuizChoice::getContent)
                .findFirst()
                .orElseThrow(() -> new CustomException(ErrorCode.INTERNAL_SERVER_ERROR));

        // 이미 답변한 문제는 같은 선지 재요청이면 기존 결과를, 다른 선지면 예외를 반환한다. (멱등성)
        if (result.getSelectedChoiceNo() != null) {
            if (!result.getSelectedChoiceNo().equals(request.selectedChoiceNo())) {
                throw new CustomException(ErrorCode.QUIZ_ALREADY_ANSWERED);
            }
            return toResponse(gameSessionId, quiz, result.getQuestionOrder(),
                    result.getSelectedChoiceNo(), result.getIsCorrect(), correctChoice);
        }

        // 신규 답변: 선지 번호 유효성 검증 후 서버가 채점한다.
        boolean validChoice = choices.stream()
                .anyMatch(c -> c.getChoiceNo().equals(request.selectedChoiceNo()));
        if (!validChoice) {
            throw new CustomException(ErrorCode.INVALID_CHOICE_NUMBER);
        }

        boolean isCorrect = request.selectedChoiceNo().equals(quiz.getCorrectChoiceNo());
        result.submitAnswer(request.selectedChoiceNo(), isCorrect, Instant.now());

        return toResponse(gameSessionId, quiz, result.getQuestionOrder(),
                request.selectedChoiceNo(), isCorrect, correctChoice);
    }

    private AnswerSubmitResponse toResponse(Long gameSessionId, GameQuiz quiz, Integer questionOrder,
            Integer selectedChoiceNo, Boolean isCorrect, String correctChoice) {
        return new AnswerSubmitResponse(
                gameSessionId,
                quiz.getId(),
                questionOrder,
                selectedChoiceNo,
                isCorrect,
                quiz.getCorrectChoiceNo(),
                correctChoice,
                quiz.getExplanation());
    }

    /**
     * 게임 세션을 종료한다. 저장된 답안 기록을 기준으로 정답/오답을 집계하고 보상을 계산하여
     * GameResult 저장, 지갑 적립, 자산 원장 기록, 세션 FINISHED 전이는 {@link GameSettlementWriter}의
     * 독립 트랜잭션에서 원자적으로 처리한다.
     * 이미 종료된 세션을 다시 요청하면 재계산·재적립 없이 기존 결과를 그대로 반환한다. (멱등)
     * 동시 중복 종료로 UNIQUE 제약이 위반되면 먼저 커밋된 결과를 재조회해 같은 결과를 반환한다. (멱등)
     *
     * <p><b>트랜잭션 경계</b>: 이 메서드에는 트랜잭션 선언을 두지 않는다.
     * 바깥 트랜잭션이 있으면 정산 실패 후 재조회가 불가능하다(오염). 또한 {@code NOT_SUPPORTED} 처럼 트랜잭션 범위만
     * 열어 두어도 메서드 동안 EntityManager 가 커넥션을 붙잡아, 정산(REQUIRES_NEW)과 합쳐 요청당 커넥션 2개를 점유한다.
     * 동시 요청이 풀 크기만큼 몰리면 모두 두 번째 커넥션을 기다리며 풀이 고갈된다. 선언이 없으면 저장소 호출마다
     * 짧게 커넥션을 빌렸다 반납하므로, 정산 중에는 커넥션 1개만 쓴다.
     */
    public GameFinishResponse finishGame(Long userId, Long gameSessionId, GameFinishRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }

        GameSession session = gameSessionRepository.findById(gameSessionId)
                .orElseThrow(() -> new CustomException(ErrorCode.GAME_SESSION_NOT_FOUND));
        if (!session.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.GAME_SESSION_ACCESS_DENIED);
        }

        Integer collectedCoinCount = request.collectedCoinCount();
        if (collectedCoinCount == null || collectedCoinCount < 0) {
            throw new CustomException(ErrorCode.INVALID_COIN_COUNT);
        }
        Integer collectedMoneyBagCount = request.collectedMoneyBagCount();
        if (collectedMoneyBagCount == null || collectedMoneyBagCount < 0) {
            throw new CustomException(ErrorCode.INVALID_COIN_COUNT);
        }
        Integer collisionCount = request.collisionCount();
        if (collisionCount == null || collisionCount < 0) {
            throw new CustomException(ErrorCode.INVALID_COLLISION_COUNT);
        }

        List<GameSessionQuizResult> results = gameSessionQuizResultRepository
                .findByGameSessionIdOrderByQuestionOrderAsc(gameSessionId);

        // 이미 종료된 세션이면 재계산·재적립 없이 기존 결과를 반환한다. (멱등)
        if (session.getStatus() == GameSessionStatus.FINISHED) {
            GameResult existing = gameResultRepository.findByGameSessionId(gameSessionId)
                    .orElseThrow(() -> new CustomException(ErrorCode.INTERNAL_SERVER_ERROR));
            return toFinishResponse(session, existing, results);
        }

        // 신규 종료: 저장된 답안 기록으로 집계한다. 미응답(선택 없음)은 정답/오답 어디에도 포함하지 않는다.
        int correctCount = (int) results.stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsCorrect()))
                .count();
        List<GameSessionQuizResult> wrongResults = results.stream()
                .filter(r -> r.getSelectedChoiceNo() != null && Boolean.FALSE.equals(r.getIsCorrect()))
                .toList();
        int wrongCount = wrongResults.size();
        // 정답·코인·돈주머니 보상에서 새 충돌 차감을 뺀다. 차감으로 음수가 되면 0으로 하한을 둔다.
        long totalReward = Math.max(0L,
                correctCount * REWARD_PER_CORRECT
                        + (long) collectedCoinCount * REWARD_PER_COIN
                        + (long) collectedMoneyBagCount * REWARD_PER_MONEY_BAG
                        - (long) collisionCount * PENALTY_PER_COLLISION);
        if (session.getGameType() == GameType.ECONOMY_RUNNING_QUIZ) {
            totalReward = totalReward * ECONOMY_REWARD_MULTIPLIER_NUMERATOR
                    / ECONOMY_REWARD_MULTIPLIER_DENOMINATOR;
        }

        GameResult newResult = GameResult.builder()
                .gameSessionId(gameSessionId)
                .correctCount(correctCount)
                .wrongCount(wrongCount)
                .collectedCoinCount(collectedCoinCount)
                .collectedMoneyBagCount(collectedMoneyBagCount)
                .collisionCount(collisionCount)
                .totalReward(totalReward)
                .build();

        try {
            // 결과 저장·지갑 적립·원장 기록·세션 종료·오답노트 기록을 독립 트랜잭션에서 원자적으로 정산한다.
            GameSettlementWriter.Settlement settlement =
                    gameSettlementWriter.settle(userId, gameSessionId, newResult, wrongResults);
            return toFinishResponse(settlement.session(), settlement.result(), results);
        } catch (DataIntegrityViolationException e) {
            // 동시 중복 종료: 다른 요청이 먼저 정산을 커밋했다. 정산 트랜잭션은 이미 롤백·종료되었으므로
            // 오염되지 않은 커넥션에서 먼저 커밋된 결과를 재조회해 같은 결과로 수렴시킨다. (재적립 없음)
            // 저장된 결과가 없으면 중복 종료가 아닌 예상하지 못한 제약 위반이므로 원래 예외를 그대로 던진다.
            GameResult existing = gameResultRepository.findByGameSessionId(gameSessionId)
                    .orElseThrow(() -> e);
            GameSession finished = gameSessionRepository.findById(gameSessionId)
                    .orElseThrow(() -> e);
            return toFinishResponse(finished, existing, results);
        }
    }

    private GameFinishResponse toFinishResponse(GameSession session, GameResult result,
            List<GameSessionQuizResult> results) {
        // 답한 문제만 결과에 포함한다. (미응답 제외)
        List<GameSessionQuizResult> answered = results.stream()
                .filter(r -> r.getSelectedChoiceNo() != null)
                .toList();

        List<Long> quizIds = answered.stream().map(GameSessionQuizResult::getGameQuizId).toList();
        Map<Long, GameQuiz> quizById = gameQuizRepository.findAllById(quizIds).stream()
                .collect(Collectors.toMap(GameQuiz::getId, quiz -> quiz));
        Map<Long, List<QuizChoice>> choicesByQuiz = quizChoiceRepository
                .findByGameQuizIdInOrderByChoiceNoAsc(quizIds).stream()
                .collect(Collectors.groupingBy(QuizChoice::getGameQuizId));

        List<QuizResultResponse> quizResults = new ArrayList<>();
        for (GameSessionQuizResult r : answered) {
            GameQuiz quiz = quizById.get(r.getGameQuizId());
            List<QuizChoice> choices = choicesByQuiz.getOrDefault(r.getGameQuizId(), List.of());
            quizResults.add(new QuizResultResponse(
                    r.getGameQuizId(),
                    r.getQuestionOrder(),
                    quiz.getQuestion(),
                    r.getSelectedChoiceNo(),
                    choiceContent(choices, r.getSelectedChoiceNo()),
                    quiz.getCorrectChoiceNo(),
                    choiceContent(choices, quiz.getCorrectChoiceNo()),
                    r.getIsCorrect(),
                    quiz.getExplanation()));
        }

        return new GameFinishResponse(
                session.getId(),
                session.getGameType().name(),
                session.getStatus().name(),
                session.getStartedAt(),
                session.getFinishedAt(),
                result.getCorrectCount(),
                result.getWrongCount(),
                result.getCollectedCoinCount(),
                result.getCollectedMoneyBagCount(),
                result.getCollisionCount(),
                result.getTotalReward(),
                quizResults);
    }

    private String choiceContent(List<QuizChoice> choices, Integer choiceNo) {
        return choices.stream()
                .filter(c -> c.getChoiceNo().equals(choiceNo))
                .map(QuizChoice::getContent)
                .findFirst()
                .orElse(null);
    }
}
