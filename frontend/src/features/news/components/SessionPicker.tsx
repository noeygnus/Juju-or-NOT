import { TOTAL_SESSIONS } from "../api/gameSession";
import "./SessionPicker.css";

interface SessionPickerProps {
    currentSessionNo: number;
    selectedSessionNo: number;
    onSelect: (sessionNo: number) => void;
}

const SESSION_NUMBERS = Array.from({ length: TOTAL_SESSIONS }, (_, i) => i + 1);

export function SessionPicker({ currentSessionNo, selectedSessionNo, onSelect }: SessionPickerProps) {
    return (
        <section className="session-picker" aria-label="장 선택">
            <div className="session-picker__header">
                <div>
                    <h2>N번째 장 브리핑</h2>
                    <p>번호를 누르면 해당 장의 AI 브리핑을 볼 수 있어요!</p>
                </div>
                <span className="session-picker__badge">
                    {currentSessionNo === 0 ? "아직 장이 시작되지 않았어요" : `지금은 ${currentSessionNo}번째 장이에요!`}
                </span>
            </div>

            <div className="session-picker__grid">
                {SESSION_NUMBERS.map((sessionNo) => (
                    <button
                        key={sessionNo}
                        type="button"
                        className={`session-picker__cell${sessionNo === selectedSessionNo ? " is-selected" : ""}${sessionNo === currentSessionNo ? " is-current" : ""}${sessionNo > currentSessionNo ? " is-disabled" : ""}`}
                        disabled={sessionNo > currentSessionNo}
                        onClick={() => onSelect(sessionNo)}
                        aria-current={sessionNo === selectedSessionNo}
                    >
                        {sessionNo}
                    </button>
                ))}
            </div>

            <div className="session-picker__mascot">
                <p>하루가 36번의 기회! 어떤 장을 보시겠어요?</p>
            </div>
        </section>
    );
}
