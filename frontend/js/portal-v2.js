(() => {
  "use strict";
  const page = document.body.dataset.page;
  const root = page === "index" ? "" : "../";
  const destinations = [
    ["Home", "index.html"], ["Citizen login", "pages/login.html"],
    ["Register", "pages/register.html"], ["Citizen dashboard", "pages/citizen-dashboard.html"],
    ["Apply for a ration card", "pages/apply-ration-card.html"], ["My applications", "pages/applications.html"],
    ["My ration card", "pages/ration-card.html"], ["My family", "pages/family.html"],
    ["Rice distribution", "pages/distribution.html"], ["Fair Price Shops", "pages/locate-fps.html"],
    ["Grievances", "pages/grievance-dashboard.html"], ["Transparency", "pages/transparency.html"],
    ["Dealer login", "pages/fps-login.html"], ["Administrator login", "pages/admin-login.html"],
    ["Privacy policy", "pages/privacy.html"], ["Terms and conditions", "pages/terms.html"],
    ["Support", "pages/contact.html"]
  ];
  const faq = [
    ["What if I do not know my card type?", "Choose Not sure yet on your application. An administrator can assign a type during review.", "pages/apply-ration-card.html"],
    ["How do I check my application?", "Open My Applications to check progress and find your reference number.", "pages/applications.html"],
    ["How do I find a Fair Price Shop?", "Search by district or locality on the Fair Price Shops page.", "pages/locate-fps.html"]
  ];
  const utmKeys = ["utm_source", "utm_medium", "utm_campaign"];
  const marketing = new URLSearchParams(location.search);
  const oldMarketing = new URLSearchParams(sessionStorage.getItem("portalCampaign") || "");
  utmKeys.forEach((key) => {
    const value = marketing.get(key);
    if (value) oldMarketing.set(key, value.slice(0, 120));
  });
  sessionStorage.setItem("portalCampaign", oldMarketing.toString());
  window.rationCampaign = oldMarketing;

  function node(tag, text, className) {
    const element = document.createElement(tag);
    if (text) element.textContent = text;
    if (className) element.className = className;
    return element;
  }

  function button(text, action) {
    const control = node("button", text);
    control.type = "button";
    control.addEventListener("click", action);
    return control;
  }

  function href(path) {
    return root + path;
  }

  function dialog(title) {
    const panel = node("dialog", "", "rp-v2-dialog");
    panel.append(node("h2", title));
    panel.firstElementChild.id = "portal-dialog-" + document.querySelectorAll(".rp-v2-dialog").length;
    panel.setAttribute("aria-labelledby", panel.firstElementChild.id);
    document.body.append(panel);
    return panel;
  }

  function searchControl() {
    const panel = dialog("Search the portal");
    const input = node("input");
    input.type = "search";
    input.placeholder = "Search pages and help";
    input.setAttribute("aria-label", "Search pages and help");
    const results = node("ul");
    const pages = [...destinations.map(([title, url]) => [title, url, ""]),
      ...faq.map(([title, description]) => [title, "pages/contact.html#portal-faq", description])];
    function render() {
      const query = input.value.trim().toLowerCase();
      results.replaceChildren();
      pages.filter(([title, , description]) => (title + " " + description).toLowerCase().includes(query))
        .forEach(([title, url]) => {
          const row = node("li");
          const link = node("a", title);
          link.href = href(url);
          row.append(link);
          results.append(row);
        });
      if (!results.children.length) results.append(node("li", "No matching pages. Try a different term."));
    }
    input.addEventListener("input", render);
    input.addEventListener("keydown", (event) => {
      if (event.key !== "Escape") return;
      event.preventDefault();
      panel.close();
    });
    panel.append(input, results, button("Close", () => panel.close()));
    return button("Search", () => {
      input.value = "";
      render();
      panel.showModal();
      input.focus();
    });
  }

  function toolbar(main) {
    const theme = localStorage.getItem("portalColorScheme");
    document.documentElement.dataset.colorScheme = theme || "light";
    const bar = node("nav", "", "rp-v2-toolbar");
    bar.setAttribute("aria-label", "Portal tools");
    const themeToggle = button("Dark mode", () => {
      const dark = document.documentElement.dataset.colorScheme !== "dark";
      document.documentElement.dataset.colorScheme = dark ? "dark" : "light";
      localStorage.setItem("portalColorScheme", dark ? "dark" : "light");
      themeToggle.setAttribute("aria-pressed", String(dark));
    });
    themeToggle.setAttribute("aria-pressed", String(theme === "dark"));
    const support = node("a", "Support");
    support.href = href("pages/contact.html");
    const top = button("Back to top", () => {
      const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
      window.scrollTo({ top: 0, behavior: reduced ? "instant" : "smooth" });
    });
    top.hidden = true;
    bar.append(searchControl(), themeToggle, support, top);
    main.before(bar);
    const progress = node("div", "", "rp-v2-progress");
    progress.setAttribute("aria-hidden", "true");
    document.body.append(progress);
    function updateScroll() {
      const distance = document.documentElement.scrollHeight - innerHeight;
      progress.style.setProperty("--progress", distance > 0 ? Math.min(scrollY / distance, 1) : 0);
      top.hidden = scrollY < 420;
    }
    window.addEventListener("scroll", updateScroll, { passive: true });
    window.addEventListener("resize", updateScroll);
    updateScroll();
  }

  function showConsent() {
    if (localStorage.getItem("portalCookieConsent")) return;
    const notice = node("aside", "", "rp-v2-consent");
    notice.setAttribute("aria-label", "Cookie preferences");
    function choose(value) {
      localStorage.setItem("portalCookieConsent", value);
      notice.remove();
    }
    notice.append(node("p", "The portal uses browser storage for sign-in and settings. Choose whether to allow optional cookies."),
      button("Accept", () => choose("accepted")), button("Reject", () => choose("rejected")));
    document.querySelector("footer")?.before(notice);
    if (!notice.isConnected) document.body.append(notice);
  }

  function installSkip(main) {
    main.id ||= "main-content";
    main.tabIndex = -1;
    if (document.querySelector('a[href="#' + CSS.escape(main.id) + '"]')) return;
    const link = node("a", "Skip to main content", "rp-v2-skip");
    link.href = "#" + main.id;
    document.body.prepend(link);
  }

  function installHelp(main) {
    if (page === "contact") {
      const help = node("section", "", "rp-v2-faq");
      help.id = "portal-faq";
      help.append(node("h2", "Frequently asked questions"));
      faq.forEach(([question, answer]) => {
        const item = node("details");
        item.append(node("summary", question), node("p", answer));
        help.append(item);
      });
      main.append(help);
    }
    if (!["terms", "privacy", "about", "contact"].includes(page)) return;
    if (["localhost", "127.0.0.1"].includes(location.hostname)) return;
    fetch(href("assets/policy-dates.json")).then((response) => response.ok ? response.json() : null)
      .then((dates) => {
        const date = dates?.[page];
        if (!/^\d{4}-\d{2}-\d{2}$/.test(date || "")) return;
        const stamp = node("p", "Last updated ");
        const time = node("time", date);
        time.dateTime = date;
        stamp.append(time);
        main.append(stamp);
      }).catch(() => {});
  }

  function installValidation(form) {
    const errors = new Map();
    const summary = node("ul", "", "rp-v2-errors");
    summary.hidden = true;
    summary.setAttribute("role", "alert");
    form.prepend(summary);
    function render() {
      summary.replaceChildren(...Array.from(errors.values(), ({ label, detail }) => node("li", label + " — " + detail.textContent)));
      summary.hidden = errors.size === 0;
    }
    form.addEventListener("invalid", (event) => {
      const field = event.target;
      if (!field.validity) return;
      const label = field.labels?.[0]?.textContent.trim().replace(/\s+/g, " ") || field.getAttribute("aria-label") || "Field";
      let entry = errors.get(field);
      if (!entry) {
        const detail = node("span", "", "rp-v2-field-error");
        detail.id = "portal-field-error-" + (installValidation.nextId++);
        entry = { label, detail, describedBy: field.getAttribute("aria-describedby") };
        (field.closest(".rp-eye-field,label") || field).after(detail);
        field.setAttribute("aria-describedby", [entry.describedBy, detail.id].filter(Boolean).join(" "));
        field.setAttribute("aria-invalid", "true");
        errors.set(field, entry);
      }
      entry.detail.textContent = field.validationMessage;
      render();
    }, true);
    function clear(field) {
      const error = errors.get(field);
      if (!error) return;
      error.detail.remove();
      if (error.describedBy) field.setAttribute("aria-describedby", error.describedBy);
      else field.removeAttribute("aria-describedby");
      field.removeAttribute("aria-invalid");
      errors.delete(field);
      render();
    }
    form.addEventListener("input", ({ target }) => { if (target.validity?.valid) clear(target); });
    form.addEventListener("reset", () => Array.from(errors.keys()).forEach(clear));
  }
  installValidation.nextId = 1;

  function installConfirmation(form) {
    const panel = dialog("Submit this form?");
    const actions = node("form");
    actions.method = "dialog";
    const cancel = node("button", "Go back");
    const proceed = node("button", "Submit");
    cancel.value = "cancel";
    cancel.autofocus = true;
    proceed.value = "confirm";
    actions.append(cancel, proceed);
    panel.append(node("p", "Review your details before sending them for processing."), actions);
    let confirmed = false;
    let submitter;
    form.addEventListener("submit", (event) => {
      if (confirmed) return;
      if (!form.checkValidity()) {
        event.preventDefault();
        event.stopImmediatePropagation();
        form.querySelector(":invalid")?.focus();
        return;
      }
      event.preventDefault();
      event.stopImmediatePropagation();
      submitter = event.submitter;
      panel.returnValue = "";
      panel.showModal();
    }, true);
    panel.addEventListener("close", () => {
      if (panel.returnValue !== "confirm") return;
      confirmed = true;
      try { form.requestSubmit(submitter || undefined); }
      finally { confirmed = false; }
    });
  }

  function installCopyButtons() {
    document.querySelectorAll("#referenceNumber,#detailCardNumber,[data-copy-value]").forEach((value) => {
      const copy = button("Copy", async () => {
        try {
          await navigator.clipboard.writeText(value.dataset.copyValue || value.textContent.trim());
          copy.textContent = "Copied!";
        } catch {
          copy.textContent = "Copy failed";
        }
        setTimeout(() => { copy.textContent = "Copy"; }, 1500);
      });
      copy.className = "rp-v2-copy";
      copy.setAttribute("aria-label", "Copy reference");
      value.after(copy);
      function update() { copy.hidden = !/[0-9]/.test(value.dataset.copyValue || value.textContent); }
      new MutationObserver(update).observe(value, { childList: true, subtree: true, characterData: true, attributes: true });
      update();
    });
  }

  document.addEventListener("DOMContentLoaded", () => {
    const main = document.querySelector("main,[role=main]");
    if (!main) return;
    installSkip(main);
    toolbar(main);
    showConsent();
    installHelp(main);
    document.querySelectorAll("main form").forEach(installValidation);
    if (["apply-ration-card", "grievance", "fps-register"].includes(page)) {
      const form = main.querySelector("form");
      if (form) installConfirmation(form);
    }
    installCopyButtons();
  }, { once: true });
})();
