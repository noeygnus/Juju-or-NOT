import type { ReactNode } from "react";
import "./StockBanner.css";

interface StockBannerProps {
    children?: ReactNode;
}

export function StockBanner({ children }: StockBannerProps) {
    return (
        <section className="stock-banner">
            {children}
        </section>
    );
}
