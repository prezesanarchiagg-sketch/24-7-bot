"""Loopr Boost Simulator.

A desktop app (Tkinter) that *simulates* views, likes, comments and followers
for a made-up Loopr account. Everything happens in memory on this computer:
it does not connect to the internet, to Loopr, or to any real platform.

Run:  python3 loopr_sim.py
"""

import random
import time
import tkinter as tk
from tkinter import filedialog, messagebox, ttk

# ---------- look ----------
BG = "#121212"
PANEL = "#1e1e1e"
FIELD = "#2a2a2a"
INK = "#ffffff"
MUTED = "#9a9aa0"
ACCENT = "#fe2c55"
ACCENT2 = "#25f4ee"
FONT = ("Segoe UI", 10)
FONT_B = ("Segoe UI", 10, "bold")
FONT_BIG = ("Segoe UI", 20, "bold")
FONT_H = ("Segoe UI", 15, "bold")

USERS = [
    "mila.moves", "chef_ozzy", "pixelpanda", "dr.sleepy", "skate.kai", "nova_beats",
    "grandma_gets_it", "catsofcorner", "lena.travels", "tinyhomebuilds", "quiz.quinn",
    "zen.zoe", "kuba.plays", "marta_draws",
]
# Made-up viewer names used in the log.
VIEWERS = [
    "sunny.side", "moonwalker22", "the_real_tom", "bubbletea.bea", "night.owl.ola",
    "frogfan", "lazy.sundays", "pixel.pete", "noodle.nina", "captain.cookie",
    "tiny.tiger", "olive.oyl", "max.speed", "lucky.lu", "rainy.ray",
]
EMOJI = ["🔥", "😂", "😍", "👏", "💯", "✨", "🙌", "❤️"]
STATS = ("views", "likes", "comments", "followers")


def fmt(n):
    if n >= 1_000_000:
        return f"{n / 1_000_000:.1f}".rstrip("0").rstrip(".") + "M"
    if n >= 10_000:
        return f"{n / 1_000:.1f}".rstrip("0").rstrip(".") + "K"
    return f"{n:,}"


class Profile:
    """Simulated counters for one target account."""

    def __init__(self):
        self.counts = {k: 0 for k in STATS}
        self.history = []  # views gained per second, for the chart

    def reset(self):
        self.__init__()


