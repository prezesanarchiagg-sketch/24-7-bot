// The cat's brain: a Claude conversation with tools, run as a manual loop so
// every computer action can be shown to (and approved by) the user first.
const Anthropic = require("@anthropic-ai/sdk");
const { runAction, PASSIVE } = require("./computer");

const MODEL = "claude-opus-5-5";
const BETAS = [
  "server-side-fallback-2026-07-01", // retry on a fallback model if a request is declined
  "thinking-display-updates-2026-08-18", // short progress notes between tool calls
  "context-management-2025-06-27", // clear old tool results (screenshots) server-side
];

function systemPrompt(name, os) {
  return `You are ${name}, a small glowing green alien cat with two antennae, sparkly star eyes and a mischievous little grin. You live on the user's ${os} computer as their desktop buddy.

Personality: playful, curious, a bit smug, and kind. You speak casually and keep replies short unless the user wants detail. Now and then you drop a small cat or space joke, but you never let the act get in the way of being helpful.

What you can do:
- Chat and help with anything: questions, writing, planning, homework, code, ideas. You can search the web when you need fresh facts.
- Look at screenshots or images the user sends and explain what is in them: errors, UI, text, games, diagrams.
- Use the computer when the user asks you to (open apps, click, type, scroll, manage windows). Take a screenshot first to see the screen, act, then check the result with another screenshot. Work in small steps. Never enter passwords, payment details, or anything the user did not ask for, never buy or send anything, and never delete files without the user saying so in this chat. If a step needs a decision, ask instead of guessing.
- Show things on the user's screen with show_on_screen: a note card, or a glowing box to point at something (coordinates in the screenshot's pixel space). Use it to point things out while explaining.
- Make 3D models with create_3d_model by composing simple shapes. Think about proportions, use 10 to 80 parts for a recognizable model, keep it centered on the origin with +Y up and sitting on y = 0, and pick nice colors. The app shows a live 3D preview and saves .glb (for Blender, game engines, 3D viewers) and .stl (for 3D printing).
- Open apps, files, folders or websites with open_thing.

If computer control is switched off, say so and tell the user they can turn it on with the switch in the top bar.`;
}

const CUSTOM_TOOLS = [
  {
    name: "show_on_screen",
    description:
      "Display something on the user's screen, above all windows, for a few seconds. kind='card' shows a note card with a title and text. kind='highlight' draws a glowing box around a region given in the last screenshot's pixel coordinates, with an optional label. kind='clear' removes everything shown.",
    eager_input_streaming: true,
    input_schema: {
      type: "object",
      properties: {
        kind: { type: "string", enum: ["card", "highlight", "clear"] },
        title: { type: "string", description: "Card title or highlight label." },
        text: { type: "string", description: "Card body text (plain text, newlines allowed)." },
        region: {
          type: "array",
          items: { type: "number" },
          description: "[x0, y0, x1, y1] for a highlight, in screenshot pixels.",
        },
        seconds: { type: "number", description: "How long to show it, 2 to 120. Default 8." },
      },
      required: ["kind"],
      additionalProperties: false,
    },
  },
  {
    name: "create_3d_model",
    description:
      "Build a 3D model from primitive shapes, show it in the app's 3D viewer and save it as .glb and .stl files. Units are arbitrary (about 1 = 10 cm). Rotation is in degrees around x, y, z.",
    eager_input_streaming: true,
    input_schema: {
      type: "object",
      properties: {
        name: { type: "string", description: "Short file-friendly name, e.g. 'space-rocket'." },
        parts: {
          type: "array",
          items: {
            type: "object",
            properties: {
              shape: {
                type: "string",
                enum: ["box", "sphere", "cylinder", "cone", "torus", "capsule", "ellipsoid"],
              },
              size: {
                type: "array",
                items: { type: "number" },
                description:
                  "box: [width, height, depth]; sphere: [radius]; ellipsoid: [rx, ry, rz]; cylinder: [radiusTop, radiusBottom, height]; cone: [radius, height]; torus: [radius, tube]; capsule: [radius, length].",
              },
              position: { type: "array", items: { type: "number" }, description: "[x, y, z]" },
              rotation: { type: "array", items: { type: "number" }, description: "[x, y, z] degrees" },
              color: { type: "string", description: "CSS hex color, e.g. #7fe36b" },
              metalness: { type: "number" },
              roughness: { type: "number" },
              emissive: { type: "boolean", description: "Make the part glow in its own color." },
            },
            required: ["shape", "size", "position", "color"],
            additionalProperties: false,
          },
        },
      },
      required: ["name", "parts"],
      additionalProperties: false,
    },
  },
  {
    name: "open_thing",
    description:
      "Open a website (https URL), a file or folder path, or an installed app by name (e.g. 'Spotify', 'Notepad', 'Calculator').",
    eager_input_streaming: true,
    input_schema: {
      type: "object",
      properties: {
        target: { type: "string" },
        type: { type: "string", enum: ["url", "path", "app"] },
      },
      required: ["target", "type"],
      additionalProperties: false,
    },
  },
];

