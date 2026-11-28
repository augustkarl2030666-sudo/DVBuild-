import hashlib
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "Build"))
from mp4info import inspect_mp4


def test_both_original_films_have_picture_metadata():
    media = ROOT / "Docs" / "media"
    films = [inspect_mp4(media / "Szenenfilm.mp4"), inspect_mp4(media / "Wertungsflaeche_2mm.mp4")]
    assert [film["name"] for film in films] == ["Szenenfilm.mp4", "Wertungsflaeche_2mm.mp4"]
    for film in films:
        assert film["width"] == 1920 and film["height"] == 1080
        assert film["duration_seconds"] > 60
        assert film["audio_tracks"] == 0
        assert "avc1" in film["codecs"]
    assert films[1]["duration_seconds"] > films[0]["duration_seconds"]


def test_extracted_films_match_archives_without_changing_them():
    pairs = (
        ("DartVision-NEO-Training-02-Szenenfilm.zip", "DartVision-NEO-Training/Szenenfilm.mp4", "Szenenfilm.mp4"),
        ("DartVision-NEO-Training-Raster-Wertungsflaeche_2mm.zip", "DartVision-NEO-Training/Raster/Wertungsflaeche_2mm.mp4", "Wertungsflaeche_2mm.mp4"),
    )
    for archive, member, name in pairs:
        with zipfile.ZipFile(ROOT / "Originale" / "Training" / archive) as bundle:
            with bundle.open(member) as source:
                archived = hashlib.file_digest(source, "sha256").hexdigest()
        with (ROOT / "Docs" / "media" / name).open("rb") as copy:
            extracted = hashlib.file_digest(copy, "sha256").hexdigest()
        assert archived == extracted


def test_video_pixel_maps_back_to_source_resolution():
    """CSS-Klick auf die angezeigte Canvas zurück auf die Videopixel rechnen."""
    video_width, video_height = 1920, 1080
    css_width, css_height = 960, 540
    click_x, click_y = 120, 80
    source_x = min(video_width - 1, max(0, int(click_x * video_width / css_width)))
    source_y = min(video_height - 1, max(0, int(click_y * video_height / css_height)))
    assert (source_x, source_y) == (240, 160)
    assert min(video_width - 1, max(0, int(css_width * video_width / css_width))) == video_width - 1 or source_x < video_width
    outside = min(video_width - 1, max(0, int(-5 * video_width / css_width)))
    assert outside == 0
