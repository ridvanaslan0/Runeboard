// Runeboard GIPHY proxy (Cloudflare Worker).
// The GIPHY key lives only here, as the encrypted secret GIPHY_API_KEY.
// The app calls /gifs/trending, /gifs/search, /stickers/trending and /stickers/search
// on this Worker; the Worker adds the key and forwards the request to GIPHY.

const GIPHY_BASE = "https://api.giphy.com/v1";
const MAX_LIMIT = 24;
const MAX_OFFSET = 4999;
const RATING = "pg";
const ALLOWED_LANGS = new Set([
  "en", "es", "pt", "id", "fr", "ar", "tr", "th", "vi", "de", "it", "ja",
  "zh-CN", "zh-TW", "ru", "ko", "pl", "nl", "ro", "hu", "sv", "cs", "hi",
  "bn", "da", "fa", "tl", "fi", "he", "ms", "no", "uk",
]);

function jsonError(message, status) {
  return new Response(JSON.stringify({ error: message }), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
    },
  });
}

function clampInt(raw, fallback, min, max) {
  const value = Number.parseInt(raw ?? "", 10);
  if (!Number.isFinite(value)) return fallback;
  return Math.min(Math.max(value, min), max);
}

export default {
  async fetch(request, env) {
    if (request.method !== "GET") return jsonError("method not allowed", 405);
    const url = new URL(request.url);
    const match = url.pathname.match(/^\/(gifs|stickers)\/(trending|search)$/);
    if (!match) return jsonError("not found", 404);
    // Only the app calls this proxy, not a web page in a browser.
    if (request.headers.get("Origin")) return jsonError("forbidden", 403);

    const apiKey = String(env.GIPHY_API_KEY ?? "").trim();
    if (!apiKey) return jsonError("not configured", 503);

    const kind = match[1];
    const action = match[2];
    const params = new URLSearchParams();
    params.set("api_key", apiKey);
    params.set("rating", RATING);
    params.set("limit", String(clampInt(url.searchParams.get("limit"), MAX_LIMIT, 1, MAX_LIMIT)));
    params.set("offset", String(clampInt(url.searchParams.get("offset"), 0, 0, MAX_OFFSET)));
    const lang = url.searchParams.get("lang") || "en";
    params.set("lang", ALLOWED_LANGS.has(lang) ? lang : "en");
    if (action === "search") {
      const q = (url.searchParams.get("q") || "").trim();
      if (!q) return jsonError("missing query", 400);
      params.set("q", Array.from(q).slice(0, 50).join(""));
    }

    const target = `${GIPHY_BASE}/${kind}/${action}?${params.toString()}`;
    try {
      const upstream = await fetch(target, {
        headers: { Accept: "application/json", "User-Agent": "Runeboard-proxy/1.0" },
        signal: AbortSignal.timeout(8000),
      });
      if (!upstream.ok) return jsonError("upstream error", 502);
      return new Response(await upstream.text(), {
        status: 200,
        headers: {
          "content-type": "application/json; charset=utf-8",
          "cache-control": "no-store",
        },
      });
    } catch (_) {
      return jsonError("upstream unreachable", 502);
    }
  },
};
