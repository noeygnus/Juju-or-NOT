import { useEffect, useRef } from "react";
import type * as Phaser from "phaser";
import startGame from "./main";

const FONT_LOAD_TIMEOUT_MS = 1_000;

export default function GamePage() {
    const containerRef = useRef<HTMLDivElement>(null);
    const gameRef = useRef<ReturnType<typeof startGame> | null>(null);

    useEffect(() => {
        const container = containerRef.current;
        if (!container) return;

        let disposed = false;
        let startTimeout = 0;
        const start = () => {
            if (disposed || gameRef.current) return;
            window.clearTimeout(startTimeout);
            gameRef.current = startGame(container);
        };
        const refreshGameText = () => {
            if (disposed || !gameRef.current) return;
            const refreshTextTree = (child: Phaser.GameObjects.GameObject) => {
                if (child.type === "Text") {
                    (child as Phaser.GameObjects.Text).updateText();
                }
                const children = (child as Phaser.GameObjects.Container).list;
                if (Array.isArray(children)) children.forEach(refreshTextTree);
            };
            gameRef.current.scene.getScenes(true).forEach((scene) => {
                scene.children.list.forEach(refreshTextTree);
            });
        };
        startTimeout = window.setTimeout(start, FONT_LOAD_TIMEOUT_MS);
        document.fonts.load('16px "DungGeunMo"').then(() => {
            if (gameRef.current) refreshGameText();
            else start();
        }).catch(start);

        return () => {
            disposed = true;
            window.clearTimeout(startTimeout);
            gameRef.current?.destroy(true);
            gameRef.current = null;
        };
    }, []);

    return (
        <section className="flight-game">
            <div className="game-container" ref={containerRef} tabIndex={0} />
        </section>
    );
}
