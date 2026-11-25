export type WrongNote = {
    id: number;
    category: string;
    question: string;
    selectedAnswer: string;
    correctAnswer: string;
    explanation: string;
    createdAt: string;
    wrongCount?: number;
};

const STORAGE_KEY = 'flightGame.wrongNotes.v1';

export function loadWrongNotes(): WrongNote[] {
    try {
        const value: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]');
        if (!Array.isArray(value)) return [];
        return value.filter((note): note is WrongNote => note !== null && typeof note === 'object'
            && Number.isSafeInteger(note.id)
            && ['category', 'question', 'selectedAnswer', 'correctAnswer', 'explanation', 'createdAt']
                .every(key => typeof note[key] === 'string')
            && Number.isFinite(Date.parse(note.createdAt)));
    } catch {
        return [];
    }
}

export function saveWrongNotes(notes: WrongNote[]): boolean {
    try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(notes));
        return true;
    } catch {
        return false;
    }
}

export function appendWrongNotes(notes: Omit<WrongNote, 'id'>[]): boolean {
    if (notes.length === 0) return true;
    const existing = loadWrongNotes();
    const firstId = existing.reduce((next, note) => Math.max(next, note.id + 1), Date.now());
    return saveWrongNotes([...existing, ...notes.map((note, index) => ({ ...note, id: firstId + index }))]);
}
