const themeKey = "relay-theme";
const toggle = document.querySelector("#theme-toggle");

function setDarkMode(dark) {
  document.documentElement.dataset.theme = dark ? "dark" : "light";
  toggle.setAttribute("aria-pressed", String(dark));
}

let dark = window.matchMedia("(prefers-color-scheme: dark)").matches;
try {
  const saved = localStorage.getItem(themeKey);
  if (saved !== null) dark = saved === "dark";
} catch {
  // The toggle also works when storage is unavailable.
}
setDarkMode(dark);
toggle.hidden = false;

toggle.addEventListener("click", () => {
  dark = !dark;
  setDarkMode(dark);
  try {
    localStorage.setItem(themeKey, dark ? "dark" : "light");
  } catch {
    // Keep the choice for this visit.
  }
});
