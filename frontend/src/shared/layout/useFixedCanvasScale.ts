import { useEffect, useState } from "react";

/** 고정 캔버스를 원본 비율 그대로 현재 뷰포트 안에 맞춘다. */
export function useFixedCanvasScale(
    designWidth: number,
    designHeight: number,
    fit: "contain" | "cover" = "contain",
) {
    const [scale, setScale] = useState(1);

    useEffect(() => {
        const updateScale = () => {
            const widthScale = window.innerWidth / designWidth;
            const heightScale = window.innerHeight / designHeight;
            setScale(fit === "cover"
                ? Math.max(widthScale, heightScale)
                : Math.min(widthScale, heightScale));
        };

        updateScale();
        window.addEventListener("resize", updateScale);
        return () => window.removeEventListener("resize", updateScale);
    }, [designHeight, designWidth, fit]);

    return scale;
}

/** 메인 시안 전체를 잘림이나 여백 없이 뷰포트에 맞춘다. */
export function useFixedCanvasStretch(designWidth: number, designHeight: number) {
    const [scale, setScale] = useState({ x: 1, y: 1 });

    useEffect(() => {
        const updateScale = () => {
            setScale({
                x: window.innerWidth / designWidth,
                y: window.innerHeight / designHeight,
            });
        };

        updateScale();
        window.addEventListener("resize", updateScale);
        return () => window.removeEventListener("resize", updateScale);
    }, [designHeight, designWidth]);

    return scale;
}
