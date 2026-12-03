(() => {
    "use strict";

    const PART_COUNTS = Object.freeze({
        "bouncing-ball": 2,
        "spinner-arc": 0,
        "bouncing-dots": 3,
        "pulse-rings": 3,
        "indeterminate-bar": 1,
        "skeleton-shimmer": 3,
        "orbit": 2,
        "equalizer-bars": 5,
        "square-morph": 1,
        "liquid-fill": 1,
        "dot-grid-wave": 9,
        "infinity-trail": 0,
        "flipping-square": 1,
        "gradient-ring": 0,
        "typing-dots": 3,
        "spoke-spinner": 12,
        "percent-bar": 1,
        "chasing-squares": 4,
        "text-shimmer": 0,
        "battery-charge": 4
    });

    const PROGRESS_VARIANTS = new Set(["liquid-fill", "percent-bar"]);
    const READY_INDICATORS = [
        "#adminLoading",
        "#applicationsLoading",
        "#statusLoading",
        "#loadingBox",
        "#loadingMessage",
        "#loadingState",
        "#pageLoading"
    ].join(",");
    const TEXT_INDICATORS = {
        "fair-price-shop.html": "#message",
        "fps-dashboard.html": "#profile",
        "fps-records.html": "#message",
        "locate-fps.html": "#message",
        "admin-portal.html": "#fpsAdminMessage",
        "transparency.html": ".loading-state"
    };

    function appendInfinityTrack(visual) {
        const namespace = "http://www.w3.org/2000/svg";
        const svg = document.createElementNS(namespace, "svg");
        svg.setAttribute("viewBox", "0 0 64 34");
        const track = document.createElementNS(namespace, "path");
        track.setAttribute("d", "M32 17C22 3 16 3 11 6C1 11 1 23 11 28C20 32 26 24 32 17C38 10 44 2 53 6C63 11 63 23 53 28C48 31 42 31 32 17Z");
        track.setAttribute("pathLength", "100");
        svg.append(track, track.cloneNode());
        visual.append(svg);
    }

    function buildVisual(variant, label) {
        const visual = document.createElement("span");
        visual.className = "rp-loader__visual";
        visual.setAttribute("aria-hidden", "true");

        for (let index = 0; index < PART_COUNTS[variant]; index++) {
            const part = document.createElement("span");
            part.className = "rp-loader__part";
            let phase = index;
            if (variant === "dot-grid-wave") phase = Math.floor(index / 3) + index % 3;
            if (variant === "spoke-spinner") part.style.setProperty("--loader-angle", index * 30 + "deg");
            const delay = variant === "chasing-squares" ? -.35 * index
                : variant === "pulse-rings" ? -.55 * index
                : .10 * phase;
            part.style.setProperty("--loader-delay", delay + "s");
            visual.append(part);
        }

        if (variant === "infinity-trail") appendInfinityTrack(visual);
        if (variant === "text-shimmer") visual.textContent = label;
        if (variant === "battery-charge") {
            const bolt = document.createElement("span");
            bolt.className = "rp-loader__bolt";
            visual.append(bolt);
        }
        return visual;
    }

    function create(variant, { label = "Loading", value = 0, decorative = false } = {}) {
        if (!Object.hasOwn(PART_COUNTS, variant)) throw new TypeError("Unknown loader variant");
        const loader = document.createElement("span");
        loader.className = "rp-loader rp-loader--" + variant;
        loader.append(buildVisual(variant, label));

        if (decorative) {
            loader.setAttribute("aria-hidden", "true");
            return loader;
        }

        const caption = document.createElement("span");
        caption.className = "rp-loader__label";
        caption.textContent = label;
        loader.append(caption);

        if (PROGRESS_VARIANTS.has(variant)) {
            loader.setAttribute("role", "progressbar");
            loader.setAttribute("aria-label", label);
            loader.setAttribute("aria-valuemin", "0");
            loader.setAttribute("aria-valuemax", "100");
            const percentage = document.createElement("span");
            percentage.className = "rp-loader__percentage";
            caption.append(" ", percentage);
            updateProgress(loader, value);
        } else {
            loader.setAttribute("role", "status");
            if (variant === "text-shimmer") caption.classList.add("rp-loader__sr-only");
        }
        return loader;
    }

    function updateProgress(loader, value) {
        const percentage = loader.querySelector(".rp-loader__percentage");
        if (percentage === null) throw new TypeError("This loader does not show progress");
        if (!Number.isFinite(value)) return;
        const percent = Math.round(Math.max(0, Math.min(100, value)));
        loader.style.setProperty("--loader-percent", percent + "%");
        loader.setAttribute("aria-valuenow", String(percent));
        percentage.textContent = percent + "%";
    }

    function trackUpload(request, progress) {
        request.upload.addEventListener("progress", event => {
            if (event.lengthComputable && event.total > 0) {
                updateProgress(progress, event.loaded / event.total * 100);
            }
        });
        request.upload.addEventListener("load", () => updateProgress(progress, 100));
    }

    function addSkeleton(container) {
        if (container.dataset.rpSkeleton !== undefined) return;
        container.dataset.rpSkeleton = "";
        if (!container.hasAttribute("role") && !container.hasAttribute("aria-live")) {
            container.setAttribute("role", "status");
        }
        const skeleton = create("skeleton-shimmer", { decorative: true });
        const row = document.createElement("div");
        row.setAttribute("aria-hidden", "true");
        row.className = "rp-loader__placeholder";
        row.append(skeleton);
        container.prepend(row);
    }

    function watchLoadingText(container) {
        const observer = new MutationObserver(update);
        const options = { childList: true, characterData: true, subtree: true };

        function update() {
            observer.disconnect();
            if (/^Loading\b/i.test(container.textContent.trim())) {
                addSkeleton(container);
            } else {
                container.querySelector(":scope > .rp-loader__placeholder")?.remove();
                delete container.dataset.rpSkeleton;
            }
            observer.observe(container, options);
        }

        update();
    }

    function decorateSubmitting(event) {
        const button = event.submitter;
        if (!(button instanceof HTMLButtonElement) || button.disabled) return;
        // Existing form handlers own validation and request lifecycles. Only show the
        // spinner when a validated handler disabled the submitted button.
        requestAnimationFrame(() => {
            if (!button.disabled) return;
            button.dataset.rpSubmitting = "";
            const oldBusy = button.getAttribute("aria-busy");
            button.setAttribute("aria-busy", "true");
            const observer = new MutationObserver(() => {
                if (button.disabled) return;
                observer.disconnect();
                delete button.dataset.rpSubmitting;
                if (oldBusy === null) button.removeAttribute("aria-busy");
                else button.setAttribute("aria-busy", oldBusy);
            });
            observer.observe(button, { attributes: true, attributeFilter: ["disabled"] });
        });
    }

    function install() {
        document.addEventListener("submit", decorateSubmitting, true);
        document.querySelectorAll(READY_INDICATORS).forEach(addSkeleton);
        const page = location.pathname.split("/").pop();
        const selector = TEXT_INDICATORS[page];
        if (selector) document.querySelectorAll(selector).forEach(watchLoadingText);
    }

    window.RationLoaders = Object.freeze({
        variants: Object.freeze(Object.keys(PART_COUNTS)),
        create,
        updateProgress,
        trackUpload
    });
    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", install, { once: true });
    } else {
        install();
    }
})();
