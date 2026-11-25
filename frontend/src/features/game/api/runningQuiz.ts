import { apiPost } from '../../stock/api/httpClient';

export type RunningQuizCategory = 'ECONOMY' | 'ENTERTAINMENT';

export interface RunningQuizChoice {
    choiceId: number;
    choiceNo: number;
    content: string;
}

export interface RunningQuizQuestion {
    questionId: number;
    questionOrder: number;
    question: string;
    choices: RunningQuizChoice[];
}

export interface GameSessionStart {
    gameSessionId: number;
    gameType: string;
    status: 'PLAYING';
    startedAt: string;
    questions: RunningQuizQuestion[];
}

export interface SubmittedAnswer {
    gameSessionId: number;
    gameQuizId: number;
    questionOrder: number;
    selectedChoiceNo: number;
    isCorrect: boolean;
    correctChoiceNo: number;
    correctChoice: string;
    explanation: string;
}

export interface FinishedQuizResult {
    gameQuizId: number;
    questionOrder: number;
    question: string;
    selectedChoiceNo: number;
    selectedChoice: string;
    correctChoiceNo: number;
    correctChoice: string;
    isCorrect: boolean;
    explanation: string;
}

export interface FinishedGameSession {
    gameSessionId: number;
    gameType: string;
    status: 'FINISHED';
    startedAt: string;
    finishedAt: string;
    correctCount: number;
    wrongCount: number;
    collectedCoinCount: number;
    collectedMoneyBagCount: number;
    collisionCount: number;
    totalReward: number;
    quizResults: FinishedQuizResult[];
}

export function startRunningQuiz(category: RunningQuizCategory) {
    return apiPost<GameSessionStart>(`/api/v1/game-sessions?category=${category}`);
}

export function submitRunningQuizAnswer(gameSessionId: number, body: {
    gameQuizId: number;
    questionOrder: number;
    selectedChoiceNo: number;
}) {
    return apiPost<SubmittedAnswer>(`/api/v1/running-quiz-game/${gameSessionId}/answers`, body);
}

export function finishRunningQuiz(gameSessionId: number, body: {
    collectedCoinCount: number;
    collectedMoneyBagCount: number;
    collisionCount: number;
}) {
    return apiPost<FinishedGameSession>(`/api/v1/running-quiz-game/${gameSessionId}/finish`, body);
}
