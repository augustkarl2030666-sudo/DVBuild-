"""Trainer-GUI (Tkinter): Kalibrierung, Simulation, Training, Datensätze, Cache.

Läuft offline; keine Netzwerkfunktionen.
"""
from __future__ import annotations

import io
import json
import math
import random
import tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox, ttk

from PIL import Image, ImageTk

from .board import BoardModel, Calibration
from .cache import OfflineCache
from .dataset import export_zip, generate_dataset, verify_zip
from .detector import detect_board, predict_point
from .background import make_background_transparent
from .replay import evaluate_zip
from .render import draw_hit, render_board
from .scoring import GAME_MODES
from .simulation import PlayerProfile, heatmap, simulate_match

APP_TITLE = "DartVision NEO Trainer"
CACHE_DIR_NAME = ".dartvision-trainer-cache"
UI_SCALES = (100, 125, 150)


def apply_ui_scale(root: tk.Tk, percent: int) -> None:
    """Setzt 100/125/150 Prozent über Tk-Skalierung und die ttk-Schrift."""
    if percent not in UI_SCALES:
        raise ValueError("Skalierung muss 100, 125 oder 150 sein")
    root.tk.call("tk", "scaling", percent / 100)
    size = max(8, round(11 * percent / 100))
    style = ttk.Style(root)
    font = ("Segoe UI", size)
    style.configure(".", font=font)
    style.configure("TButton", font=font)
    style.configure("TLabel", font=font)
    style.configure("TLabelframe.Label", font=font)
    root.update_idletasks()


