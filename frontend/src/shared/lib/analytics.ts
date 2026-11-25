type AnalyticsValue = string | number | boolean;

type AnalyticsParameters = Record<string, AnalyticsValue | undefined>;

declare global {
    interface Window {
        dataLayer?: unknown[];
        gtag?: (...args: unknown[]) => void;
    }
}

const MEASUREMENT_ID = import.meta.env.VITE_GA_MEASUREMENT_ID || "G-EF9QEN23GK";
let initialized = false;

export function initializeAnalytics() {
    if (!import.meta.env.PROD || initialized || typeof document === "undefined") return;

    initialized = true;
    window.dataLayer = window.dataLayer ?? [];
    window.gtag = function () {
        // gtag.js reads the Arguments object queued by the official snippet.
        // eslint-disable-next-line prefer-rest-params
        window.dataLayer?.push(arguments);
    };

    const script = document.createElement("script");
    script.async = true;
    script.src = `https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(MEASUREMENT_ID)}`;
    document.head.appendChild(script);

    window.gtag("js", new Date());
    window.gtag("config", MEASUREMENT_ID, { send_page_view: false });
}

export function trackEvent(eventName: string, parameters: AnalyticsParameters = {}) {
    if (!import.meta.env.PROD) return;
    initializeAnalytics();
    window.gtag?.("event", eventName, parameters);
}

export function trackPageView(pathname: string, pageTitle: string) {
    trackEvent("page_view", {
        page_path: pathname,
        page_location: `${window.location.origin}${pathname}`,
        page_title: pageTitle,
    });
}
