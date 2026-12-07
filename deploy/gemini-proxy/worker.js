// Cloudflare Worker: forwards the backend's Gemini calls to Google from a Cloudflare datacenter, because Google
// refuses the API from the demo server's region. Only generateContent is let through, so this is not an open proxy
// for anything else. The API key travels in the x-goog-api-key header and is never logged here.
//
// Note: *.workers.dev is blocked from Russia, so attach the Worker to a custom domain (Settings → Domains & Routes).

const UPSTREAM = "https://generativelanguage.googleapis.com";
const ALLOWED = /^\/v1beta\/models\/[A-Za-z0-9.\-]+:generateContent$/;

export default {
  async fetch(request) {
    const url = new URL(request.url);
    if (request.method !== "POST" || !ALLOWED.test(url.pathname)) {
      return new Response("Not found", { status: 404 });
    }
    const key = request.headers.get("x-goog-api-key");
    if (!key) {
      return new Response("Missing key", { status: 401 });
    }
    const upstream = await fetch(UPSTREAM + url.pathname, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": key },
      body: request.body,
    });
    return new Response(upstream.body, {
      status: upstream.status,
      headers: { "Content-Type": upstream.headers.get("Content-Type") ?? "application/json" },
    });
  },
};