class TrainerApp(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title(APP_TITLE)
        self.geometry("1180x780")
        self.board = BoardModel()
        self.board_image: Image.Image | None = None
        self.calib: Calibration | None = None
        self.photo_ref = {}
        self.display_scales = {}
        self.calib_ready = False
        self.orientation_set = False
        self.image_sha = None
        self.cache = OfflineCache(Path.home() / CACHE_DIR_NAME)
        self.match_darts: list = []
        self.last_result = None

        self.notebook = ttk.Notebook(self)
        self.notebook.pack(fill="both", expand=True)
        scale_bar = ttk.Frame(self)
        scale_bar.pack(fill="x", padx=8, pady=(0, 6))
        ttk.Label(scale_bar, text="Darstellung").pack(side="left")
        self.scale_choice = ttk.Combobox(scale_bar, width=6, state="readonly", values=[str(v) for v in UI_SCALES])
        self.scale_choice.set("100")
        self.scale_choice.pack(side="left", padx=6)
        self.scale_choice.bind("<<ComboboxSelected>>", lambda _event: apply_ui_scale(self, int(self.scale_choice.get())))
        apply_ui_scale(self, 100)
        self.tab_calib = ttk.Frame(self.notebook)
        self.tab_sim = ttk.Frame(self.notebook)
        self.tab_train = ttk.Frame(self.notebook)
        self.tab_data = ttk.Frame(self.notebook)
        self.tab_cache = ttk.Frame(self.notebook)
        for tab, title in ((self.tab_calib, "Scheibe & Kalibrierung"),
                           (self.tab_sim, "Match-Simulation"),
                           (self.tab_train, "Ziel-Training"),
                           (self.tab_data, "Trainingsdatensätze"),
                           (self.tab_cache, "Offline-Cache")):
            self.notebook.add(tab, text=title)
        self._build_calib()
        self._build_sim()
        self._build_train()
        self._build_data()
        self._build_cache()

    # ---------- Kalibrierung ----------
    def _build_calib(self):
        bar = ttk.Frame(self.tab_calib)
        bar.pack(fill="x", padx=6, pady=4)
        ttk.Button(bar, text="Foto laden…", command=self.load_image).pack(side="left")
        ttk.Button(bar, text="Automatisch erkennen", command=self.auto_detect).pack(side="left", padx=4)
        ttk.Button(bar, text="Hintergrund transparent", command=self.make_transparent).pack(side="left", padx=4)
        ttk.Button(bar, text="Kalibrierung im Cache sichern", command=self.save_calibration).pack(side="left", padx=4)
        ttk.Label(bar, text="Links=Mitte · Rechts=Doppel außen · Shift+Links=20").pack(side="right")

        self.calib_canvas = tk.Canvas(self.tab_calib, bg="#101014", highlightthickness=0)
        self.calib_canvas.pack(fill="both", expand=True, padx=6, pady=4)
        self.calib_canvas.bind("<Button-1>", self._click_center)
        self.calib_canvas.bind("<Button-3>", self._click_radius)
        self.calib_canvas.bind("<Shift-Button-1>", self._click_orientation)
        self.calib_canvas.bind("<Configure>", lambda e: self._redraw_calib())
        self.calib_status = ttk.Label(self.tab_calib, text="Kein Bild geladen.")
        self.calib_status.pack(fill="x", padx=6, pady=2)

    def load_image(self):
        path = filedialog.askopenfilename(filetypes=[
            ("Bilder", "*.png *.jpg *.jpeg *.webp *.bmp"), ("Alle Dateien", "*.*")])
        if not path:
            return
        self.board_image = Image.open(path).convert("RGBA")
        self.image_sha = self.cache.put_file("board-image", Path(path)).sha256
        self.calib = None
        self.calib_ready = self.orientation_set = False
        self._redraw_calib()
        self.calib_status.config(text=f"Geladen: {path} (SHA im Offline-Cache gesichert)")

    def auto_detect(self):
        if self.board_image is None:
            messagebox.showinfo(APP_TITLE, "Zuerst ein Foto laden.")
            return
        det = detect_board(self.board_image.convert("RGB"))
        if det is None:
            messagebox.showwarning(APP_TITLE, "Keine Scheibe erkannt. Bitte Mitte und Doppelring von Hand setzen.")
            return
        self.calib = det.to_calibration()
        self.calib_ready = self.orientation_set = False
        self._redraw_calib()
        self.calib_status.config(
            text=f"Erkannt: Mitte={tuple(round(v, 1) for v in det.center)} r={det.radius_px:.0f}px "
                 f"Konfidenz={det.confidence:.2f} [{det.source}] — Doppelring und 20 manuell bestätigen!")

    def make_transparent(self):
        if self.board_image is None:
            messagebox.showinfo(APP_TITLE, "Zuerst ein Foto laden.")
            return
        self.board_image = make_background_transparent(self.board_image)
        buf = io.BytesIO()
        self.board_image.save(buf, "PNG")
        self.image_sha = self.cache.put_bytes("board-alpha", buf.getvalue(), "board-alpha.png").sha256
        self._redraw_calib()

    def save_calibration(self):
        if not self.calib_ready or not self.orientation_set:
            messagebox.showinfo(APP_TITLE, "Mitte, Doppelring und Richtung der 20 zuerst manuell bestätigen.")
            return
        payload = json.dumps({
            "format": "dartvision-trainer-calibration/1",
            "center_x": self.calib.center_x, "center_y": self.calib.center_y,
            "scale": self.calib.scale, "rotation_deg": self.calib.rotation_deg,
            "source_sha256": self.image_sha,
        }, indent=2, sort_keys=True).encode("utf-8")
        entry = self.cache.put_bytes("calibration", payload, "calibration.json")
        self.calib_status.config(text=f"Kalibrierung gesichert: SHA {entry.sha256[:16]}…")

    def _canvas_point(self, canvas, event):
        sx, sy, w, h = self.display_scales.get(canvas, (1, 1, 0, 0))
        if not (0 <= event.x < w and 0 <= event.y < h):
            return None
        return event.x / sx, event.y / sy

    def _click_center(self, event):
        point = self._canvas_point(self.calib_canvas, event)
        if self.board_image is None or point is None:
            return
        self.calib = Calibration(*point, self.calib.scale if self.calib else 1.0)
        self.calib_ready = self.orientation_set = False
        self._redraw_calib()
        self.calib_status.config(text="Mitte gesetzt. Rechtsklick auf äußeren Doppelring.")

    def _click_radius(self, event):
        point = self._canvas_point(self.calib_canvas, event)
        if self.calib is None or point is None:
            return
        r = math.hypot(point[0] - self.calib.center_x, point[1] - self.calib.center_y)
        if r < 5:
            return
        self.calib = Calibration(*self.calib.center, r / self.board.r_double_out, self.calib.rotation_deg)
        self.calib_ready = True
        self._redraw_calib()
        self.calib_status.config(text="Radius gesetzt. Shift+Linksklick auf Mitte des Sektors 20.")

    def _click_orientation(self, event):
        point = self._canvas_point(self.calib_canvas, event)
        if self.calib is None or point is None:
            return "break"
        dx, dy = point[0] - self.calib.center_x, point[1] - self.calib.center_y
        if math.hypot(dx, dy) < 5:
            return "break"
        self.calib = Calibration(*self.calib.center, self.calib.scale, math.degrees(math.atan2(dx, -dy)))
        self.orientation_set = True
        self._redraw_calib()
        self.calib_status.config(text=f"20-Richtung: {self.calib.rotation_deg:.1f}° — Ringlinien prüfen, dann speichern.")
        return "break"

    def _display_image(self, img: Image.Image, canvas: tk.Canvas):
        cw = canvas.winfo_width()
        ch = canvas.winfo_height()
        if cw < 2 or ch < 2:
            cw, ch = 600, 600
        copy = img.copy()
        copy.thumbnail((cw, ch))
        self.display_scales[canvas] = (copy.width / img.width, copy.height / img.height, copy.width, copy.height)
        return copy

    def _redraw_calib(self):
        canvas = self.calib_canvas
        canvas.delete("all")
        if self.board_image is None:
            return
        disp = self._display_image(self.board_image, canvas)
        self.photo_ref[canvas] = ImageTk.PhotoImage(disp)
        canvas.create_image(0, 0, image=self.photo_ref[canvas], anchor="nw")
        if self.calib:
            sx, sy, _, _ = self.display_scales[canvas]
            cx, cy = self.calib.center_x * sx, self.calib.center_y * sy
            for r_mm, color in ((self.board.r_double_out, "#40c0ff"),
                                (self.board.r_triple_out, "#40ffb0"),
                                (self.board.r_bull_outer, "#ffcf40")):
                rx, ry = r_mm * self.calib.scale * sx, r_mm * self.calib.scale * sy
                canvas.create_oval(cx - rx, cy - ry, cx + rx, cy + ry, outline=color)
            canvas.create_line(cx - 8, cy, cx + 8, cy, fill="white")
            canvas.create_line(cx, cy - 8, cx, cy + 8, fill="white")
            x, y = self.calib.to_image_px(0, -self.board.r_double_out)
            canvas.create_line(cx, cy, x*sx, y*sy, fill="#ffcf40", width=2)

    # ---------- Simulation ----------
    def _build_sim(self):
        bar = ttk.Frame(self.tab_sim)
        bar.pack(fill="x", padx=6, pady=4)
        ttk.Label(bar, text="Modus:").pack(side="left")
        self.sim_mode = tk.StringVar(value=GAME_MODES[0])
        ttk.Combobox(bar, textvariable=self.sim_mode, values=list(GAME_MODES),
                     state="readonly", width=16).pack(side="left", padx=4)
        ttk.Label(bar, text="Spieler (Name:Streuungmm, Komma):").pack(side="left", padx=4)
        self.sim_players = tk.StringVar(value="Alice:16,Bob:24")
        ttk.Entry(bar, textvariable=self.sim_players, width=26).pack(side="left")
        ttk.Button(bar, text="Partie simulieren", command=self.run_match).pack(side="left", padx=6)
        ttk.Button(bar, text="Heatmap", command=self.show_heatmap).pack(side="left")
        ttk.Button(bar, text="PNG exportieren…", command=self.export_match_png).pack(side="left", padx=4)

        body = ttk.Frame(self.tab_sim)
        body.pack(fill="both", expand=True)
        self.sim_canvas = tk.Canvas(body, bg="#101014", highlightthickness=0)
        self.sim_canvas.pack(side="left", fill="both", expand=True, padx=6, pady=4)
        self.sim_log = tk.Text(body, width=46, state="disabled")
        self.sim_log.pack(side="right", fill="both", expand=True, padx=6, pady=4)

    def _profiles(self) -> list[PlayerProfile]:
        profiles = []
        for part in self.sim_players.get().split(","):
            part = part.strip()
            if not part:
                continue
            name, _, sig = part.partition(":")
            try:
                sigma = float(sig) if sig else 18.0
            except ValueError:
                sigma = 18.0
            profiles.append(PlayerProfile(name.strip() or "Spieler", sigma_mm=max(1.0, sigma)))
        return profiles or [PlayerProfile("Spieler")]

    def run_match(self):
        profiles = self._profiles()
        if len(profiles)>8 or len({p.name for p in profiles}) != len(profiles) or not all(math.isfinite(p.sigma_mm) and p.sigma_mm <= 500 for p in profiles):
            messagebox.showerror(APP_TITLE, "1–8 eindeutige Spielernamen; Streuung 1–500 mm.")
            return
        if self.board_image is not None and not (self.calib_ready and self.orientation_set):
            messagebox.showwarning(APP_TITLE, "Foto nicht vollständig kalibriert. Die synthetische Scheibe wird verwendet.")
        seed = random.randrange(1 << 30)
        self.last_result = simulate_match(self.sim_mode.get(), profiles, self.board, seed=seed)
        self.match_darts = self.last_result.darts
        self._redraw_match()
        log = self.sim_log
        log.configure(state="normal")
        log.delete("1.0", "end")
        log.insert("end", f"Modus: {self.last_result.mode}  Züge: {self.last_result.turns}  Seed: {seed}\n")
        log.insert("end", f"Sieger: {self.last_result.winner or '— (Abbruch)'}\n\n")
        for name, st in self.last_result.stats.items():
            log.insert("end", f"{name}: {st['punkte']} Punkte, 3-Dart-Ø {st['three_dart_avg']}, "
                              f"First-9 {st['first9_avg']}, Darts {st['darts']}\n")
        log.insert("end", "\nLetzte 12 Treffer:\n")
        for d in self.match_darts[-12:]:
            ring, value = d.throw.ring, d.throw.value
            label = self.board.ring_label(ring, value)
            log.insert("end", f"  {d.player}: {label} ({value} Punkte)\n")
        log.configure(state="disabled")

    def _redraw_match(self):
        canvas = self.sim_canvas
        canvas.delete("all")
        img = self._match_image()
        if img is None:
            return
        disp = self._display_image(img, canvas)
        self.photo_ref[canvas] = ImageTk.PhotoImage(disp)
        canvas.create_image(0, 0, image=self.photo_ref[canvas], anchor="nw")

    def _match_image(self):
        if self.board_image is not None and self.calib_ready and self.orientation_set:
            img = self.board_image.copy()
            calib = self.calib
        else:
            img = render_board(self.board, size=760)
            calib = Calibration(img.width / 2, img.height / 2,
                                (img.width / 2 * 0.84) / self.board.r_board_edge)
        if not self.match_darts:
            return img
        for i, d in enumerate(self.match_darts):
            label = self.board.ring_label(d.throw.ring, d.throw.value)
            img = draw_hit(img, calib, *d.mm, label=label if i >= len(self.match_darts) - 3 else None)
        return img

    def show_heatmap(self):
        if not self.match_darts:
            messagebox.showinfo(APP_TITLE, "Erst eine Partie simulieren.")
            return
        calib = Calibration(240, 240, (240 * 0.84) / self.board.r_board_edge)
        hm = heatmap(self.match_darts, self.board, calib, size=480)
        top = tk.Toplevel(self)
        top.title("Treffer-Heatmap")
        self._hm_ref = ImageTk.PhotoImage(hm)
        tk.Label(top, image=self._hm_ref, bg="#101014").pack()

    def export_match_png(self):
        img = self._match_image()
        if img is None:
            return
        path = filedialog.asksaveasfilename(defaultextension=".png",
                                            filetypes=[("PNG", "*.png")])
        if path:
            img.convert("RGB").save(path)
            self.cache.put_file("board-image", Path(path), name=Path(path).name)

    # ---------- Ziel-Training ----------
    def _build_train(self):
        bar = ttk.Frame(self.tab_train)
        bar.pack(fill="x", padx=6, pady=4)
        ttk.Button(bar, text="Neues Ziel", command=self.new_target).pack(side="left")
        
        self.train_status = ttk.Label(bar, text="Ziel: —  Treffer: 0/0")
        self.train_status.pack(side="left", padx=12)

        self.train_canvas = tk.Canvas(self.tab_train, bg="#101014", highlightthickness=0)
        self.train_canvas.pack(fill="both", expand=True, padx=6, pady=4)
        self.train_canvas.bind("<Button-1>", self.train_click)
        self.train_canvas.bind("<Configure>", lambda e: self._draw_train() if getattr(self,"train_target",None) else None)
        self.train_target = None
        self.train_hits: list[bool] = []
        self.train_errors: list[float] = []
        self.new_target()

    def new_target(self):
        rng = random.Random()
        sector = rng.choice(self.board.sectors)
        ring = rng.choice(("T", "D", "1", "B"))
        if ring == "B":
            self.train_target = ("B", 50 if rng.random() < 0.4 else 25)
        else:
            mult = {"T": 3, "D": 2, "1": 1}[ring]
            self.train_target = (ring, sector * mult)
        self._draw_train()
        self.train_status.config(text=f"Ziel: {self.board.ring_label(*self.train_target)} | Treffer: {sum(self.train_hits)}/{len(self.train_hits)}")

    def train_click(self, event):
        if self.train_target is None:
            return
        point = self._canvas_point(self.train_canvas, event)
        if point is None:
            return
        img_calib = self._train_calib()
        mm = img_calib.to_board_mm(*point)
        ring, value = self.board.score_at(*mm)
        label = self.board.ring_label(ring, value)
        wanted = "BULL" if self.train_target == ("B", 50) else \
                 "25" if self.train_target == ("B", 25) else f"{self.train_target[0]}{self.train_target[1] // {'T': 3, 'D': 2, '1': 1}[self.train_target[0]]}"
        hit = (ring, value) == self.train_target
        dist = 0.0 if hit else abs(value - self.train_target[1])
        self.train_hits.append(hit)
        self.train_errors.append(dist)
        self.new_target()
        self.train_status.config(
            text=f"Ziel: {wanted} → {label} {'✔' if hit else '✘'}  "
                 f"Ø Abweichung {sum(self.train_errors)/len(self.train_errors):.1f}  Treffer: "
                 f"{sum(self.train_hits)}/{len(self.train_hits)} | Neues Ziel: {self.board.ring_label(*self.train_target)}")

    def _train_calib(self):
        w = 720
        return Calibration(w / 2, w / 2, (w / 2 * 0.84) / self.board.r_board_edge)

    def _draw_train(self):
        canvas = self.train_canvas
        canvas.delete("all")
        img = render_board(self.board, size=720)
        calib = Calibration(img.width / 2, img.height / 2,
                            (img.width / 2 * 0.84) / self.board.r_board_edge)
        ring, value = self.train_target
        if ring == "B":
            mm = (0.0, 0.0) if value == 50 else (0.0, -11.0)
        else:
            sector = value // {"T": 3, "D": 2, "1": 1}[ring]
            idx = self.board.sectors.index(sector)
            import math
            angle = math.radians(idx * 18)
            r = {"T": (self.board.r_triple_in + self.board.r_triple_out) / 2,
                 "D": (self.board.r_double_in + self.board.r_double_out) / 2,
                 "1": (self.board.r_bull_outer + self.board.r_triple_in) / 2}[ring]
            mm = (r * math.sin(angle), -r * math.cos(angle))
        img = draw_hit(img, calib, *mm, color=(80, 160, 255, 220), radius_mm=11, label="ZIEL")
        disp = self._display_image(img, canvas)
        self.photo_ref[canvas] = ImageTk.PhotoImage(disp)
        canvas.create_image(0, 0, image=self.photo_ref[canvas], anchor="nw")

    # ---------- Datensätze ----------
    def _build_data(self):
        bar = ttk.Frame(self.tab_data)
        bar.pack(fill="x", padx=6, pady=4)
        ttk.Label(bar, text="Frames:").pack(side="left")
        self.data_frames = tk.IntVar(value=20)
        ttk.Spinbox(bar, from_=1, to=500, textvariable=self.data_frames, width=6).pack(side="left", padx=2)
        ttk.Label(bar, text="Darts/Frame:").pack(side="left")
        self.data_darts = tk.IntVar(value=3)
        ttk.Spinbox(bar, from_=1, to=9, textvariable=self.data_darts, width=4).pack(side="left", padx=2)
        ttk.Label(bar, text="Perspektiv %:").pack(side="left")
        self.data_perspective = tk.DoubleVar(value=0.0)
        ttk.Spinbox(bar, from_=0.0, to=20.0, increment=1.0,
                    textvariable=self.data_perspective, width=5).pack(side="left", padx=2)
        ttk.Button(bar, text="Datensatz erzeugen & exportieren…", command=self.generate_data).pack(side="left", padx=6)
        ttk.Button(bar, text="Detector auf ZIP auswerten…", command=self.evaluate_data).pack(side="left")

        self.data_log = tk.Text(self.tab_data, state="disabled")
        self.data_log.pack(fill="both", expand=True, padx=6, pady=4)

    def _source_board(self):
        if self.board_image is not None and self.calib_ready and self.orientation_set:
            return self.board_image, self.calib
        img = render_board(self.board, size=800)
        return img, Calibration(img.width / 2, img.height / 2,
                                (img.width / 2 * 0.84) / self.board.r_board_edge)

    def generate_data(self):
        if self.board_image is not None and not (self.calib_ready and self.orientation_set):
            messagebox.showwarning(APP_TITLE, "Foto nicht vollständig kalibriert. Die synthetische Scheibe wird verwendet.")
        try:
            frames, darts, persp = int(self.data_frames.get()), int(self.data_darts.get()), float(self.data_perspective.get())
            if not (1 <= frames <= 500 and 1 <= darts <= 9 and 0 <= persp <= 20):
                raise ValueError()
        except (ValueError, tk.TclError):
            messagebox.showerror(APP_TITLE, "Frames 1–500, Darts 1–9, Perspektive 0–20 %.")
            return
        img, calib = self._source_board()
        entries = generate_dataset(img, calib, self.board,
                                   n_frames=frames, darts_per_frame=darts,
                                   perspective_frac=persp / 100.0)
        path = filedialog.asksaveasfilename(defaultextension=".zip",
                                            initialfile="trainingsdaten.zip",
                                            filetypes=[("ZIP", "*.zip")])
        if not path:
            return
        export_zip(entries, path)
        check = verify_zip(path)
        self.cache.put_file("dataset", Path(path))
        self._log(f"Datensatz exportiert: {path}\nVerifiziert: {check['ok']}/{check['total']} Frames OK, "
                  f"{check['bad']} Fehler — im Offline-Cache gesichert (SHA-gebunden).\n")

    def evaluate_data(self):
        path = filedialog.askopenfilename(filetypes=[("ZIP", "*.zip")])
        if not path:
            return

        def predictor(png_bytes, label):
            return predict_point(png_bytes, label, self.board,
                                 use_homography=label.get("homography") is not None)

        check = verify_zip(path)
        if check["bad"] or not check["total"]:
            messagebox.showerror(APP_TITLE, "Datensatz ungültig oder leer; Auswertung abgebrochen.")
            return
        report = evaluate_zip(path, predictor)
        self._log(f"Geometrieprüfung mit bekannten Sollpunkten / Label-Homographie (keine Dartspitzenerkennung): {path}\n{report.summary()}\nJe Ring: "
                  + json.dumps(report.per_ring, ensure_ascii=False) + "\n\n")

    def _log(self, text: str):
        box = self.data_log
        box.configure(state="normal")
        box.insert("end", text)
        box.see("end")
        box.configure(state="disabled")

    # ---------- Cache ----------
    def _build_cache(self):
        bar = ttk.Frame(self.tab_cache)
        bar.pack(fill="x", padx=6, pady=4)
        ttk.Button(bar, text="Aktualisieren", command=self.refresh_cache).pack(side="left")
        ttk.Button(bar, text="Integrität prüfen", command=self.verify_cache).pack(side="left", padx=4)
        ttk.Button(bar, text="Alles leeren", command=self.clear_cache).pack(side="left")

        cols = ("kind", "name", "sha256", "created")
        self.cache_tree = ttk.Treeview(self.tab_cache, columns=cols, show="headings", height=18)
        for col, title, width in (("kind", "Art", 110), ("name", "Name", 260),
                                  ("sha256", "SHA-256", 320), ("created", "Zeitpunkt", 200)):
            self.cache_tree.heading(col, text=title)
            self.cache_tree.column(col, width=width, anchor="w")
        self.cache_tree.pack(fill="both", expand=True, padx=6, pady=4)
        self.refresh_cache()

    def refresh_cache(self):
        self.cache_tree.delete(*self.cache_tree.get_children())
        for e in self.cache.entries():
            self.cache_tree.insert("", "end", values=(e["kind"], e["name"],
                                                      e["sha256"][:32] + "…", e["created_at"]))

    def verify_cache(self):
        result = self.cache.verify()
        messagebox.showinfo(APP_TITLE, f"Integrität: {result['ok']} OK, {result['bad']} fehlerhaft, "
                                       f"{result['missing']} fehlt.")

    def clear_cache(self):
        if messagebox.askyesno(APP_TITLE, "Wirklich alle Cache-Einträge löschen?"):
            removed = self.cache.clear()
            self.refresh_cache()
            messagebox.showinfo(APP_TITLE, f"{removed} Einträge entfernt.")


def main():
    app = TrainerApp()
    app.mainloop()
