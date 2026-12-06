import http from "node:http";

const port = Number(process.env.PORT || 8787);
const apiKey = process.env.OPENAI_API_KEY;
const appToken = process.env.APP_TOKEN;
const model = process.env.OPENAI_MODEL || "gpt-4.1-mini";

function reply(res, status, body) {
  res.writeHead(status, { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" });
  res.end(JSON.stringify(body));
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") return reply(res, 200, { ok: true });
  if (req.method !== "POST" || req.url !== "/api/coach") return reply(res, 404, { error: "not_found" });
  if (!appToken || req.headers.authorization !== `Bearer ${appToken}`) return reply(res, 401, { error: "unauthorized" });
  if (!apiKey) return reply(res, 503, { error: "AI backend is not configured" });

  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 20000) return reply(res, 413, { error: "request_too_large" });
  }
  let input;
  try { input = JSON.parse(raw); } catch { return reply(res, 400, { error: "invalid_json" }); }
  if (typeof input.prompt !== "string" || !input.prompt.trim() || input.prompt.length > 8000) return reply(res, 400, { error: "invalid_prompt" });

  try {
    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: { authorization: `Bearer ${apiKey}`, "content-type": "application/json" },
      body: JSON.stringify({ model, input: [{ role: "system", content: [{ type: "input_text", text: "You are a cautious fitness and wellness coach. Offer general educational guidance, do not diagnose, and encourage professional care for medical concerns." }] }, { role: "user", content: [{ type: "input_text", text: input.prompt }] }] }),
    });
    const data = await upstream.json();
    if (!upstream.ok) return reply(res, 502, { error: "AI provider request failed" });
    const output = data.output_text || (data.output || []).flatMap(x => x.content || []).find(x => x.type === "output_text")?.text || "";
    return reply(res, 200, { answer: output });
  } catch { return reply(res, 502, { error: "AI provider unavailable" }); }
});

server.listen(port, "0.0.0.0", () => console.log(`Aftab AI proxy listening on ${port}`));
