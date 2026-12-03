const { copyFileSync, mkdirSync, readdirSync, lstatSync, rmSync, writeFileSync } = require("node:fs");
const { execFileSync } = require("node:child_process");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const source = path.join(root, "frontend");
const destination = path.join(root, ".render-frontend");
const directories = new Set(["assets", "css", "images", "js", "pages"]);
const rootFiles = new Set(["index.html", "config.js", "favicon.png", "manifest.json", "service-worker.js"]);
const runtimeExtensions = new Set([
  ".css", ".html", ".js", ".json", ".svg", ".ico", ".png", ".webp", ".jpg", ".jpeg", ".woff", ".woff2"
]);
const policyDates = {};

function copyRuntime(relative = "") {
  for (const entry of readdirSync(path.join(source, relative), { withFileTypes: true })) {
    if (entry.name.startsWith(".")) continue;
    const file = path.join(relative, entry.name);
    if (entry.isDirectory()) {
      if (relative || directories.has(entry.name)) copyRuntime(file);
      continue;
    }
    if (!entry.isFile() || (!relative && !rootFiles.has(entry.name)) ||
        !runtimeExtensions.has(path.extname(entry.name))) continue;

    const output = path.join(destination, file);
    mkdirSync(path.dirname(output), { recursive: true });
    copyFileSync(path.join(source, file), output);
    if (relative === "pages" && path.extname(file) === ".html") {
      const sourcePath = path.posix.join("frontend", "pages", entry.name);
      const date = execFileSync("git", ["log", "-1", "--format=%cs", "--", sourcePath], {
        cwd: root, encoding: "utf8"
      }).trim();
      if (date) policyDates[path.basename(entry.name, ".html")] = date;
    }
  }
}

if (lstatSync(destination, { throwIfNoEntry: false })?.isSymbolicLink()) {
  throw new Error("The prepared frontend output directory must not be a symbolic link.");
}
rmSync(destination, { recursive: true, force: true });
copyRuntime();
mkdirSync(path.join(destination, "assets"), { recursive: true });
writeFileSync(path.join(destination, "assets", "policy-dates.json"), JSON.stringify(policyDates, null, 2) + "\n");
