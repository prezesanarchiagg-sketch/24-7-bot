// Screen capture and mouse/keyboard control for the computer use toolset.
// Claude sees screenshots that are scaled to fit the model's image limits, and
// answers in that pixel space. Everything here maps those coordinates back to
// the real primary display.
const { desktopCapturer, screen } = require("electron");
const { mouse, keyboard, Key, Button, Point } = require("@nut-tree-fork/nut-js");

mouse.config.autoDelayMs = 30;
mouse.config.mouseSpeed = 2000;
keyboard.config.autoDelayMs = 8;

const MAX_EDGE = 2576; // high-resolution tier (Claude 4.7 and later)
const MAX_TOKENS = 4784;

// Largest aspect-preserving size that fits both the edge and the visual-token limit.
function fitSize(width, height) {
  const fits = (w, h) =>
    Math.ceil(w / 28) * 28 <= MAX_EDGE &&
    Math.ceil(h / 28) * 28 <= MAX_EDGE &&
    Math.ceil(w / 28) * Math.ceil(h / 28) <= MAX_TOKENS;
  if (fits(width, height)) return [width, height];
  if (height > width) {
    const [h, w] = fitSize(height, width);
    return [w, h];
  }
  const aspect = width / height;
  let lo = 1;
  let hi = width;
  while (lo + 1 < hi) {
    const mid = Math.floor((lo + hi) / 2);
    if (fits(mid, Math.max(Math.round(mid / aspect), 1))) lo = mid;
    else hi = mid;
  }
  return [lo, Math.max(Math.round(lo / aspect), 1)];
}

// Size of the last screenshot Claude saw, so its coordinates can be mapped back.
let shot = null;

async function captureScreen() {
  const display = screen.getPrimaryDisplay();
  const physW = Math.round(display.bounds.width * display.scaleFactor);
  const physH = Math.round(display.bounds.height * display.scaleFactor);
  const [w, h] = fitSize(physW, physH);
  const sources = await desktopCapturer.getSources({
    types: ["screen"],
    thumbnailSize: { width: w, height: h },
  });
  const src =
    sources.find((s) => String(s.display_id) === String(display.id)) || sources[0];
  if (!src) throw new Error("No screen available to capture (is screen recording allowed?)");
  let img = src.thumbnail;
  let size = img.getSize();
  if (size.width === 0) throw new Error("Screen capture came back empty. On macOS, allow Screen Recording for this app.");
  // Thumbnails may come back slightly off the requested size; make sure we stay inside the limits.
  const [fw, fh] = fitSize(size.width, size.height);
  if (fw !== size.width || fh !== size.height) {
    img = img.resize({ width: fw, height: fh, quality: "best" });
    size = img.getSize();
  }
  shot = { w: size.width, h: size.height, display };
  return { data: img.toJPEG(85).toString("base64"), mediaType: "image/jpeg", width: size.width, height: size.height };
}

async function captureRegion([x0, y0, x1, y1]) {
  if (!shot) await captureScreen();
  const display = screen.getPrimaryDisplay();
  const physW = Math.round(display.bounds.width * display.scaleFactor);
  const physH = Math.round(display.bounds.height * display.scaleFactor);
  const sources = await desktopCapturer.getSources({ types: ["screen"], thumbnailSize: { width: physW, height: physH } });
  const src = sources.find((s) => String(s.display_id) === String(display.id)) || sources[0];
  const full = src.thumbnail;
  const fs = full.getSize();
  const sx = fs.width / shot.w;
  const sy = fs.height / shot.h;
  const rect = {
    x: Math.max(0, Math.round(Math.min(x0, x1) * sx)),
    y: Math.max(0, Math.round(Math.min(y0, y1) * sy)),
    width: Math.max(1, Math.round(Math.abs(x1 - x0) * sx)),
    height: Math.max(1, Math.round(Math.abs(y1 - y0) * sy)),
  };
  rect.width = Math.min(rect.width, fs.width - rect.x);
  rect.height = Math.min(rect.height, fs.height - rect.y);
  let crop = full.crop(rect);
  const [zw, zh] = scaleInto(rect.width, rect.height, shot.w, shot.h);
  crop = crop.resize({ width: zw, height: zh, quality: "best" });
  return { data: crop.toJPEG(90).toString("base64"), mediaType: "image/jpeg" };
}

