"""Startzentrale ohne Field-Lab-Start und ohne Netzwerk."""
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / "Trainer"))
os.environ.setdefault("TK_SILENCE_DEPRECATION", "1")

import tkinter as tk
from tkinter import messagebox

import launcher
from trainer.gui import TrainerApp


REQUIRED = [
    "HTML-Anleitung öffnen",
    "Trainer öffnen",
    "Field Lab starten",
    "Beispielfoto öffnen",
    "Arbeitsdaten öffnen",
    "Alle Originaldateien prüfen",
    "Originale öffnen",
    "Prüfbericht öffnen",
    "Android-Werkzeugliste öffnen",
]
TRAINER_TABS = [
    "Scheibe & Kalibrierung",
    "Match-Simulation",
    "Ziel-Training",
    "Trainingsdatensätze",
    "Offline-Cache",
]


def _texts(widget):
    found = []
    for child in widget.winfo_children():
        if child.winfo_class() in ("TButton", "Button"):
            found.append(str(child.cget("text")))
        found.extend(_texts(child))
    return found


def _find(widget, klass):
    if widget.winfo_class() == klass:
        return widget
    for child in widget.winfo_children():
        found = _find(child, klass)
        if found is not None:
            return found
    return None


def _first_button(widget):
    for child in widget.winfo_children():
        if child.winfo_class() in ("TButton", "Button"):
            return child
        found = _first_button(child)
        if found is not None:
            return found
    return None


def test_control_center_menus_scale_and_errors():
    app = launcher.Center()
    try:
        app.withdraw()
        app.update_idletasks()
        labels = _texts(app)
        missing = [name for name in REQUIRED if name not in labels]
        assert not missing, missing
        button = _first_button(app)
        heights = []
        for percent in (100, 125, 150):
            launcher.apply_ui_scale(app, percent)
            assert button.winfo_reqheight() > 0
            assert button.cget("text")
            heights.append(button.winfo_reqheight())
        assert heights[0] < heights[1] < heights[2]
        with __import__("pytest").raises(ValueError):
            launcher.apply_ui_scale(app, 90)
        launched = []
        os.startfile = lambda path: launched.append(path)
        messagebox.askyesno = lambda *args, **kwargs: False
        app.fieldlab()
        assert launched == []
        errors = []
        messagebox.showerror = lambda title, msg, parent=None: errors.append(str(msg))
        app.safe(lambda: launcher.start(ROOT / "kein-dokument-xyz.txt"))
        assert errors and "kein-dokument-xyz.txt" in errors[0]
        notebook = _find(app, "TNotebook")
        tabs = [notebook.tab(index, "text") for index in notebook.tabs()]
        assert set(tabs) >= {"Start", "Videos & Android", "Nachweise & Quellen"}
    finally:
        app.destroy()


def test_trainer_tabs_open_offline():
    trainer = TrainerApp()
    try:
        trainer.withdraw()
        trainer.update_idletasks()
        titles = [trainer.notebook.tab(index, "text") for index in trainer.notebook.tabs()]
        assert titles == TRAINER_TABS
        assert trainer.winfo_exists()
    finally:
        trainer.destroy()
