import { useEffect, useState } from "react";
import { Navigate, Outlet } from "react-router";
import { refreshAccessToken } from "./authApi";
import { clearAuthSession, getAuthSession, isSessionUsable } from "./authStorage";

export function ProtectedRoute() {
    const [status, setStatus] = useState<"checking" | "allowed" | "denied">(() => {
        const session = getAuthSession();
        if (!session) return "denied";
        return isSessionUsable(session) ? "allowed" : "checking";
    });

    useEffect(() => {
        if (status !== "checking") return;
        refreshAccessToken()
            .then((refreshed) => setStatus(refreshed ? "allowed" : "denied"))
            .catch(() => {
                clearAuthSession();
                setStatus("denied");
            });
    }, [status]);

    if (status === "checking") return <p className="route-loading" role="status">로그인 상태를 확인하고 있습니다.</p>;
    if (status === "denied") return <Navigate to="/login" replace />;
    return <Outlet />;
}
