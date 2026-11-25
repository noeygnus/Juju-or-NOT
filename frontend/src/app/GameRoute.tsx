import { Component, lazy, Suspense, type ReactNode } from "react";

const GAME_CHUNK_RELOAD_KEY = "gameChunkReloadAttemptedAt";
const GAME_CHUNK_RELOAD_TTL_MS = 30_000;

function clearReloadAttempt() {
    try {
        sessionStorage.removeItem(GAME_CHUNK_RELOAD_KEY);
    } catch {
        // The game can still run when browser storage is unavailable.
    }
}

function reserveReloadAttempt() {
    try {
        const attemptedAt = Number(sessionStorage.getItem(GAME_CHUNK_RELOAD_KEY));
        const hasRecentAttempt = Number.isFinite(attemptedAt)
            && attemptedAt > 0
            && Math.abs(Date.now() - attemptedAt) < GAME_CHUNK_RELOAD_TTL_MS;
        if (hasRecentAttempt) return false;
        sessionStorage.setItem(GAME_CHUNK_RELOAD_KEY, String(Date.now()));
        return true;
    } catch {
        return false;
    }
}

const GamePage = lazy(async () => {
    try {
        const module = await import("../features/game/GamePage");
        clearReloadAttempt();
        return module;
    } catch (error) {
        if (reserveReloadAttempt()) {
            window.location.reload();
            return new Promise<never>(() => undefined);
        }
        throw error;
    }
});

class GameLoadErrorBoundary extends Component<{ children: ReactNode }, { hasError: boolean }> {
    state = { hasError: false };

    static getDerivedStateFromError() {
        return { hasError: true };
    }

    render() {
        if (this.state.hasError) {
            return (
                <section className="game-load-state" role="alert">
                    <div className="game-load-state__card">
                        <h1>게임 화면을 불러오지 못했습니다.</h1>
                        <p>네트워크 상태를 확인한 뒤 다시 시도해 주세요.</p>
                        <div className="game-load-state__actions">
                            <button type="button" onClick={() => window.location.reload()}>다시 불러오기</button>
                            <button type="button" onClick={() => window.location.assign("/main")}>메인으로 이동</button>
                        </div>
                    </div>
                </section>
            );
        }
        return this.props.children;
    }
}

export function GameRoute() {
    return (
        <GameLoadErrorBoundary>
            <Suspense fallback={<section className="game-load-state" role="status">게임 화면을 불러오는 중입니다.</section>}>
                <GamePage />
            </Suspense>
        </GameLoadErrorBoundary>
    );
}
