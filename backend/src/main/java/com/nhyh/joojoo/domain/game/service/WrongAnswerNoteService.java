package com.nhyh.joojoo.domain.game.service;

import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteItem;
import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteResponse;
import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteSort;
import com.nhyh.joojoo.domain.game.entity.GameQuiz;
import com.nhyh.joojoo.domain.game.entity.GameSessionStatus;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.entity.QuizChoice;
import com.nhyh.joojoo.domain.game.entity.WrongAnswerNote;
import com.nhyh.joojoo.domain.game.repository.GameQuizRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionQuizResultRepository;
import com.nhyh.joojoo.domain.game.repository.QuizChoiceRepository;
import com.nhyh.joojoo.domain.game.repository.QuizWrongRateProjection;
import com.nhyh.joojoo.domain.game.repository.WrongAnswerNoteRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WrongAnswerNoteService {

    private static final GameType TARGET_GAME_TYPE = GameType.ECONOMY_RUNNING_QUIZ;
    private static final GameSessionStatus TARGET_STATUS = GameSessionStatus.FINISHED;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int WRONG_RATE_SCALE = 2;

    private final UserRepository userRepository;
    private final GameQuizRepository gameQuizRepository;
    private final QuizChoiceRepository quizChoiceRepository;
    private final GameSessionQuizResultRepository gameSessionQuizResultRepository;
    private final WrongAnswerNoteRepository wrongAnswerNoteRepository;

    /**
     * 로그인 사용자의 오답노트(경제 러닝 퀴즈)를 정렬·페이지네이션하여 반환한다.
     * 오답노트는 퀴즈 단위로 유일하며, 같은 문제를 여러 번 틀린 경우 최신 오답과 누적 오답 횟수(wrongCount)를 노출한다.
     */
    public WrongAnswerNoteResponse getWrongAnswerNotes(Long userId, int page, int size, WrongAnswerNoteSort sort) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }

        List<WrongAnswerNote> notes = wrongAnswerNoteRepository.findByUserId(userId);
        if (notes.isEmpty()) {
            return WrongAnswerNoteResponse.of(List.of(), page, size);
        }

        List<Long> quizIds = notes.stream()
                .map(WrongAnswerNote::getGameQuizId)
                .distinct()
                .toList();

        Map<Long, GameQuiz> quizById = gameQuizRepository.findAllById(quizIds).stream()
                .collect(Collectors.toMap(GameQuiz::getId, quiz -> quiz));
        Map<Long, List<QuizChoice>> choicesByQuiz = quizChoiceRepository
                .findByGameQuizIdInOrderByChoiceNoAsc(quizIds).stream()
                .collect(Collectors.groupingBy(QuizChoice::getGameQuizId));
        // 글로벌 오답률은 전체 사용자의 답안 기록(game_session_quiz_results)을 계속 집계해 계산한다.
        Map<Long, BigDecimal> wrongRateByQuiz = gameSessionQuizResultRepository
                .findGlobalWrongRates(TARGET_GAME_TYPE, TARGET_STATUS, quizIds).stream()
                .collect(Collectors.toMap(QuizWrongRateProjection::getGameQuizId, this::toWrongRate));

        List<WrongAnswerNoteItem> items = new ArrayList<>();
        for (WrongAnswerNote note : notes) {
            GameQuiz quiz = quizById.get(note.getGameQuizId());
            if (quiz == null) {
                continue; // 방어적: 참조 퀴즈가 사라진 경우 건너뛴다.
            }
            List<QuizChoice> choices = choicesByQuiz.getOrDefault(note.getGameQuizId(), List.of());
            items.add(new WrongAnswerNoteItem(
                    note.getId(),
                    note.getGameQuizId(),
                    quiz.getQuestion(),
                    quiz.getCorrectChoiceNo(),
                    choiceContent(choices, quiz.getCorrectChoiceNo()),
                    note.getSelectedChoiceNo(),
                    choiceContent(choices, note.getSelectedChoiceNo()),
                    quiz.getExplanation(),
                    wrongRateByQuiz.getOrDefault(note.getGameQuizId(), BigDecimal.ZERO),
                    note.getLastWrongAt(),
                    note.getWrongCount()));
        }

        sortItems(items, sort);

        return WrongAnswerNoteResponse.of(items, page, size);
    }

    /**
     * 로그인 사용자의 오답노트 항목 하나를 하드 삭제한다.
     * 오답노트는 전용 읽기 모델이므로 삭제해도 게임 세션 이력·글로벌 오답률 통계에는 영향이 없다.
     * 대상이 없으면(이미 삭제 등) 멱등하게 성공 처리하고, 다른 사용자의 항목이면 접근을 거부한다.
     */
    @Transactional
    public void deleteWrongAnswerNote(Long userId, Long wrongAnswerNoteId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }

        wrongAnswerNoteRepository.findById(wrongAnswerNoteId).ifPresent(note -> {
            if (!note.getUserId().equals(userId)) {
                throw new CustomException(ErrorCode.WRONG_ANSWER_NOTE_ACCESS_DENIED);
            }
            wrongAnswerNoteRepository.delete(note);
        });
    }

    private void sortItems(List<WrongAnswerNoteItem> items, WrongAnswerNoteSort sort) {
        Comparator<WrongAnswerNoteItem> byWrongAtAsc =
                Comparator.comparing(WrongAnswerNoteItem::wrongAt, Comparator.nullsFirst(Comparator.naturalOrder()));
        switch (sort) {
            case OLDEST -> items.sort(byWrongAtAsc);
            case HIGHEST_WRONG_RATE -> items.sort(
                    Comparator.comparing(WrongAnswerNoteItem::wrongRate)
                            .thenComparing(WrongAnswerNoteItem::wrongAt,
                                    Comparator.nullsFirst(Comparator.naturalOrder()))
                            .reversed());
            case LATEST -> items.sort(byWrongAtAsc.reversed());
        }
    }

    private BigDecimal toWrongRate(QuizWrongRateProjection projection) {
        if (projection.getAnsweredCount() == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(projection.getWrongCount())
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(projection.getAnsweredCount()), WRONG_RATE_SCALE, RoundingMode.HALF_UP);
    }

    private String choiceContent(List<QuizChoice> choices, Integer choiceNo) {
        return choices.stream()
                .filter(c -> c.getChoiceNo().equals(choiceNo))
                .map(QuizChoice::getContent)
                .findFirst()
                .orElse(null);
    }
}
