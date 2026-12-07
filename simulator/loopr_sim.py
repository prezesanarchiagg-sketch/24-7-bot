"""Loopr Boost Simulator (computer version).

A desktop app (Tkinter) for the made-up Loopr app. Search a directory of
fake Loopr users, open one, and run a simulated "farm" of views, likes,
comments and followers on their whole account or on one video.

Everything is invented and kept in memory on this computer. It does not
connect to the internet, to Loopr, or to any real platform.

Run:  python loopr_sim.py      (Windows)
      python3 loopr_sim.py     (Mac / Linux)
"""

import random
import time
import tkinter as tk
from tkinter import filedialog, messagebox, ttk

# ---------- look ----------
BG = "#121212"
PANEL = "#1e1e1e"
FIELD = "#2a2a2a"
HOVER = "#2f2f2f"
INK = "#ffffff"
MUTED = "#9a9aa0"
ACCENT = "#fe2c55"
ACCENT2 = "#25f4ee"
GOLD = "#ffcf3f"
FONT = ("Segoe UI", 10)
FONT_S = ("Segoe UI", 9)
FONT_B = ("Segoe UI", 10, "bold")
FONT_BIG = ("Segoe UI", 20, "bold")
FONT_H = ("Segoe UI", 15, "bold")
FONT_NAME = ("Segoe UI", 13, "bold")

STATS = ("views", "likes", "comments", "followers")
EMOJI = ["🔥", "😂", "😍", "👏", "💯", "✨", "🙌", "❤️"]
VIEWERS = [
    "sunny.side", "moonwalker22", "the_real_tom", "bubbletea.bea", "night.owl.ola",
    "frogfan", "lazy.sundays", "pixel.pete", "noodle.nina", "captain.cookie",
    "tiny.tiger", "olive.oyl", "max.speed", "lucky.lu", "rainy.ray",
]


def fmt(n):
    if n >= 1_000_000:
        return f"{n / 1_000_000:.1f}".rstrip("0").rstrip(".") + "M"
    if n >= 10_000:
        return f"{n / 1_000:.1f}".rstrip("0").rstrip(".") + "K"
    return f"{n:,}"


# ---------- fake user directory ----------
FIRST = ["mila", "kuba", "zoe", "ozzy", "lena", "kai", "nova", "marta", "quinn", "theo", "ivy", "leo",
         "nina", "otto", "ruby", "finn", "ada", "max", "luna", "sam", "eli", "maya", "noah", "iris"]
TOPICS = {
    "dance": ("moves", "dancer", ["New routine, try it with me 💃", "Learn this in 15 seconds", "Freestyle Friday"]),
    "food": ("cooks", "home cook", ["3-ingredient pasta 🍝", "Midnight snack ideas", "Rating every cereal"]),
    "gaming": ("plays", "gamer", ["Clutch of the year?", "Speedrun attempt #40", "Ranked grind continues"]),
    "art": ("draws", "artist", ["Drawing your requests ✏️", "Satisfying paint mix", "Sketchbook tour"]),
    "travel": ("travels", "traveller", ["Hidden beach no one knows", "48h in the mountains", "Cheapest city trip"]),
    "music": ("beats", "producer", ["Beat from a kitchen sound", "Piano cover, slowed", "Making a song in 60s"]),
    "pets": ("pets", "pet parent", ["He heard the treat bag 🐶", "Cat vs cucumber", "Morning zoomies"]),
    "comedy": ("lol", "comedian", ["POV: Monday again", "My mum on the phone", "Wait for the end 👀"]),
    "fitness": ("lifts", "coach", ["5 min ab burner", "Form check please", "Day 30 transformation"]),
    "diy": ("builds", "maker", ["Tiny cabin build, day 47", "Fixing my old bike", "Room makeover under $50"]),
}
COLORS = ["#fe2c55", "#7a5cff", "#00a3ff", "#ff8a00", "#18c37e", "#e94bd2", "#2bb3a3", "#d4a017"]