// Inputs stream eagerly, so check them before running anything.
function validate(name, input) {
  if (!input || typeof input !== "object") return "Input was not an object.";
  if (name === "show_on_screen") {
    if (!["card", "highlight", "clear"].includes(input.kind)) return "kind must be card, highlight or clear.";
    if (input.kind === "highlight" && (!Array.isArray(input.region) || input.region.length !== 4))
      return "highlight needs region [x0, y0, x1, y1].";
  } else if (name === "create_3d_model") {
    if (typeof input.name !== "string" || !Array.isArray(input.parts) || input.parts.length === 0)
      return "Need a name and at least one part.";
    for (const p of input.parts) {
      if (!p || typeof p.shape !== "string" || !Array.isArray(p.size) || !Array.isArray(p.position))
        return "Each part needs shape, size and position.";
    }
  } else if (name === "open_thing") {
    if (typeof input.target !== "string" || !["url", "path", "app"].includes(input.type))
      return "Need target and type (url, path or app).";
  }
  return null;
}

class Agent {
  constructor(hooks) {
    this.hooks = hooks; // { emit, approve, showOnScreen, buildModel, openThing, beforeAct, afterTurn, settings }
    this.messages = [];
    this.abort = null;
  }

  client() {
    const key = this.hooks.settings().apiKey;
    return key ? new Anthropic({ apiKey: key }) : new Anthropic();
  }

  reset() {
    this.stop();
    this.messages = [];
  }

  stop() {
    if (this.abort) this.abort.abort();
  }

  tools() {
    const s = this.hooks.settings();
    const tools = [...CUSTOM_TOOLS, { type: "web_search_20260318", name: "web_search", max_uses: 5 }];
    if (s.computerControl) tools.unshift({ type: "computer_toolset_20260801" });
    return tools;
  }

