(() => {
  "use strict";
  const icons = "http://www.w3.org/2000/svg";
  const oldToggle = ".password-toggle,.toggle-password,.rp-password-toggle,[data-password-toggle]";

  function installEye(input) {
    let field = input.parentElement;
    const oldButton = field.querySelector(oldToggle);
    if (!oldButton) {
      field = document.createElement("span");
      input.before(field);
      field.append(input);
    }
    field.classList.add("rp-eye-field");
    const button = document.createElement("button");
    button.type = "button";
    button.className = "rp-eye";
    if (oldButton?.id) button.id = oldButton.id;
    if (input.id) button.setAttribute("aria-controls", input.id);

    const svg = document.createElementNS(icons, "svg");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("aria-hidden", "true");
    svg.setAttribute("fill", "none");
    svg.setAttribute("stroke", "currentColor");
    svg.setAttribute("stroke-width", "2");
    const eye = document.createElementNS(icons, "path");
    eye.setAttribute("d", "M2 12c3-4.7 6.3-7 10-7s7 2.3 10 7c-3 4.7-6.3 7-10 7s-7-2.3-10-7Z M15 12a3 3 0 1 0-6 0 3 3 0 0 0 6 0");
    const slash = document.createElementNS(icons, "path");
    slash.classList.add("rp-eye-slash");
    slash.setAttribute("d", "M3 3l18 18");
    svg.append(eye, slash);
    button.append(svg);

    function update() {
      const shown = input.type === "text";
      button.setAttribute("aria-label", shown ? "Hide password" : "Show password");
      slash.toggleAttribute("hidden", !shown);
    }
    button.addEventListener("click", () => {
      input.type = input.type === "password" ? "text" : "password";
      update();
    });
    update();
    if (oldButton) oldButton.replaceWith(button);
    else field.append(button);
  }

  function installMenus() {
    document.querySelectorAll(".harvest-menu").forEach((legacy, index) => {
      const panel = legacy.nextElementSibling;
      if (!panel?.matches("nav,.rp-nav-links")) {
        legacy.remove();
        return;
      }
      panel.id ||= "portal-menu-" + index;
      panel.classList.add("rp-menu-panel");
      const toggle = document.createElement("button");
      toggle.type = "button";
      toggle.className = "rp-menu-toggle";
      const icon = document.createElement("span");
      icon.setAttribute("aria-hidden", "true");
      icon.textContent = "☰";
      toggle.append(icon, "Menu");
      toggle.setAttribute("aria-controls", panel.id);
      toggle.setAttribute("aria-expanded", "false");
      toggle.addEventListener("click", () => {
        toggle.setAttribute("aria-expanded", String(toggle.getAttribute("aria-expanded") === "false"));
      });
      panel.addEventListener("keydown", (event) => {
        if (event.key !== "Escape" || toggle.getAttribute("aria-expanded") === "false") return;
        toggle.setAttribute("aria-expanded", "false");
        toggle.focus();
      });
      legacy.replaceWith(toggle);
    });
  }

  function init() {
    installMenus();
    document.querySelectorAll('input[type="checkbox"]').forEach((box) => box.classList.add("rp-checkbox"));
    document.querySelectorAll('input[type="password"]').forEach(installEye);
  }

  document.addEventListener("DOMContentLoaded", init, { once: true });
})();
