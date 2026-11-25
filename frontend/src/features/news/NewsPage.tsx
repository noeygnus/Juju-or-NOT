import { useEffect, useState } from "react";
import { useLocation } from "react-router";
import { getCurrentSessionInfo } from "./api/gameSession";
import { NewsIssueDetailModal } from "./components/NewsIssueDetailModal";
import { NewsIssueList } from "./components/NewsIssueList";
import { SessionPicker } from "./components/SessionPicker";
import { MarketStatusBar } from "../stock/components/MarketStatusBar";
import "./NewsPage.css";

export function NewsPage() {
    const location = useLocation();
    const [currentSessionNo, setCurrentSessionNo] = useState(1);
    const [selectedSessionNo, setSelectedSessionNo] = useState(1);
    const [selectedIssueId, setSelectedIssueId] = useState<string | null>(null);

    useEffect(() => {
        const issueId = (location.state as { issueId?: string } | null)?.issueId;
        if (issueId) setSelectedIssueId(issueId);
    }, [location.state]);

    useEffect(() => {
        let cancelled = false;
        getCurrentSessionInfo().then((info) => {
            if (cancelled) return;
            setCurrentSessionNo(info.sessionNo);
            setSelectedSessionNo(info.sessionNo);
        });
        return () => {
            cancelled = true;
        };
    }, []);

    return (
        <div className="stock-page">
            <MarketStatusBar />

            <div className="news-layout">
                <NewsIssueList sessionNo={selectedSessionNo} onSelectIssue={setSelectedIssueId} />
                <SessionPicker
                    currentSessionNo={currentSessionNo}
                    selectedSessionNo={selectedSessionNo}
                    onSelect={setSelectedSessionNo}
                />
            </div>

            {selectedIssueId && (
                <NewsIssueDetailModal issueId={selectedIssueId} onClose={() => setSelectedIssueId(null)} />
            )}
        </div>
    );
}