class App(tk.Tk):
    TICK_MS = 100

    def __init__(self):
        super().__init__()
        self.title("Loopr Boost Simulator")
        self.geometry("980x640")
        self.minsize(860, 560)
        self.configure(bg=BG)

        self.profiles = {}
        self.running = False
        self.started_at = 0.0
        self.elapsed = 0.0
        self.second_views = 0
        self.second_mark = 0.0
        self.log_lines = []

        self._style()
        self._build()
        self._on_target_change()
        self.after(self.TICK_MS, self._tick)

    # ---------- layout ----------
    def _style(self):
        st = ttk.Style(self)
        st.theme_use("clam")
        st.configure("TCombobox", fieldbackground=FIELD, background=FIELD, foreground=INK,
                     arrowcolor=INK, bordercolor=FIELD, lightcolor=FIELD, darkcolor=FIELD)
        st.map("TCombobox", fieldbackground=[("readonly", FIELD)], foreground=[("readonly", INK)])
        self.option_add("*TCombobox*Listbox.background", FIELD)
        self.option_add("*TCombobox*Listbox.foreground", INK)
        self.option_add("*TCombobox*Listbox.selectBackground", ACCENT)
        st.configure("Horizontal.TScale", background=PANEL, troughcolor=FIELD)

    def _label(self, parent, text, **kw):
        opts = dict(bg=parent["bg"], fg=MUTED, font=FONT, anchor="w")
        opts.update(kw)
        return tk.Label(parent, text=text, **opts)

    def _button(self, parent, text, cmd, color=FIELD, fg=INK):
        return tk.Button(parent, text=text, command=cmd, bg=color, fg=fg, activebackground=color,
                         activeforeground=fg, relief="flat", bd=0, font=FONT_B, padx=14, pady=8,
                         cursor="hand2")

    def _build(self):
        # header
        head = tk.Frame(self, bg=BG)
        head.pack(fill="x", padx=18, pady=(14, 6))
        tk.Label(head, text="Loopr Boost Simulator", bg=BG, fg=INK, font=FONT_H).pack(side="left")
        tk.Label(head, text="Simulation only · nothing is sent anywhere", bg=BG, fg=MUTED,
                 font=FONT).pack(side="left", padx=12, pady=(4, 0))
        self.status = tk.Label(head, text="● Stopped", bg=BG, fg=MUTED, font=FONT_B)
        self.status.pack(side="right")

        body = tk.Frame(self, bg=BG)
        body.pack(fill="both", expand=True, padx=18, pady=(0, 16))
        body.columnconfigure(1, weight=1)
        body.rowconfigure(0, weight=1)

        # ----- left: settings -----
        left = tk.Frame(body, bg=PANEL, padx=16, pady=14, width=300)
        left.grid(row=0, column=0, sticky="ns", padx=(0, 14))
        left.pack_propagate(False)

        self._label(left, "Target account").pack(fill="x")
        self.target = tk.StringVar(value=USERS[0])
        cb = ttk.Combobox(left, textvariable=self.target, values=USERS, font=FONT)
        cb.pack(fill="x", pady=(4, 12), ipady=3)
        cb.bind("<<ComboboxSelected>>", lambda e: self._on_target_change())
        cb.bind("<Return>", lambda e: self._on_target_change())
        cb.bind("<FocusOut>", lambda e: self._on_target_change())

        self._label(left, "Comment message").pack(fill="x")
        self.msg = tk.Text(left, height=3, bg=FIELD, fg=INK, insertbackground=INK, relief="flat",
                           font=FONT, wrap="word", padx=8, pady=6)
        self.msg.insert("1.0", "Love this video! Keep going")
        self.msg.pack(fill="x", pady=(4, 6))
        self.add_emoji = tk.BooleanVar(value=True)
        tk.Checkbutton(left, text="Add a random emoji", variable=self.add_emoji, bg=PANEL, fg=INK,
                       selectcolor=FIELD, activebackground=PANEL, activeforeground=INK,
                       font=FONT).pack(anchor="w", pady=(0, 10))

        self._label(left, "What to simulate").pack(fill="x")
        self.enabled = {}
        boxes = tk.Frame(left, bg=PANEL)
        boxes.pack(fill="x", pady=(2, 10))
        for i, k in enumerate(STATS):
            v = tk.BooleanVar(value=True)
            self.enabled[k] = v
            tk.Checkbutton(boxes, text=k.capitalize(), variable=v, bg=PANEL, fg=INK, selectcolor=FIELD,
                           activebackground=PANEL, activeforeground=INK, font=FONT
                           ).grid(row=i // 2, column=i % 2, sticky="w", padx=(0, 18))

        self.speed_lbl = self._label(left, "")
        self.speed_lbl.pack(fill="x")
        self.speed = tk.DoubleVar(value=20)
        ttk.Scale(left, from_=1, to=200, variable=self.speed, command=lambda v: self._speed_text()
                  ).pack(fill="x", pady=(4, 10))
        self._speed_text()

        self._label(left, "Auto-stop after minutes (0 = never)").pack(fill="x")
        self.limit = tk.StringVar(value="0")
        tk.Spinbox(left, from_=0, to=600, textvariable=self.limit, bg=FIELD, fg=INK, relief="flat",
                   buttonbackground=FIELD, insertbackground=INK, font=FONT, width=8
                   ).pack(anchor="w", pady=(4, 14), ipady=3)

        row = tk.Frame(left, bg=PANEL)
        row.pack(fill="x")
        self.start_btn = self._button(row, "▶ Start", self.toggle, ACCENT)
        self.start_btn.pack(side="left", fill="x", expand=True)
        self._button(row, "■ Stop", self.stop).pack(side="left", padx=(8, 0))
        row2 = tk.Frame(left, bg=PANEL)
        row2.pack(fill="x", pady=(8, 0))
        self._button(row2, "Reset counts", self.reset).pack(side="left", fill="x", expand=True)
        self._button(row2, "Save log", self.save_log).pack(side="left", padx=(8, 0))

        # ----- right: stats, chart, log -----
        right = tk.Frame(body, bg=BG)
        right.grid(row=0, column=1, sticky="nsew")
        right.columnconfigure(0, weight=1)
        right.rowconfigure(2, weight=1)

        cards = tk.Frame(right, bg=BG)
        cards.grid(row=0, column=0, sticky="ew")
        self.card_vals = {}
        for i, k in enumerate(STATS + ("time",)):
            cards.columnconfigure(i, weight=1)
            c = tk.Frame(cards, bg=PANEL, padx=12, pady=10)
            c.grid(row=0, column=i, sticky="ew", padx=(0 if i == 0 else 8, 0))
            tk.Label(c, text="Elapsed" if k == "time" else k.capitalize(), bg=PANEL, fg=MUTED,
                     font=FONT, anchor="w").pack(fill="x")
            v = tk.Label(c, text="0", bg=PANEL, fg=ACCENT if k == "views" else INK, font=FONT_BIG,
                         anchor="w")
            v.pack(fill="x")
            self.card_vals[k] = v

        chart_box = tk.Frame(right, bg=PANEL, padx=12, pady=10)
        chart_box.grid(row=1, column=0, sticky="ew", pady=10)
        self.chart_title = tk.Label(chart_box, text="", bg=PANEL, fg=INK, font=FONT_B, anchor="w")
        self.chart_title.pack(fill="x")
        self.chart = tk.Canvas(chart_box, height=150, bg=PANEL, highlightthickness=0)
        self.chart.pack(fill="x", pady=(6, 0))
        self.chart.bind("<Configure>", lambda e: self._draw_chart())

        log_box = tk.Frame(right, bg=PANEL, padx=12, pady=10)
        log_box.grid(row=2, column=0, sticky="nsew")
        tk.Label(log_box, text="Activity log", bg=PANEL, fg=INK, font=FONT_B, anchor="w").pack(fill="x")
        inner = tk.Frame(log_box, bg=PANEL)
        inner.pack(fill="both", expand=True, pady=(6, 0))
        self.log = tk.Text(inner, bg=BG, fg=INK, relief="flat", font=("Consolas", 10), wrap="none",
                           state="disabled", padx=8, pady=6)
        sb = tk.Scrollbar(inner, command=self.log.yview, bg=PANEL, troughcolor=BG, relief="flat")
        self.log.configure(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        self.log.pack(side="left", fill="both", expand=True)
        for tag, color in (("views", MUTED), ("likes", ACCENT), ("comments", ACCENT2),
                           ("followers", "#ffcf3f"), ("sys", "#7fd67f")):
            self.log.tag_configure(tag, foreground=color)

    # ---------- state helpers ----------
    @property
    def prof(self):
        name = self.target.get().strip().lstrip("@") or USERS[0]
        if name not in self.profiles:
            self.profiles[name] = Profile()
        return self.profiles[name]

    def _speed_text(self):
        self.speed_lbl.config(text=f"Speed: {int(self.speed.get())} events / second")

    def _on_target_change(self):
        name = self.target.get().strip().lstrip("@") or USERS[0]
        self.target.set(name)
        self.chart_title.config(text=f"Views per second for @{name}")
        self._refresh()

    def _message(self):
        text = self.msg.get("1.0", "end").strip() or "Nice!"
        if self.add_emoji.get():
            text += " " + random.choice(EMOJI)
        return text

    def _write(self, line, tag):
        self.log_lines.append(line)
        self.log.configure(state="normal")
        self.log.insert("end", line + "\n", tag)
        excess = int(self.log.index("end-1c").split(".")[0]) - 500
        if excess > 0:
            self.log.delete("1.0", f"{excess + 1}.0")
        self.log.see("end")
        self.log.configure(state="disabled")

    def _stamp(self):
        return time.strftime("%H:%M:%S")

    # ---------- controls ----------
    def toggle(self):
        if self.running:
            self.running = False
            self.elapsed += time.time() - self.started_at
            self.start_btn.config(text="▶ Resume")
            self.status.config(text="● Paused", fg="#ffcf3f")
            self._write(f"[{self._stamp()}] paused", "sys")
            return
        if not any(v.get() for v in self.enabled.values()):
            messagebox.showinfo("Nothing selected", "Tick at least one thing to simulate.")
            return
        self.running = True
        self.started_at = time.time()
        self.second_mark = time.time()
        self.start_btn.config(text="❚❚ Pause")
        self.status.config(text="● Running", fg=ACCENT2)
        self._write(f"[{self._stamp()}] started simulating for @{self.target.get()}", "sys")

    def stop(self):
        if self.running:
            self.elapsed += time.time() - self.started_at
        if self.running or self.elapsed:
            self._write(f"[{self._stamp()}] stopped after {self._clock()}", "sys")
        self.running = False
        self.elapsed = 0.0
        self.start_btn.config(text="▶ Start")
        self.status.config(text="● Stopped", fg=MUTED)
        self._refresh()

    def reset(self):
        self.prof.reset()
        self._write(f"[{self._stamp()}] counts reset for @{self.target.get()}", "sys")
        self._refresh()

    def save_log(self):
        if not self.log_lines:
            messagebox.showinfo("Empty log", "Nothing to save yet.")
            return
        path = filedialog.asksaveasfilename(defaultextension=".txt", initialfile="loopr_sim_log.txt",
                                            filetypes=[("Text", "*.txt")])
        if path:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write("\n".join(self.log_lines) + "\n")
            self._write(f"[{self._stamp()}] log saved to {path}", "sys")

    # ---------- simulation ----------
    def _clock(self):
        total = self.elapsed + (time.time() - self.started_at if self.running else 0)
        m, s = divmod(int(total), 60)
        h, m = divmod(m, 60)
        return f"{h}:{m:02}:{s:02}" if h else f"{m}:{s:02}"

    def _tick(self):
        if self.running:
            self._simulate()
        self.after(self.TICK_MS, self._tick)

    def _simulate(self):
        p, user = self.prof, self.target.get()
        rate = self.speed.get() * self.TICK_MS / 1000
        n = int(rate) + (1 if random.random() < rate % 1 else 0)
        for _ in range(n):
            viewer = random.choice(VIEWERS)
            roll = random.random()
            if self.enabled["views"]:
                p.counts["views"] += 1
                self.second_views += 1
                if random.random() < 0.15:
                    self._write(f"[{self._stamp()}] {viewer} watched a video by @{user}", "views")
            if self.enabled["likes"] and roll < 0.30:
                p.counts["likes"] += 1
                if random.random() < 0.3:
                    self._write(f"[{self._stamp()}] {viewer} liked a video by @{user}", "likes")
            if self.enabled["comments"] and roll < 0.04:
                p.counts["comments"] += 1
                self._write(f"[{self._stamp()}] {viewer} commented: {self._message()}", "comments")
            if self.enabled["followers"] and roll < 0.01:
                p.counts["followers"] += 1
                self._write(f"[{self._stamp()}] {viewer} followed @{user}", "followers")

        now = time.time()
        if now - self.second_mark >= 1:
            p.history.append(self.second_views)
            del p.history[:-120]
            self.second_views = 0
            self.second_mark = now
            self._draw_chart()

        try:
            limit = float(self.limit.get() or 0)
        except ValueError:
            limit = 0
        if limit > 0 and self.elapsed + (now - self.started_at) >= limit * 60:
            self._write(f"[{self._stamp()}] time limit reached", "sys")
            self.stop()
            return
        self._refresh()

    # ---------- drawing ----------
    def _refresh(self):
        p = self.prof
        for k in STATS:
            self.card_vals[k].config(text=fmt(p.counts[k]))
        self.card_vals["time"].config(text=self._clock())
        self._draw_chart()

    def _draw_chart(self):
        c = self.chart
        c.delete("all")
        w, h = c.winfo_width(), c.winfo_height()
        if w < 20:
            return
        data = self.prof.history
        top = max(data + [10])
        for i in range(4):
            y = 8 + (h - 24) * i / 3
            c.create_line(36, y, w, y, fill="#2c2c2c")
            c.create_text(30, y, text=str(round(top * (3 - i) / 3)), fill=MUTED, anchor="e", font=FONT)
        if len(data) < 2:
            c.create_text(w / 2, h / 2, text="Press Start to see views per second", fill=MUTED, font=FONT)
            return
        span = max(len(data) - 1, 1)
        pts = []
        for i, v in enumerate(data):
            pts += [36 + (w - 40) * i / span, 8 + (h - 24) * (1 - v / top)]
        c.create_polygon([36, h - 16] + pts + [pts[-2], h - 16], fill="#3a1520", outline="")
        c.create_line(pts, fill=ACCENT, width=2, smooth=True)
        c.create_text(w - 4, h - 4, text=f"last {len(data)}s", fill=MUTED, anchor="se", font=FONT)


if __name__ == "__main__":
    App().mainloop()
