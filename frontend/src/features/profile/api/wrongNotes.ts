import { apiDelete, apiGet } from '../../stock/api/httpClient';

export interface WrongAnswerNote {
    wrongAnswerNoteId?: number;
    gameQuizId: number;
    question: string;
    correctChoiceContent: string;
    userAnswerContent: string;
    explanation: string;
    wrongAt: string;
    wrongCount: number;
}

interface WrongAnswerNotesPage {
    content: WrongAnswerNote[];
}

export function getWrongAnswerNotes() {
    return apiGet<WrongAnswerNotesPage>('/api/v1/users/me/wrong-answer-notes', {
        page: 0,
        size: 100,
        sort: 'LATEST',
    });
}

export function deleteWrongAnswerNote(wrongAnswerNoteId: number) {
    return apiDelete<void>('/api/v1/users/me/wrong-answer-notes/' + wrongAnswerNoteId);
}
