interface Stats {
  online: number;
  rooms: number;
  messages: number;
  mediaBytes: number;
}

function byId<T extends HTMLElement>(id: string): T {
  const found = document.getElementById(id);
  if (!found) throw new Error(`the page has no #${id}`);
  return found as T;
}

const THEME_KEY = "relay-theme";
const root = document.documentElement;
const toggle = byId<HTMLButtonElement>("theme-toggle");

function setTheme(theme: "light" | "dark"): void {
  const dark = theme === "dark";

  root.dataset.theme = theme;
  toggle.setAttribute("aria-pressed", String(dark));
  toggle.setAttribute("aria-label", dark ? "Switch to light mode" : "Switch to dark mode");

  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    // Private browsing can disable storage.
  }
}

function savedTheme(): string | null {
  try {
    return localStorage.getItem(THEME_KEY);
  } catch {
    return null;
  }
}

setTheme(savedTheme() === "dark" ? "dark" : "light");
toggle.addEventListener("click", () => setTheme(root.dataset.theme === "dark" ? "light" : "dark"));

const PIN_LENGTH = 4;
const pinInput = byId<HTMLInputElement>("pin-entry");
const wells = Array.from(byId("pin-wells").children) as HTMLElement[];
const joinButton = byId<HTMLButtonElement>("join-btn");
const hint = byId("join-hint");

function renderPin(): void {
  const pin = pinInput.value.replace(/\D/g, "").slice(0, PIN_LENGTH);
  if (pin !== pinInput.value) pinInput.value = pin;

  wells.forEach((well, index) => {
    well.textContent = pin[index] ?? "";
    well.dataset.state = index < pin.length ? "filled" : index === pin.length ? "active" : "empty";
  });

  joinButton.disabled = pin.length !== PIN_LENGTH;
  hint.textContent =
    pin.length === PIN_LENGTH
      ? `Press Join to open room ${pin}.`
      : pin.length > 0
        ? `${PIN_LENGTH - pin.length} more to go.`
        : "";
}

pinInput.addEventListener("input", renderPin);
renderPin();

// The PIN form is only a demo. Rooms can't be joined from the web.
byId("join-form").addEventListener("submit", (event) => event.preventDefault());

const integer = new Intl.NumberFormat("en-US");
const BYTE_UNITS = ["B", "KB", "MB", "GB", "TB", "PB"];

function bytes(n: number): string {
  let value = n;
  let unit = 0;

  while (value >= 1000 && unit < BYTE_UNITS.length - 1) {
    value /= 1000;
    unit++;
  }

  return `${value.toFixed(unit >= 3 ? 2 : 0)} ${BYTE_UNITS[unit]}`;
}

const apiBase = new URLSearchParams(location.search).get("api") ?? "";
const counters = document.querySelectorAll<HTMLElement>("#stats [data-stat]");

function updateCounters(stats: Stats): void {
  for (const cell of counters) {
    const key = cell.dataset.stat as keyof Stats;
    const text = key === "mediaBytes" ? bytes(stats.mediaBytes) : integer.format(stats[key]);
    if (cell.textContent !== text) cell.textContent = text;
  }
}

async function refresh(): Promise<void> {
  const controller = new AbortController();
  const deadline = window.setTimeout(() => controller.abort(), 8_000);

  try {
    const response = await fetch(`${apiBase}/api/stats`, { cache: "no-store", signal: controller.signal });
    if (response.status === 200) updateCounters(await response.json());
  } catch {
    // Keep the last count while the server is unreachable.
  } finally {
    window.clearTimeout(deadline);
    window.setTimeout(refresh, 3_000);
  }
}

void refresh();
