import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { Suspense } from "react";
import { Toaster } from "react-hot-toast";
import { BrowserRouter, Link, Outlet, Route, Routes, useLocation } from "react-router";
import { ChatbotButton } from "../features/chatbot/ChatbotButton";
import { LoginPage } from "../features/auth/LoginPage";
import { OAuthCallbackPage } from "../features/auth/OAuthCallbackPage";
import { ProfileSetupPage } from "../features/auth/ProfileSetupPage";
import { ProtectedRoute } from "../features/auth/ProtectedRoute";
import { HomePage } from "../features/home/HomePage";
import { NewsDetailPage } from "../features/news/NewsDetailPage";
import { NewsPage } from "../features/news/NewsPage";
import { ProfilePage } from "../features/profile/pages/ProfilePage";
import { AssetsPage } from "../features/assets/AssetsPage";
import { RankingPage } from "../features/ranking/RankingPage";
import { StockListPage } from "../features/stock/pages/StockListPage";
import { StockPage } from "../features/stock/pages/StockPage";
import { MarketOpenAlert } from "../features/stock/components/MarketOpenAlert";
import { PendingOrderFillNotifier } from "../features/stock/components/PendingOrderFillNotifier";
import { Header } from "../shared/ui/Header";
import { AnalyticsRouteTracker } from "../shared/analytics/AnalyticsRouteTracker";
import { ThemeSync } from "../shared/lib/ThemeSync";
import { GameRoute } from "./GameRoute";

const queryClient = new QueryClient({
    defaultOptions: {
        queries: {
            staleTime: 10_000,
            retry: 1,
        },
    },
});

function ServiceLayout() {
    const location = useLocation();
    const isFullScreen = ["/game", "/main", "/mypage"].includes(location.pathname);

    return (
        <>
            {!isFullScreen && <Header />}
            <main id="main-content" className={isFullScreen ? "game-page" : "page"}>
                <Outlet />
            </main>
            {!isFullScreen && <ChatbotButton />}
            {!isFullScreen && <MarketOpenAlert />}
            <PendingOrderFillNotifier />
        </>
    );
}

export function App() {
    return (
        <QueryClientProvider client={queryClient}>
            <Toaster position="top-right" />
            <BrowserRouter>
                <AnalyticsRouteTracker />
                <ThemeSync />
                <Suspense fallback={<p role="status">화면을 불러오는 중입니다.</p>}>
                    <Routes>
                        <Route path="/" element={<LoginPage />} />
                        <Route path="/login" element={<LoginPage />} />
                        <Route path="/auth/callback/:provider" element={<OAuthCallbackPage />} />
                        <Route path="/auth/:provider/callback" element={<OAuthCallbackPage />} />

                        <Route element={<ProtectedRoute />}>
                            <Route path="/signup/profile" element={<ProfileSetupPage />} />
                            <Route element={<ServiceLayout />}>
                                <Route path="/main" element={<HomePage />} />
                                <Route path="/mypage" element={<ProfilePage />} />
                                <Route path="/game" element={<GameRoute />} />
                                <Route path="/stock" element={<StockPage />} />
                                <Route path="/stock/list" element={<StockListPage />} />
                                <Route path="/stock/list/:stockId" element={<StockListPage />} />
                                <Route path="/portfolio" element={<AssetsPage />} />
                                <Route path="/ranking" element={<RankingPage />} />
                                <Route path="/news" element={<NewsPage />} />
                                <Route path="/news/:issueId" element={<NewsDetailPage />} />
                                <Route path="*" element={
                                    <section className="panel">
                                        <h1>페이지를 찾을 수 없어요.</h1>
                                        <Link to="/main">메인으로 돌아가기</Link>
                                    </section>
                                } />
                            </Route>
                        </Route>
                    </Routes>
                </Suspense>
            </BrowserRouter>
        </QueryClientProvider>
    );
}
