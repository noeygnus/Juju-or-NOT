import { useEffect, useMemo, useState } from "react";
import { createPortal } from "react-dom";
import "./WrongNoteList.css";
import { loadWrongNotes, saveWrongNotes, type WrongNote } from "../../../shared/lib/wrongNotes";
import { getAuthSession } from "../../auth/authStorage";
import { deleteWrongAnswerNote, getWrongAnswerNotes } from "../api/wrongNotes";

type WrongNoteListItem = WrongNote & {
    uiKey: string;
};

const SORT_OPTIONS: { value: "latest" | "oldest"; label: string }[] = [
    { value: "latest", label: "최신순" },
    { value: "oldest", label: "오래된순" },
];

export function WrongNoteList() {
    const [notes, setNotes] = useState<WrongNoteListItem[]>(() =>
        loadWrongNotes().map((note, index) => ({ ...note, uiKey: `local:${note.id}:${index}` })),
    );
    const [storageError, setStorageError] = useState(false);
    const [serverNotes, setServerNotes] = useState(false);
    const [deletingId, setDeletingId] = useState<number | null>(null);
    const [deleteError, setDeleteError] = useState("");
    const [pendingDeleteId, setPendingDeleteId] = useState<number | null>(null);
    const [sortOrder, setSortOrder] = useState<"latest" | "oldest">("latest");
    const [expandedKey, setExpandedKey] = useState<string | null>(null);
    const [isSortOpen, setIsSortOpen] = useState(false);

    useEffect(() => {
        const session = getAuthSession();
        if (!session) return;
        getWrongAnswerNotes()
            .then((page) => {
                setNotes(page.content.map((note, index) => ({
                    id: note.wrongAnswerNoteId ?? note.gameQuizId,
                    uiKey: `server:${note.wrongAnswerNoteId ?? note.gameQuizId}:${index}`,
                    category: "경제/금융",
                    question: note.question,
                    selectedAnswer: note.userAnswerContent,
                    correctAnswer: note.correctChoiceContent,
                    explanation: note.explanation,
                    createdAt: note.wrongAt,
                    wrongCount: note.wrongCount,
                })));
                setServerNotes(true);
            })
            .catch((error) => console.error("Failed to load wrong-answer notes", error));
    }, []);

    useEffect(() => {
        if (pendingDeleteId === null) return;

        const handleKeyDown = (event: KeyboardEvent) => {
            if (event.key === "Escape" && deletingId === null) setPendingDeleteId(null);
        };
        document.addEventListener("keydown", handleKeyDown);
        return () => document.removeEventListener("keydown", handleKeyDown);
    }, [pendingDeleteId, deletingId]);

    const sortedNotes = useMemo(() => {
        return [...notes].sort((a, b) => {
            const difference = new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime();
            return sortOrder === "latest" ? difference : -difference;
        });
    }, [notes, sortOrder]);

    const toggleNote = (uiKey: string) => {
        setExpandedKey((current) => current === uiKey ? null : uiKey);
    };

    const removeNoteFromState = (id: number) => {
        setNotes((current) => current.filter((note) => note.id !== id));
        setExpandedKey((current) => {
            const removedNote = notes.find((note) => note.id === id);
            return removedNote?.uiKey === current ? null : current;
        });
    };

    const deleteNote = async (id: number) => {
        setDeleteError("");

        if (serverNotes) {
            setDeletingId(id);
            try {
                await deleteWrongAnswerNote(id);
                removeNoteFromState(id);
                return true;
            } catch {
                setDeleteError("오답노트를 삭제하지 못했어요. 잠시 후 다시 시도해 주세요.");
                return false;
            } finally {
                setDeletingId(null);
            }
        }

        const remaining = notes.filter((note) => note.id !== id);
        const storedNotes = remaining.map((note) => ({
            id: note.id,
            category: note.category,
            question: note.question,
            selectedAnswer: note.selectedAnswer,
            correctAnswer: note.correctAnswer,
            explanation: note.explanation,
            createdAt: note.createdAt,
            wrongCount: note.wrongCount,
        }));
        if (!saveWrongNotes(storedNotes)) {
            setStorageError(true);
            return false;
        }
        setStorageError(false);
        removeNoteFromState(id);
        return true;
    };

    const confirmDelete = async () => {
        if (pendingDeleteId === null) return;
        if (await deleteNote(pendingDeleteId)) setPendingDeleteId(null);
    };

    return (
        <section className="wrong-notes" aria-label="경제 오답노트">
            {storageError && <p role="alert">오답을 삭제하지 못했어요. 브라우저 저장 공간을 확인하고 다시 시도해 주세요.</p>}
            {deleteError && <p role="alert">{deleteError}</p>}
            {notes.length > 0 && (
                <div className="wrong-notes__toolbar">
                    <div className="wrong-notes__sort-menu">
                        <button
                            type="button"
                            className="wrong-notes__sort-custom"
                            onClick={() => setIsSortOpen((open) => !open)}
                            aria-expanded={isSortOpen}
                        >
                            {SORT_OPTIONS.find((option) => option.value === sortOrder)?.label}
                        </button>
                        {isSortOpen && (
                            <div className="wrong-notes__sort-options">
                                {SORT_OPTIONS.map((option) => (
                                    <button
                                        key={option.value}
                                        type="button"
                                        className={option.value === sortOrder ? "is-active" : ""}
                                        onClick={() => {
                                            setSortOrder(option.value);
                                            setIsSortOpen(false);
                                        }}
                                    >
                                        {option.label}
                                    </button>
                                ))}
                            </div>
                        )}
                    </div>
                    <div className="wrong-notes__count">총 오답 <strong>{notes.length}</strong>문제</div>
                </div>
            )}

            {sortedNotes.length === 0 ? (
                <div className="wrong-notes__empty">아직 저장한 오답이 없습니다!</div>
            ) : (
                <div className="wrong-notes__list">
                    {sortedNotes.map((note) => {
                        const isExpanded = expandedKey === note.uiKey;
                        return (
                            <article className={`wrong-note${isExpanded ? " is-expanded" : ""}`} key={note.uiKey}>
                                <div className="wrong-note__summary">
                                    <div className="wrong-note__meta"><span>{note.category}</span><time dateTime={note.createdAt}>{new Date(note.createdAt).toLocaleDateString("ko-KR")}</time></div>
                                    <h2><b>Q.</b> {note.question}</h2>
                                    <div className="wrong-note__actions">
                                        <button type="button" onClick={() => toggleNote(note.uiKey)} aria-expanded={isExpanded} aria-label={isExpanded ? "해설 접기" : "해설 보기"}>{isExpanded ? "⌃" : "⌄"}</button>
                                        <button className="wrong-note__delete" type="button" onClick={() => setPendingDeleteId(note.id)} aria-label="오답 삭제" disabled={deletingId === note.id}><img className="wrong-note__trash-icon" src="/assets/mypage/trash.png" alt="" /></button>
                                    </div>
                                </div>

                                {isExpanded && (
                                    <div className="wrong-note__detail">
                                        <div className="wrong-note__answer wrong-note__answer--mine"><span>내가 선택한 답</span><strong>{note.selectedAnswer}</strong></div>
                                        <div className="wrong-note__answer wrong-note__answer--correct"><span>정답</span><strong>{note.correctAnswer}</strong></div>
                                        <div className="wrong-note__explanation"><strong>해설</strong><p>{note.explanation}</p></div>
                                    </div>
                                )}
                            </article>
                        );
                    })}
                </div>
            )}

            {pendingDeleteId !== null && createPortal(
                <div
                    className="wrong-note-delete-modal__backdrop"
                    role="presentation"
                    onMouseDown={(event) => {
                        if (event.target === event.currentTarget && deletingId === null) setPendingDeleteId(null);
                    }}
                >
                    <section
                        className="wrong-note-delete-modal__dialog"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby="wrong-note-delete-title"
                        aria-describedby="wrong-note-delete-description"
                    >
                        <h2 id="wrong-note-delete-title">오답노트를 삭제할까요?</h2>
                        <p id="wrong-note-delete-description">삭제한 오답노트는 복구할 수 없습니다.</p>
                        <div className="wrong-note-delete-modal__actions">
                            <button type="button" onClick={() => void confirmDelete()} disabled={deletingId !== null}>
                                {deletingId !== null ? "삭제 중" : "삭제"}
                            </button>
                            <button type="button" onClick={() => setPendingDeleteId(null)} disabled={deletingId !== null} autoFocus>취소</button>
                        </div>
                    </section>
                </div>,
                document.body,
            )}
        </section>
    );
}
