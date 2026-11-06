export function getSimulationReturnPath(): string {
  const returnTo = new URLSearchParams(window.location.search).get("returnTo");

  if (returnTo) {
    if (returnTo === "/mission-control" || returnTo.startsWith("/mission-control?") || returnTo.startsWith("/mission-control#")) {
      return returnTo;
    }
  }

  if (window.location.pathname === "/mission-control") {
    const scenario = new URLSearchParams(window.location.search).get("scenario");
    if (scenario !== null) {
      return `/mission-control?scenario=${encodeURIComponent(scenario)}`;
    }
  }

  const scenario = localStorage.getItem("astra_mode") === "SCENARIO" ? "1" : "freeplay";
  return `/mission-control?scenario=${scenario}`;
}

export function getSimulationSettingsPath(): string {
  const url = new URL(getSimulationReturnPath(), window.location.origin);
  url.searchParams.set("settings", "open");
  return `${url.pathname}${url.search}${url.hash}`;
}