class Video:
    def __init__(self, rng, caption):
        self.caption = caption
        self.counts = {"views": rng.randint(800, 900_000), "likes": 0, "comments": 0}
        self.counts["likes"] = int(self.counts["views"] * rng.uniform(.03, .12))
        self.counts["comments"] = int(self.counts["likes"] * rng.uniform(.01, .06))
        self.history = []


class User:
    def __init__(self, rng, i):
        topic = rng.choice(list(TOPICS))
        suffix, role, caps = TOPICS[topic]
        first = FIRST[i % len(FIRST)]
        sep = rng.choice([".", "_", ""])
        self.name = f"{first}{sep}{suffix}" + (str(rng.randint(2, 99)) if i >= len(FIRST) else "")
        self.display = f"{first.capitalize()} the {role}"
        self.topic = topic
        self.color = COLORS[i % len(COLORS)]
        self.verified = rng.random() < .15
        self.bio = f"{role.capitalize()} · posting {topic} every day · Loopr demo account"
        self.followers = rng.randint(120, 2_400_000)
        self.following = rng.randint(10, 900)
        self.videos = [Video(rng, f"{rng.choice(caps)} #{topic}") for _ in range(rng.randint(5, 9))]
        self.gained = {k: 0 for k in STATS}  # what the simulator added
        self.history = []

    @property
    def total_views(self):
        return sum(v.counts["views"] for v in self.videos)

    def matches(self, q):
        q = q.lower().lstrip("@")
        return not q or q in self.name or q in self.display.lower() or q in self.topic or q in self.bio.lower()


def build_directory(n=60, seed=7):
    rng = random.Random(seed)
    users, seen = [], set()
    i = 0
    while len(users) < n:
        u = User(rng, i)
        i += 1
        if u.name not in seen:
            seen.add(u.name)
            users.append(u)
    return users