function scaleInto(w, h, maxW, maxH) {
  const s = Math.min(maxW / w, maxH / h);
  return fitSize(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)));
}

// Screenshot pixels -> Electron DIP coordinates on the primary display.
function toDip([x, y]) {
  if (!shot) throw new Error("Take a screenshot first so coordinates have a reference.");
  const b = shot.display.bounds;
  const cx = Math.min(Math.max(x, 0), shot.w - 1);
  const cy = Math.min(Math.max(y, 0), shot.h - 1);
  return { x: b.x + (cx * b.width) / shot.w, y: b.y + (cy * b.height) / shot.h };
}

// DIP -> the coordinate space the OS input layer uses.
function toInput(pt) {
  if (process.platform === "win32") {
    const p = screen.dipToScreenPoint(pt);
    return new Point(Math.round(p.x), Math.round(p.y));
  }
  if (process.platform === "linux") {
    const f = shot.display.scaleFactor || 1;
    return new Point(Math.round(pt.x * f), Math.round(pt.y * f));
  }
  return new Point(Math.round(pt.x), Math.round(pt.y)); // macOS uses points
}

// Electron DIP -> screenshot pixels (for cursor_position).
function fromDip(pt) {
  if (!shot) return pt;
  const b = shot.display.bounds;
  return { x: Math.round(((pt.x - b.x) * shot.w) / b.width), y: Math.round(((pt.y - b.y) * shot.h) / b.height) };
}

const KEY_ALIASES = {
  return: Key.Enter, enter: Key.Enter, kp_enter: Key.Enter, esc: Key.Escape, escape: Key.Escape,
  tab: Key.Tab, space: Key.Space, backspace: Key.Backspace, delete: Key.Delete, del: Key.Delete,
  insert: Key.Insert, home: Key.Home, end: Key.End, page_up: Key.PageUp, pageup: Key.PageUp, prior: Key.PageUp,
  page_down: Key.PageDown, pagedown: Key.PageDown, next: Key.PageDown, up: Key.Up, down: Key.Down,
  left: Key.Left, right: Key.Right, ctrl: Key.LeftControl, control: Key.LeftControl, control_l: Key.LeftControl,
  control_r: Key.RightControl, shift: Key.LeftShift, shift_l: Key.LeftShift, shift_r: Key.RightShift,
  alt: Key.LeftAlt, alt_l: Key.LeftAlt, alt_r: Key.RightAlt, option: Key.LeftAlt,
  super: Key.LeftSuper, super_l: Key.LeftSuper, win: Key.LeftWin, windows: Key.LeftWin, meta: Key.LeftMeta,
  cmd: Key.LeftCmd, command: Key.LeftCmd, capslock: Key.CapsLock, caps_lock: Key.CapsLock, menu: Key.Menu,
  print: Key.Print, minus: Key.Minus, equal: Key.Equal, plus: Key.Equal, comma: Key.Comma, period: Key.Period,
  slash: Key.Slash, backslash: Key.Backslash, semicolon: Key.Semicolon, apostrophe: Key.Quote, quote: Key.Quote,
  grave: Key.Grave, bracketleft: Key.LeftBracket, bracketright: Key.RightBracket,
  "-": Key.Minus, "=": Key.Equal, ",": Key.Comma, ".": Key.Period, "/": Key.Slash, "\\": Key.Backslash,
  ";": Key.Semicolon, "'": Key.Quote, "`": Key.Grave, "[": Key.LeftBracket, "]": Key.RightBracket,
  audiomute: Key.AudioMute, xf86audiomute: Key.AudioMute, xf86audioraisevolume: Key.AudioVolUp,
  xf86audiolowervolume: Key.AudioVolDown, xf86audioplay: Key.AudioPlay, xf86audionext: Key.AudioNext,
  xf86audioprev: Key.AudioPrev,
};

function parseKey(name) {
  const n = name.trim();
  const low = n.toLowerCase();
  if (KEY_ALIASES[low] !== undefined) return KEY_ALIASES[low];
  // "super" on macOS means Command.
  if (/^[a-z]$/i.test(n)) return Key[n.toUpperCase()];
  if (/^[0-9]$/.test(n)) return Key[`Num${n}`];
  if (/^f([1-9]|1[0-9]|2[0-4])$/i.test(n)) return Key[n.toUpperCase()];
  if (Key[n] !== undefined) return Key[n];
  throw new Error(`Unknown key: ${name}`);
}

