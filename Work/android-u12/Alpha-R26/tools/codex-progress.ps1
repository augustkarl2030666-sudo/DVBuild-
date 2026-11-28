# Nur Lesen: gibt den aktuell belegten Status aus.
$ErrorActionPreference='Stop'
$root=Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location -LiteralPath $root
python .\tools\codex_gate_check.py