# ---------- app ----------
class App(tk.Tk):
    TICK_MS = 100

    def __init__(self):
        super().__init__()
        self.title("Loopr Boost Simulator")
        self.geometry("1360x840")
        self.minsize(1120, 680)
        self.configure(bg=BG)
        try:
            self.state("zoomed")  # full screen-size window on Windows
        except tk.TclError:
            pass

        self.users = build_directory()
        self.user = None
        self.video = None  # None = whole account
        self.running = False
        self.started_at = 0.0
        self.elapsed = 0.0
        self.sec_views = 0
        self.sec_mark = 0.0
        self.log_lines = []

        self._style()
        self._build()
        self._search()
        self.select_user(self.users[0])
        self.after(self.TICK_MS, self._tick)
        self.bind("<Control-f>", lambda e: (self.q_entry.focus_set(), "break"))
        self.bind("<space>", self._space)
        self.bind("<Escape>", lambda e: self.stop())

    # ---------- widgets ----------
    def _style(self):
        st = ttk.Style(self)
        st.theme_use("clam")
        st.configure("TCombobox", fieldbackground=FIELD, background=FIELD, foreground=INK, arrowcolor=INK,
                     bordercolor=FIELD, lightcolor=FIELD, darkcolor=FIELD)
        st.map("TCombobox", fieldbackground=[("readonly", FIELD)], foreground=[("readonly", INK)])
        self.option_add("*TCombobox*Listbox.background", FIELD)
        self.option_add("*TCombobox*Listbox.foreground", INK)
        self.option_add("*TCombobox*Listbox.selectBackground", ACCENT)
        st.configure("Horizontal.TScale", background=PANEL, troughcolor=FIELD)
        st.configure("Vertical.TScrollbar", background=FIELD, troughcolor=PANEL, bordercolor=PANEL,
                     arrowcolor=MUTED, lightcolor=FIELD, darkcolor=FIELD)

    def _label(self, parent, text, **kw):
        opts = dict(bg=parent["bg"], fg=MUTED, font=FONT, anchor="w")
        opts.update(kw)
        return tk.Label(parent, text=text, **opts)

    def _button(self, parent, text, cmd, color=FIELD, fg=INK):
        return tk.Button(parent, text=text, command=cmd, bg=color, fg=fg, activebackground=color,
                         activeforeground=fg, relief="flat", bd=0, font=FONT_B, padx=14, pady=8,
                         cursor="hand2")

    def _check(self, parent, text, var):
        return tk.Checkbutton(parent, text=text, variable=var, bg=parent["bg"], fg=INK, selectcolor=FIELD,
                              activebackground=parent["bg"], activeforeground=INK, font=FONT)

    def _avatar(self, parent, user, size):
        c = tk.Canvas(parent, width=size, height=size, bg=parent["bg"], highlightthickness=0)
        c.create_oval(1, 1, size - 1, size - 1, fill=user.color, outline="")
        c.create_text(size / 2, size / 2, text=user.name[0].upper(), fill=INK,
                      font=("Segoe UI", max(9, size // 3), "bold"))
        return c

    def _scroll_area(self, parent):
        """A vertically scrolling frame. Returns (outer, inner)."""
        outer = tk.Frame(parent, bg=parent["bg"])
        canvas = tk.Canvas(outer, bg=parent["bg"], highlightthickness=0)
        sb = ttk.Scrollbar(outer, orient="vertical", command=canvas.yview)
        inner = tk.Frame(canvas, bg=parent["bg"])
        win = canvas.create_window((0, 0), window=inner, anchor="nw")
        inner.bind("<Configure>", lambda e: canvas.configure(scrollregion=canvas.bbox("all")))
        canvas.bind("<Configure>", lambda e: canvas.itemconfigure(win, width=e.width))
        canvas.configure(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        canvas.pack(side="left", fill="both", expand=True)

        def wheel(e):
            delta = -1 if (e.num == 4 or e.delta > 0) else 1
            canvas.yview_scroll(delta * 3, "units")
        for w in (canvas, inner):
            w.bind("<Enter>", lambda e: (canvas.bind_all("<MouseWheel>", wheel),
                                         canvas.bind_all("<Button-4>", wheel), canvas.bind_all("<Button-5>", wheel)))
            w.bind("<Leave>", lambda e: (canvas.unbind_all("<MouseWheel>"),
                                         canvas.unbind_all("<Button-4>"), canvas.unbind_all("<Button-5>")))
        outer.canvas = canvas
        return outer, inner

    def _build(self):
        head = tk.Frame(self, bg=BG)
        head.pack(fill="x", padx=18, pady=(14, 8))
        logo = tk.Canvas(head, width=30, height=30, bg=BG, highlightthickness=0)
        logo.create_rectangle(0, 0, 30, 30, fill=ACCENT, outline="")
        logo.create_polygon(11, 8, 23, 15, 11, 22, fill=INK)
        logo.pack(side="left")
        tk.Label(head, text="Loopr Boost Simulator", bg=BG, fg=INK, font=FONT_H).pack(side="left", padx=10)
        tk.Label(head, text="Fake users, fake numbers · nothing is sent anywhere", bg=BG, fg=MUTED,
                 font=FONT).pack(side="left", pady=(4, 0))
        self.status = tk.Label(head, text="● Stopped", bg=BG, fg=MUTED, font=FONT_B)
        self.status.pack(side="right")

        body = tk.Frame(self, bg=BG)
        body.pack(fill="both", expand=True, padx=18, pady=(0, 16))
        body.columnconfigure(1, weight=0, minsize=420)
        body.columnconfigure(2, weight=1)
        body.rowconfigure(0, weight=1)

        self._build_search(body)
        self._build_profile(body)
        self._build_dashboard(body)

    # ----- column 1: search -----
    def _build_search(self, body):
        col = tk.Frame(body, bg=PANEL, padx=12, pady=12, width=290)
        col.grid(row=0, column=0, sticky="ns", padx=(0, 12))
        col.pack_propagate(False)
        tk.Label(col, text="Search users", bg=PANEL, fg=INK, font=FONT_B, anchor="w").pack(fill="x")
        box = tk.Frame(col, bg=FIELD)
        box.pack(fill="x", pady=(8, 6))
        tk.Label(box, text="⌕", bg=FIELD, fg=MUTED, font=("Segoe UI", 13)).pack(side="left", padx=(8, 2))
        self.q = tk.StringVar()
        self.q_entry = tk.Entry(box, textvariable=self.q, bg=FIELD, fg=INK, insertbackground=INK,
                                relief="flat", font=FONT)
        self.q_entry.pack(side="left", fill="x", expand=True, ipady=7)
        self.q.trace_add("write", lambda *a: self._search())

        row = tk.Frame(col, bg=PANEL)
        row.pack(fill="x", pady=(0, 6))
        self._label(row, "Sort").pack(side="left")
        self.sort = tk.StringVar(value="Most followers")
        cb = ttk.Combobox(row, textvariable=self.sort, state="readonly", width=16, font=FONT,
                          values=["Most followers", "Fewest followers", "A to Z", "Most views"])
        cb.pack(side="left", padx=6)
        cb.bind("<<ComboboxSelected>>", lambda e: self._search())
        topics = ["All topics"] + sorted(TOPICS)
        self.topic = tk.StringVar(value="All topics")
        tc = ttk.Combobox(col, textvariable=self.topic, state="readonly", values=topics, font=FONT)
        tc.pack(fill="x", pady=(0, 6))
        tc.bind("<<ComboboxSelected>>", lambda e: self._search())

        self.res_count = self._label(col, "", font=FONT_S)
        self.res_count.pack(fill="x")
        outer, self.results = self._scroll_area(col)
        outer.pack(fill="both", expand=True, pady=(4, 0))
        self.result_rows = {}

    def _search(self):
        q, t = self.q.get().strip(), self.topic.get()
        hits = [u for u in self.users if u.matches(q) and (t == "All topics" or u.topic == t)]
        key = {"Most followers": lambda u: -u.followers, "Fewest followers": lambda u: u.followers,
               "A to Z": lambda u: u.name, "Most views": lambda u: -u.total_views}[self.sort.get()]
        hits.sort(key=key)
        for w in self.results.winfo_children():
            w.destroy()
        self.result_rows = {}
        self.res_count.config(text=f"{len(hits)} account{'s' if len(hits) != 1 else ''} found")
        if not hits:
            self._label(self.results, "No users match. Try a name or a topic\nlike 'food' or 'gaming'.",
                        justify="left").pack(fill="x", pady=12)
        for u in hits:
            self._result_row(u)

    def _result_row(self, u):
        bg = HOVER if u is self.user else PANEL
        r = tk.Frame(self.results, bg=bg, padx=6, pady=6, cursor="hand2")
        r.pack(fill="x")
        av = self._avatar(r, u, 38)
        av.pack(side="left")
        txt = tk.Frame(r, bg=bg)
        txt.pack(side="left", fill="x", expand=True, padx=8)
        name = tk.Label(txt, text=u.name + ("  ✔" if u.verified else ""), bg=bg, fg=INK, font=FONT_B, anchor="w")
        name.pack(fill="x")
        sub = tk.Label(txt, text=f"{u.display} · {fmt(u.followers)} followers", bg=bg, fg=MUTED,
                       font=FONT_S, anchor="w")
        sub.pack(fill="x")
        for w in (r, av, txt, name, sub):
            w.bind("<Button-1>", lambda e, u=u: self.select_user(u))
            w.bind("<Enter>", lambda e, r=r: self._paint_row(r, HOVER))
            w.bind("<Leave>", lambda e, r=r, u=u: self._paint_row(r, HOVER if u is self.user else PANEL))
        self.result_rows[u.name] = r

    def _paint_row(self, row, color):
        def paint(w):
            if not isinstance(w, tk.Canvas):
                w.configure(bg=color)
            else:
                w.configure(bg=color)
            for c in w.winfo_children():
                paint(c)
        paint(row)

    # ----- column 2: profile + farm settings -----
    def _build_profile(self, body):
        col = tk.Frame(body, bg=PANEL, padx=14, pady=12)
        col.grid(row=0, column=1, sticky="nsew", padx=(0, 12))
        self.prof_head = tk.Frame(col, bg=PANEL)
        self.prof_head.pack(fill="x")

        self._label(col, "Videos (click one to farm only that video)", font=FONT_S).pack(fill="x", pady=(10, 4))
        outer, self.vlist = self._scroll_area(col)
        outer.configure(height=150)
        outer.pack(fill="x")
        outer.pack_propagate(False)

        sep = tk.Frame(col, bg="#2c2c2c", height=1)
        sep.pack(fill="x", pady=10)
        tk.Label(col, text="Farm settings", bg=PANEL, fg=INK, font=FONT_B, anchor="w").pack(fill="x")
        self.target_lbl = self._label(col, "", fg=ACCENT2, font=FONT_B)
        self.target_lbl.pack(fill="x", pady=(2, 6))

        self._label(col, "Comment message").pack(fill="x")
        self.msg = tk.Text(col, width=36, height=2, bg=FIELD, fg=INK, insertbackground=INK, relief="flat", font=FONT,
                           wrap="word", padx=8, pady=6)
        self.msg.insert("1.0", "Love this video! Keep going")
        self.msg.pack(fill="x", pady=(4, 4))
        self.add_emoji = tk.BooleanVar(value=True)
        self._check(col, "Add a random emoji", self.add_emoji).pack(anchor="w")

        boxes = tk.Frame(col, bg=PANEL)
        boxes.pack(fill="x", pady=(6, 4))
        self.enabled = {}
        for i, k in enumerate(STATS):
            v = tk.BooleanVar(value=True)
            self.enabled[k] = v
            self._check(boxes, k.capitalize(), v).grid(row=0, column=i, sticky="w", padx=(0, 10))

        self.speed_lbl = self._label(col, "")
        self.speed_lbl.pack(fill="x", pady=(4, 0))
        self.speed = tk.DoubleVar(value=25)
        ttk.Scale(col, from_=1, to=250, variable=self.speed, command=lambda v: self._speed_text()).pack(fill="x")
        self._speed_text()

        row = tk.Frame(col, bg=PANEL)
        row.pack(fill="x", pady=(8, 0))
        self._label(row, "Auto-stop after").pack(side="left")
        self.limit = tk.StringVar(value="0")
        tk.Spinbox(row, from_=0, to=600, textvariable=self.limit, bg=FIELD, fg=INK, relief="flat",
                   buttonbackground=FIELD, insertbackground=INK, font=FONT, width=5).pack(side="left", padx=6, ipady=2)
        self._label(row, "min (0 = never)").pack(side="left")

        btns = tk.Frame(col, bg=PANEL)
        btns.pack(fill="x", pady=(12, 0))
        self.start_btn = self._button(btns, "▶ Start farming", self.toggle, ACCENT)
        self.start_btn.pack(side="left", fill="x", expand=True)
        self._button(btns, "■ Stop", self.stop).pack(side="left", padx=(8, 0))
        btns2 = tk.Frame(col, bg=PANEL)
        btns2.pack(fill="x", pady=(8, 0))
        self._button(btns2, "Reset this account", self.reset).pack(side="left", fill="x", expand=True)
        self._button(btns2, "Save log", self.save_log).pack(side="left", padx=(8, 0))
        self._label(col, "Shortcuts: Ctrl+F search · Space start/pause · Esc stop", font=FONT_S).pack(fill="x", pady=(10, 0))

    def _draw_profile(self):
        u = self.user
        for w in self.prof_head.winfo_children():
            w.destroy()
        top = tk.Frame(self.prof_head, bg=PANEL)
        top.pack(fill="x")
        self._avatar(top, u, 64).pack(side="left")
        t = tk.Frame(top, bg=PANEL)
        t.pack(side="left", fill="x", expand=True, padx=12)
        tk.Label(t, text="@" + u.name + ("  ✔" if u.verified else ""), bg=PANEL, fg=INK, font=FONT_NAME,
                 anchor="w").pack(fill="x")
        tk.Label(t, text=u.display, bg=PANEL, fg=MUTED, font=FONT, anchor="w").pack(fill="x")
        stats = tk.Frame(self.prof_head, bg=PANEL)
        stats.pack(fill="x", pady=(10, 2))
        self.prof_stats = {}
        for key, label in (("following", "Following"), ("followers", "Followers"), ("views", "Views")):
            f = tk.Frame(stats, bg=PANEL)
            f.pack(side="left", padx=(0, 22))
            v = tk.Label(f, text="", bg=PANEL, fg=INK, font=FONT_B, anchor="w")
            v.pack(anchor="w")
            tk.Label(f, text=label, bg=PANEL, fg=MUTED, font=FONT_S).pack(anchor="w")
            self.prof_stats[key] = v
        tk.Label(self.prof_head, text=u.bio, bg=PANEL, fg="#d0d0d0", font=FONT_S, anchor="w", justify="left",
                 wraplength=360).pack(fill="x", pady=(4, 0))
        self._draw_videos()
        self._update_profile_stats()

    def _draw_videos(self):
        for w in self.vlist.winfo_children():
            w.destroy()
        self.video_rows = []
        rows = [(None, "Whole account (spread over all videos)")] + [(v, v.caption) for v in self.user.videos]
        for v, cap in rows:
            sel = v is self.video
            bg = HOVER if sel else PANEL
            r = tk.Frame(self.vlist, bg=bg, padx=6, pady=5, cursor="hand2")
            r.pack(fill="x")
            dot = tk.Label(r, text="●" if sel else "○", bg=bg, fg=ACCENT if sel else MUTED, font=FONT)
            dot.pack(side="left")
            lbl = tk.Label(r, text=cap, bg=bg, fg=INK, font=FONT, anchor="w")
            lbl.pack(side="left", fill="x", expand=True, padx=6)
            cnt = tk.Label(r, text="" if v is None else "▷ " + fmt(v.counts["views"]), bg=bg, fg=MUTED, font=FONT_S)
            cnt.pack(side="right")
            for w in (r, dot, lbl, cnt):
                w.bind("<Button-1>", lambda e, v=v: self.select_video(v))
            self.video_rows.append((v, cnt))

    def _update_profile_stats(self):
        u = self.user
        self.prof_stats["following"].config(text=fmt(u.following))
        self.prof_stats["followers"].config(text=fmt(u.followers))
        self.prof_stats["views"].config(text=fmt(u.total_views))
        for v, cnt in self.video_rows:
            if v is not None:
                cnt.config(text="▷ " + fmt(v.counts["views"]))

    # ----- column 3: dashboard -----
    def _build_dashboard(self, body):
        col = tk.Frame(body, bg=BG)
        col.grid(row=0, column=2, sticky="nsew")
        col.columnconfigure(0, weight=1)
        col.rowconfigure(2, weight=1)

        cards = tk.Frame(col, bg=BG)
        cards.grid(row=0, column=0, sticky="ew")
        self.card_vals = {}
        for i, k in enumerate(STATS + ("time",)):
            cards.columnconfigure(i, weight=1)
            c = tk.Frame(cards, bg=PANEL, padx=12, pady=10)
            c.grid(row=0, column=i, sticky="ew", padx=(0 if i == 0 else 8, 0))
            tk.Label(c, text="Elapsed" if k == "time" else "+ " + k.capitalize(), bg=PANEL, fg=MUTED, font=FONT,
                     anchor="w").pack(fill="x")
            v = tk.Label(c, text="0", bg=PANEL, fg=ACCENT if k == "views" else INK, font=FONT_BIG, anchor="w")
            v.pack(fill="x")
            self.card_vals[k] = v

        chart_box = tk.Frame(col, bg=PANEL, padx=12, pady=10)
        chart_box.grid(row=1, column=0, sticky="ew", pady=10)
        self.chart_title = tk.Label(chart_box, text="", bg=PANEL, fg=INK, font=FONT_B, anchor="w")
        self.chart_title.pack(fill="x")
        self.chart = tk.Canvas(chart_box, height=170, bg=PANEL, highlightthickness=0)
        self.chart.pack(fill="x", pady=(6, 0))
        self.chart.bind("<Configure>", lambda e: self._draw_chart())

        log_box = tk.Frame(col, bg=PANEL, padx=12, pady=10)
        log_box.grid(row=2, column=0, sticky="nsew")
        tk.Label(log_box, text="Activity log", bg=PANEL, fg=INK, font=FONT_B, anchor="w").pack(fill="x")
        inner = tk.Frame(log_box, bg=PANEL)
        inner.pack(fill="both", expand=True, pady=(6, 0))
        self.log = tk.Text(inner, width=40, height=8, bg=BG, fg=INK, relief="flat", font=("Consolas", 10), wrap="none",
                           state="disabled", padx=8, pady=6)
        sb = ttk.Scrollbar(inner, orient="vertical", command=self.log.yview)
        self.log.configure(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        self.log.pack(side="left", fill="both", expand=True)
        for tag, color in (("views", MUTED), ("likes", ACCENT), ("comments", ACCENT2),
                           ("followers", GOLD), ("sys", "#7fd67f")):
            self.log.tag_configure(tag, foreground=color)

    # ---------- selection ----------
    def select_user(self, u):
        if u is self.user:
            return
        if self.running:
            self.toggle()  # pause before switching
        old = self.user
        self.user, self.video = u, None
        for x in (old, u):
            if x is not None and x.name in self.result_rows:
                self._paint_row(self.result_rows[x.name], HOVER if x is u else PANEL)
        self._draw_profile()
        self._target_text()
        self._refresh()

    def select_video(self, v):
        self.video = v
        self._draw_videos()
        self._update_profile_stats()
        self._target_text()
        self._draw_chart()

    def _target_text(self):
        what = "whole account" if self.video is None else f"video “{self.video.caption}”"
        self.target_lbl.config(text=f"Target: @{self.user.name} · {what}")
        self.chart_title.config(text=f"Views per second · @{self.user.name}")

    # ---------- helpers ----------
    def _speed_text(self):
        self.speed_lbl.config(text=f"Speed: {int(self.speed.get())} events / second")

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

    @staticmethod
    def _stamp():
        return time.strftime("%H:%M:%S")

    def _clock(self):
        total = self.elapsed + (time.time() - self.started_at if self.running else 0)
        m, s = divmod(int(total), 60)
        h, m = divmod(m, 60)
        return f"{h}:{m:02}:{s:02}" if h else f"{m}:{s:02}"

    def _space(self, e):
        if isinstance(e.widget, (tk.Entry, tk.Text, ttk.Combobox, tk.Spinbox)):
            return None
        self.toggle()
        return "break"

    # ---------- controls ----------
    def toggle(self):
        if self.running:
            self.running = False
            self.elapsed += time.time() - self.started_at
            self.start_btn.config(text="▶ Resume")
            self.status.config(text="● Paused", fg=GOLD)
            self._write(f"[{self._stamp()}] paused", "sys")
            return
        if not any(v.get() for v in self.enabled.values()):
            messagebox.showinfo("Nothing selected", "Tick at least one thing to simulate.")
            return
        self.running = True
        self.started_at = self.sec_mark = time.time()
        self.start_btn.config(text="❚❚ Pause")
        self.status.config(text="● Farming (simulated)", fg=ACCENT2)
        what = "the whole account" if self.video is None else f"“{self.video.caption}”"
        self._write(f"[{self._stamp()}] started simulated farming on @{self.user.name}, {what}", "sys")

    def stop(self):
        if self.running:
            self.elapsed += time.time() - self.started_at
        if self.running or self.elapsed:
            self._write(f"[{self._stamp()}] stopped after {self._clock()}", "sys")
        self.running = False
        self.elapsed = 0.0
        self.start_btn.config(text="▶ Start farming")
        self.status.config(text="● Stopped", fg=MUTED)
        self._refresh()

    def reset(self):
        u = self.user
        fresh = build_directory()[self.users.index(u)]
        fresh_i = self.users.index(u)
        self.users[fresh_i] = fresh
        self.user = None
        self.select_user(fresh)
        self._search()
        self._write(f"[{self._stamp()}] @{fresh.name} reset to its starting numbers", "sys")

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
    def _tick(self):
        if self.running:
            self._simulate()
        self.after(self.TICK_MS, self._tick)

    def _simulate(self):
        u = self.user
        rate = self.speed.get() * self.TICK_MS / 1000
        n = int(rate) + (1 if random.random() < rate % 1 else 0)
        for _ in range(n):
            v = self.video or random.choice(u.videos)
            who = random.choice(VIEWERS)
            roll = random.random()
            short = v.caption if len(v.caption) < 34 else v.caption[:32] + "…"
            if self.enabled["views"]:
                v.counts["views"] += 1
                u.gained["views"] += 1
                self.sec_views += 1
                if random.random() < 0.12:
                    self._write(f"[{self._stamp()}] {who} watched “{short}”", "views")
            if self.enabled["likes"] and roll < 0.30:
                v.counts["likes"] += 1
                u.gained["likes"] += 1
                if random.random() < 0.3:
                    self._write(f"[{self._stamp()}] {who} liked “{short}”", "likes")
            if self.enabled["comments"] and roll < 0.04:
                v.counts["comments"] += 1
                u.gained["comments"] += 1
                self._write(f"[{self._stamp()}] {who} commented: {self._message()}", "comments")
            if self.enabled["followers"] and roll < 0.01:
                u.followers += 1
                u.gained["followers"] += 1
                self._write(f"[{self._stamp()}] {who} followed @{u.name}", "followers")

        now = time.time()
        if now - self.sec_mark >= 1:
            u.history.append(self.sec_views)
            del u.history[:-120]
            self.sec_views = 0
            self.sec_mark = now
            self._draw_chart()
            self._update_profile_stats()

        try:
            limit = float(self.limit.get() or 0)
        except ValueError:
            limit = 0
        if limit > 0 and self.elapsed + (now - self.started_at) >= limit * 60:
            self._write(f"[{self._stamp()}] time limit reached", "sys")
            self.stop()
            return
        self._refresh(chart=False)

    # ---------- drawing ----------
    def _refresh(self, chart=True):
        g = self.user.gained
        for k in STATS:
            self.card_vals[k].config(text=fmt(g[k]))
        self.card_vals["time"].config(text=self._clock())
        if chart:
            self._draw_chart()
            self._update_profile_stats()

    def _draw_chart(self):
        c = self.chart
        c.delete("all")
        w, h = c.winfo_width(), c.winfo_height()
        if w < 20 or self.user is None:
            return
        data = self.user.history
        top = max(data + [10])
        for i in range(4):
            y = 8 + (h - 24) * i / 3
            c.create_line(36, y, w, y, fill="#2c2c2c")
            c.create_text(30, y, text=str(round(top * (3 - i) / 3)), fill=MUTED, anchor="e", font=FONT_S)
        if len(data) < 2:
            c.create_text(w / 2, h / 2, text="Press Start farming to see views per second", fill=MUTED, font=FONT)
            return
        span = max(len(data) - 1, 1)
        pts = []
        for i, v in enumerate(data):
            pts += [36 + (w - 40) * i / span, 8 + (h - 24) * (1 - v / top)]
        c.create_polygon([36, h - 16] + pts + [pts[-2], h - 16], fill="#3a1520", outline="")
        c.create_line(pts, fill=ACCENT, width=2, smooth=True)
        c.create_text(w - 4, h - 4, text=f"last {len(data)}s", fill=MUTED, anchor="se", font=FONT_S)


if __name__ == "__main__":
    App().mainloop()