function parseCombo(text) {
  const parts = text === "+" ? ["+"] : text.split("+").filter(Boolean);
  return parts.map((p) => {
    const k = parseKey(p);
    if (process.platform === "darwin" && k === Key.LeftSuper) return Key.LeftCmd;
    return k;
  });
}

async function withModifiers(text, fn) {
  const mods = text ? parseCombo(text) : [];
  if (mods.length) await keyboard.pressKey(...mods);
  try {
    await fn();
  } finally {
    if (mods.length) await keyboard.releaseKey(...mods);
  }
}

async function moveTo(coordinate) {
  await mouse.setPosition(toInput(toDip(coordinate)));
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// Runs one member of computer_toolset_20260801. Returns {text} or {image}.
async function runAction(name, input) {
  switch (name) {
    case "screenshot": {
      const s = await captureScreen();
      return { image: s };
    }
    case "zoom":
      return { image: await captureRegion(input.region) };
    case "cursor_position": {
      const p = fromDip(screen.getCursorScreenPoint());
      return { text: `X=${p.x}, Y=${p.y}` };
    }
    case "mouse_move":
      await moveTo(input.coordinate);
      return { text: "OK" };
    case "left_click":
    case "right_click":
    case "middle_click":
    case "double_click":
    case "triple_click": {
      if (input.coordinate) await moveTo(input.coordinate);
      const btn = name === "right_click" ? Button.RIGHT : name === "middle_click" ? Button.MIDDLE : Button.LEFT;
      const times = name === "double_click" ? 2 : name === "triple_click" ? 3 : 1;
      await withModifiers(input.text, async () => {
        for (let i = 0; i < times; i++) {
          await mouse.click(btn);
          if (i < times - 1) await sleep(40);
        }
      });
      return { text: "OK" };
    }
    case "left_click_drag":
      await moveTo(input.start_coordinate);
      await withModifiers(input.text, async () => {
        await mouse.pressButton(Button.LEFT);
        await sleep(60);
        await moveTo(input.coordinate);
        await sleep(60);
        await mouse.releaseButton(Button.LEFT);
      });
      return { text: "OK" };
    case "left_mouse_down":
      await mouse.pressButton(Button.LEFT);
      return { text: "OK" };
    case "left_mouse_up":
      await mouse.releaseButton(Button.LEFT);
      return { text: "OK" };
    case "scroll": {
      if (input.coordinate) await moveTo(input.coordinate);
      const amount = Math.max(1, Math.min(50, input.scroll_amount || 3)) * 100;
      await withModifiers(input.text, async () => {
        const d = input.scroll_direction;
        if (d === "up") await mouse.scrollUp(amount);
        else if (d === "down") await mouse.scrollDown(amount);
        else if (d === "left") await mouse.scrollLeft(amount);
        else if (d === "right") await mouse.scrollRight(amount);
        else throw new Error(`Bad scroll_direction: ${d}`);
      });
      return { text: "OK" };
    }
    case "type":
      await keyboard.type(String(input.text ?? ""));
      return { text: "OK" };
    case "key": {
      const keys = parseCombo(String(input.text));
      const repeat = Math.max(1, Math.min(100, input.repeat || 1));
      for (let i = 0; i < repeat; i++) {
        await keyboard.pressKey(...keys);
        await keyboard.releaseKey(...keys);
      }
      return { text: "OK" };
    }
    case "hold_key": {
      const keys = parseCombo(String(input.text));
      await keyboard.pressKey(...keys);
      await sleep(Math.min(300, Math.max(0, input.duration || 1)) * 1000);
      await keyboard.releaseKey(...keys);
      return { text: "OK" };
    }
    case "wait":
      await sleep(Math.min(300, Math.max(0, input.duration || 1)) * 1000);
      return { text: "OK" };
    default:
      throw new Error(`Unsupported computer action: ${name}`);
  }
}

// Read-only actions never need the user's approval.
const PASSIVE = new Set(["screenshot", "zoom", "cursor_position", "wait"]);

module.exports = { runAction, captureScreen, toDip, PASSIVE, getShot: () => shot };
