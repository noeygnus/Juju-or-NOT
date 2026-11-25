import { useEffect, useState } from "react";
import { ChatbotPanel } from "./ChatbotPanel";
import "./ChatbotButton.css";

export const OPEN_CHATBOT_EVENT = "open-chatbot";

export function ChatbotButton() {
    const [isOpen, setIsOpen] = useState(false);
    const [prefill, setPrefill] = useState("");

    useEffect(() => {
        const handleOpenEvent = (event: Event) => {
            const detail = (event as CustomEvent<{ prefill?: string }>).detail;
            setPrefill(detail?.prefill ?? "");
            setIsOpen(true);
        };
        window.addEventListener(OPEN_CHATBOT_EVENT, handleOpenEvent);
        return () => window.removeEventListener(OPEN_CHATBOT_EVENT, handleOpenEvent);
    }, []);

    return (
        <>
            <div className="chatbot-button__wrapper">
                <div className="chatbot-button__bubble" role="status">
                    무엇이든 물어보세요!
                </div>
                <button
                    className="chatbot-button"
                    type="button"
                    aria-label="챗봇에게 물어보기"
                    onClick={() => setIsOpen(true)}
                >
                    <img className="chatbot-button__icon" src="/assets/chatbot/chatbot.png" alt="" aria-hidden="true" />
                </button>
            </div>
            {isOpen && (
                <ChatbotPanel
                    prefill={prefill}
                    onClose={() => {
                        setIsOpen(false);
                        // 프리필은 이 한 번의 열림에만 쓰이게 소비 후 비운다 — 안 그러면 다음에 버튼을
                        // 직접 눌러 열 때(새 이벤트 없이)도 지난번 프리필이 그대로 입력창에 남아있는다.
                        setPrefill("");
                    }}
                />
            )}
        </>
    );
}
