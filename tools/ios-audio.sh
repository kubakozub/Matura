#!/usr/bin/env bash
# Konwersja nagran wymowy dla iOS: assets/audio/*.ogg (Opus) -> iosApp/Generated/audio/*.m4a (AAC).
#
# DLACZEGO. AVAudioPlayer na iOS nie odtwarza kontenera Ogg. AAC w .m4a odtwarza kazdy iPhone
# sprzetowo. Parametry dobrane do materialu (audyt 2026-11-20, perf-build/audio-trial-results.txt):
# 99,99% energii nagran lezy ponizej 11,7 kHz, wiec probkowanie 24 kHz niczego nie obcina,
# a 32 kbit/s AAC-LC mono dla mowy daje paczke wielkosci obecnej (~7 MB).
#
# Uzycie:
#   tools/ios-audio.sh                 # konwersja (wymaga ffmpeg: brew install ffmpeg)
#   tools/ios-audio.sh --jesli-mozna   # z fazy budowania Xcode: bez ffmpeg tylko przygotowuje katalog
#
# Konwersja jest przyrostowa (pomija pliki nowsze od zrodla), wiec kolejne buildy trwaja chwile.
# Gdy nagrania brak, aplikacja czyta slowo syntezatorem mowy — brak konwersji nie psuje builda.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/app/src/androidMain/assets/audio"
OUT="$ROOT/iosApp/Generated/audio"
TRYB="${1:-}"

mkdir -p "$OUT"
cp "$SRC/index.json" "$OUT/index.json"

# Xcode uruchamia skrypty z ubogim PATH — Homebrew na Apple Silicon i Intelu.
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"

if ! command -v ffmpeg >/dev/null 2>&1; then
    if [ "$TRYB" = "--jesli-mozna" ]; then
        echo "warning: brak ffmpeg — nagrania wymowy nie zostana dolaczone (brew install ffmpeg). Slowa przeczyta synteza mowy."
        exit 0
    fi
    echo "Brak ffmpeg. Zainstaluj: brew install ffmpeg" >&2
    exit 1
fi

razem=0; nowe=0
for f in "$SRC"/*.ogg; do
    razem=$((razem + 1))
    cel="$OUT/$(basename "$f" .ogg).m4a"
    if [ -s "$cel" ] && [ "$cel" -nt "$f" ]; then continue; fi
    tmp="$cel.tmp.m4a"
    ffmpeg -nostdin -loglevel error -y -i "$f" -vn -ac 1 -ar 24000 -c:a aac -b:a 32k -movflags +faststart "$tmp"
    mv -f "$tmp" "$cel"
    nowe=$((nowe + 1))
done

# Pliki po usunietych nagraniach nie maja zostawac w paczce.
for m in "$OUT"/*.m4a; do
    [ -e "$m" ] || continue
    [ -e "$SRC/$(basename "$m" .m4a).ogg" ] || rm -f "$m"
done

echo "nagrania iOS: $razem plikow, przekonwertowano teraz: $nowe, rozmiar: $(du -sh "$OUT" | cut -f1)"