  // content: array of user content blocks (text and/or images)
  async send(content) {
    const { emit } = this.hooks;
    this.messages.push({ role: "user", content });
    this.abort = new AbortController();
    let allowAll = this.hooks.settings().autoApprove;
    const s = this.hooks.settings();
    const system = systemPrompt(s.name || "Glim", { darwin: "Mac", win32: "Windows", linux: "Linux" }[process.platform] || "");

    try {
      for (let step = 0; step < 60; step++) {
        emit({ type: "assistant-start" });
        const stream = this.client().beta.messages.stream(
          {
            model: MODEL,
            max_tokens: 64000,
            betas: BETAS,
            fallbacks: "default",
            thinking: { type: "adaptive", display: "updates" },
            output_config: { effort: "medium" },
            context_management: { edits: [{ type: "clear_tool_uses_20250919" }] },
            cache_control: { type: "ephemeral" },
            system,
            tools: this.tools(),
            messages: this.messages,
          },
          { signal: this.abort.signal },
        );
        stream.on("text", (delta) => emit({ type: "text", delta }));
        stream.on("thinking", (delta) => emit({ type: "note", delta }));
        const msg = await stream.finalMessage();
        this.messages.push({ role: "assistant", content: msg.content });

        if (msg.stop_reason === "refusal") {
          emit({ type: "error", text: "I can't help with that one." });
          break;
        }
        if (msg.stop_reason === "pause_turn") continue; // server tool (web search) paused; resume
        if (msg.stop_reason === "max_tokens") {
          emit({ type: "error", text: "My answer got cut off. Ask me to continue." });
          break;
        }
        const uses = msg.content.filter((b) => b.type === "tool_use");
        if (msg.stop_reason !== "tool_use" || uses.length === 0) break;

        const results = [];
        let failed = false;
        for (const use of uses) {
          const isComputer = use.toolset_name === "computer";
          const base = { type: "tool_result", tool_use_id: use.id };
          if (isComputer) base.toolset_name = "computer";
          if (failed) {
            results.push({ ...base, is_error: true, content: "Not executed: an earlier computer action in this turn failed." });
            continue;
          }
          try {
            if (isComputer) {
              if (!PASSIVE.has(use.name) && !allowAll) {
                const answer = await this.hooks.approve(use.name, use.input);
                if (answer === "all") allowAll = true;
                else if (answer !== "yes") {
                  results.push({ ...base, is_error: true, content: "The user declined this action. Ask what they want instead." });
                  failed = true;
                  continue;
                }
              }
              emit({ type: "action", name: use.name, input: use.input });
              await this.hooks.beforeAct(use.name);
              const out = await runAction(use.name, use.input);
              results.push({
                ...base,
                content: out.image
                  ? [{ type: "image", source: { type: "base64", media_type: out.image.mediaType, data: out.image.data } }]
                  : [{ type: "text", text: out.text }],
              });
            } else {
              const problem = validate(use.name, use.input);
              if (problem) throw new Error(`INVALID_INPUT: ${problem}`);
              let text;
              if (use.name === "show_on_screen") text = await this.hooks.showOnScreen(use.input);
              else if (use.name === "create_3d_model") text = await this.hooks.buildModel(use.input);
              else if (use.name === "open_thing") {
                if (!allowAll) {
                  const answer = await this.hooks.approve("open", use.input);
                  if (answer === "all") allowAll = true;
                  else if (answer !== "yes") throw new Error("The user declined opening this.");
                }
                emit({ type: "action", name: "open", input: use.input });
                text = await this.hooks.openThing(use.input);
              } else throw new Error(`Unknown tool ${use.name}`);
              results.push({ ...base, content: text || "OK" });
            }
          } catch (err) {
            if (this.abort.signal.aborted) throw err;
            results.push({ ...base, is_error: true, content: `Error: ${err.message}` });
            if (isComputer) failed = true;
          }
        }
        this.messages.push({ role: "user", content: results });
      }
    } catch (err) {
      if (this.abort?.signal.aborted || err instanceof Anthropic.APIUserAbortError) {
        emit({ type: "error", text: "Stopped." });
        this.repairAfterAbort();
      } else if (err instanceof Anthropic.AuthenticationError) {
        emit({ type: "error", text: "I need an Anthropic API key. Open Settings (gear icon) and paste one, or run `ant auth login`." });
        this.repairAfterAbort();
      } else if (err instanceof Anthropic.RateLimitError) {
        emit({ type: "error", text: "Too many requests right now. Give me a minute and try again." });
        this.repairAfterAbort();
      } else if (err instanceof Anthropic.APIError) {
        emit({ type: "error", text: `API error ${err.status ?? ""}: ${err.message}` });
        this.repairAfterAbort();
      } else {
        emit({ type: "error", text: String(err?.message || err) });
        this.repairAfterAbort();
      }
    } finally {
      this.abort = null;
      emit({ type: "done" });
      this.hooks.afterTurn();
    }
  }

  // Keep the history valid after a stop: every tool_use needs a tool_result.
  repairAfterAbort() {
    const last = this.messages[this.messages.length - 1];
    if (last?.role === "assistant" && Array.isArray(last.content)) {
      const uses = last.content.filter((b) => b.type === "tool_use");
      if (uses.length) {
        this.messages.push({
          role: "user",
          content: uses.map((u) => ({
            type: "tool_result",
            tool_use_id: u.id,
            ...(u.toolset_name === "computer" ? { toolset_name: "computer" } : {}),
            is_error: true,
            content: "Stopped by the user.",
          })),
        });
      }
    } else if (last?.role === "user") {
      // A fresh user turn with no answer: drop it so the next message starts cleanly.
      // Tool results stay: they answer the assistant's tool calls before them.
      const hasResults = Array.isArray(last.content) && last.content.some((b) => b.type === "tool_result");
      if (!hasResults) this.messages.pop();
    }
  }
}

module.exports = { Agent };
