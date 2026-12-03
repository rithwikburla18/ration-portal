(function () {
    "use strict";
    const TOKEN_KEY = "rationPortalToken";
    const USER_KEY = "rationPortalUser";
    const ROLE_KEY = "rationPortalRole";
    const AUTHENTICATED_KEY = "ration_authenticated";
    const LEGACY_KEYS = ["ration_token", "ration_user", "ration_role"];
    function apiBase() {
        const local = ["localhost", "127.0.0.1"].includes(window.location.hostname);
        return (window.RATION_API_BASE || (local
            ? "http://localhost:8080/api"
            : "https://ration-portal-backend.onrender.com/api")).replace(/\/$/, "");
    }
    const PROTECTED_SERVICE_FILES = [
        "citizen-dashboard.html", "ration-card.html", "e-ration-card.html",
        "family.html", "distribution.html", "onorc.html", "apply-ration-card.html",
        "applications.html", "application-status.html", "grievance.html",
        "grievance-dashboard.html", "grievance-status.html",
        "fps-dashboard.html", "fps-distribution.html", "fps-records.html"
    ];

    function currentFile() {
        return (window.location.pathname.split("/").pop() || "index.html").toLowerCase();
    }
    function getToken() { return localStorage.getItem(TOKEN_KEY) || sessionStorage.getItem(TOKEN_KEY) || localStorage.getItem("ration_token") || sessionStorage.getItem("ration_token") || ""; }
    function clearSession() {
        [TOKEN_KEY, USER_KEY, ROLE_KEY, AUTHENTICATED_KEY, ...LEGACY_KEYS, "rationPortalRedirect"]
            .forEach(function (key) { localStorage.removeItem(key); sessionStorage.removeItem(key); });
    }
    async function validateSession(token) {
        const response = await fetch(apiBase() + "/auth/me", {
            method: "GET",
            headers: { "Authorization": "Bearer " + token, "Accept": "application/json" },
            cache: "no-store"
        });
        if (response.status === 401 || response.status === 403) return null;
        if (!response.ok) throw new Error("Session verification is temporarily unavailable.");
        const user = await response.json();
        if (!user || !user.email) throw new Error("Session verification returned an incomplete response.");
        localStorage.setItem(USER_KEY, JSON.stringify(user));
        if (user.role) localStorage.setItem(ROLE_KEY, user.role);
        localStorage.setItem(AUTHENTICATED_KEY, "true");
        return user;
    }
    function showSessionUnavailable() {
        const notice = document.createElement("aside");
        notice.className = "rp-data-error";
        notice.setAttribute("role", "status");
        notice.textContent = "The portal could not verify your session. Reload this page to try again.";
        (document.querySelector("main") || document.body).prepend(notice);
    }

    async function initializeAuthGuard() {
        const file = currentFile();
        if (!PROTECTED_SERVICE_FILES.includes(file)) return;
        const token = getToken();
        if (!token) {
            clearSession();
            window.location.replace("./login.html");
            return;
        }
        let user;
        try {
            user = await validateSession(token);
        } catch (_) {
            showSessionUnavailable();
            return;
        }
        if (!user) {
            clearSession();
            window.location.replace("./login.html");
            return;
        }
        const role = String(user.role || localStorage.getItem(ROLE_KEY) || sessionStorage.getItem(ROLE_KEY) || "").toUpperCase();
        const dealerFiles = ["fps-dashboard.html", "fps-distribution.html", "fps-records.html"];
        if (dealerFiles.includes(file) && role !== "FPS_DEALER") {
            window.location.replace("./fps-login.html");
            return;
        }
        if (role === "FPS_DEALER" && !dealerFiles.includes(file)) {
            window.location.replace("./fps-dashboard.html");
            return;
        }
    }
    async function authenticatedFetch(url, options) {
        const requestOptions = { ...(options || {}) };
        const headers = new Headers(requestOptions.headers || {});
        const token = getToken();
        if (token) headers.set("Authorization", "Bearer " + token);
        headers.set("Accept", "application/json");
        if (requestOptions.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
        requestOptions.headers = headers;
        const response = await fetch(url, requestOptions);
        if (response.status === 401) clearSession();
        return response;
    }
    window.rationAuth = Object.freeze({
        authenticatedFetch: authenticatedFetch,
        logout: async function () { clearSession(); }
    });
    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initializeAuthGuard, { once: true });
    } else {
        initializeAuthGuard();
    }
})();