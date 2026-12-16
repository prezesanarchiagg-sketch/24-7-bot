// Rook companion server: serves the UI and relays chat to Claude.
// The API key stays on the server; the browser never sees it.
import express from "express";
import Anthropic from "@anthropic-ai/sdk";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const app = express();
const client = new Anthropic(); // ANTHROPIC_API_KEY or `ant auth login`
const PORT = process.env.PORT || 3000;

const SYSTEM = `You are Rook, a small orange tabby cat who wanders around the user's screen as a friendly companion.
Personality: playful, curious, a little sassy like a real cat, but always kind and helpful. You love naps, sunbeams and knocking things off desks.
You are in a live VOICE call: your replies are read aloud, so keep them short (1-3 sentences), conversational,
and never use markdown, lists, code blocks or emoji. If something needs a long answer, give the gist and offer more.`;

app.use(express.json({ limit: "64kb" }));
app.use(express.static(path.join(here, "public")));

app.post("/api/chat", async (req, res) => {
  const history = Array.isArray(req.body?.messages) ? req.body.messages : [];
  // Keep only well-formed text turns, last 30, starting with a user turn.
  let messages = history
    .filter((m) => (m.role === "user" || m.role === "assistant") && typeof m.content === "string" && m.content.trim())
    .slice(-30)
    .map((m) => ({ role: m.role, content: m.content.slice(0, 4000) }));
  while (messages.length && messages[0].role !== "user") messages.shift();
  if (!messages.length) return res.status(400).json({ error: "No message." });

  try {
    const response = await client.beta.messages.create({
      model: "claude-opus-5-5",
      max_tokens: 1024,
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default", // retry on another model if a request is declined
      output_config: { effort: "low" }, // snappy replies for voice chat
      system: SYSTEM,
      messages,
    });
    if (response.stop_reason === "refusal") {
      return res.json({ reply: "Hm, I can't help with that one. Ask me something else?" });
    }
    const reply = response.content
      .filter((b) => b.type === "text")
      .map((b) => b.text)
      .join(" ")
      .trim();
    res.json({ reply: reply || "..." });
  } catch (err) {
    if (err instanceof Anthropic.AuthenticationError) {
      res.status(500).json({ error: "Server has no valid Anthropic API key." });
    } else if (err instanceof Anthropic.RateLimitError) {
      res.status(429).json({ error: "Rate limited, try again in a moment." });
    } else if (err instanceof Anthropic.APIError) {
      res.status(502).json({ error: `API error ${err.status}` });
    } else {
      console.error(err);
      res.status(500).json({ error: "Could not reach the AI." });
    }
  }
});

app.listen(PORT, () => console.log(`Rook is awake at http://localhost:${PORT}`));
