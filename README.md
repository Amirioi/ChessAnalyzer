# Chess Analyzer

A fully offline Android chess game analyzer with a chess.com Game Review look and feel
(dark charcoal theme, green accents), powered by a bundled **Stockfish 18** engine.

## Architecture

- **WebView shell** — a single Kotlin `MainActivity` hosts a WebView that loads
  `file:///android_asset/index.html` directly (no WebViewAssetLoader, which breaks on
  some OEM WebViews). Package `com.shahrokh.chessanalyzer`, minSdk 26, compileSdk 34,
  arm64-v8a only.
- **Native engine** — the official `stockfish-android-armv8` binary is bundled as
  `app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so` with
  `packaging { jniLibs { useLegacyPackaging = true } }`, so Android extracts it to
  `applicationInfo.nativeLibraryDir`, the one location where an app may still exec a
  binary. `StockfishEngine.kt` launches it via `ProcessBuilder` and bridges UCI I/O to
  JavaScript:
  - JS -> engine: `NativeEngine.send(cmd)` (`@JavascriptInterface` object, also
    `isAvailable()` / `restart()`),
  - engine -> JS: each output line is delivered via `window.__engineLine(line)`;
    `__engine_exited__` is sent if the process dies.
  - Threads = `min(4, cores - 1)`.
- **Self-contained web app** — `app/src/main/assets/index.html` contains everything:
  a compact 0x88 chess rules library (legal moves, SAN, FEN, PGN replay,
  check/checkmate/stalemate, castling, en passant, promotions, undo), all CSS, and all
  app logic. No network is needed at runtime. A WASM CDN engine is used only as a
  fallback when the native binary is missing (e.g. wrong ABI).

## Features

- Live analysis of the current position (depth 16–22, MultiPV 1–3, on/off switch).
- Horizontal eval bar above the board, engine card with big eval + live PV lines,
  SVG best-move arrows (one color per line).
- Game Review: every ply evaluated at depth 16, per-move centipawn loss, move
  classification (Brilliant / Great / Best / Good / Book / Inaccuracy / Mistake /
  Blunder), chess.com-style accuracy % per side, clickable eval graph, and a summary
  table. Badges appear on the board, in the move strip, and in the summary.
- Variations: playing a different move mid-game opens an inline variation in
  parentheses; the main line is never truncated. Review always grades the main line.
- Promotion picker (never auto-queens), PGN/FEN import with inline error messages,
  board flipping, keyboard navigation (← → Home End, F to flip, Escape to close).

## Building

### GitHub Actions (recommended)

Push this repository to GitHub. The included workflow (`.github/workflows/build.yml`):

1. installs JDK 17,
2. downloads the official Stockfish 18 `stockfish-android-armv8.tar` release,
3. extracts the binary to `app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so`,
4. runs `gradle assembleDebug assembleRelease`,
5. uploads both APKs as artifacts (`chess-analyzer-debug`, `chess-analyzer-release`).

Download the artifact from the workflow run page and install the APK.

### Local build

```bash
# 1. Fetch the engine binary once:
curl -L -o stockfish.tar \
  https://github.com/official-stockfish/Stockfish/releases/download/sf_18/stockfish-android-armv8.tar
tar -xf stockfish.tar
mkdir -p app/src/main/jniLibs/arm64-v8a
cp stockfish/stockfish-android-armv8 app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so

# 2. Build (Gradle 8.7+, JDK 17):
gradle assembleDebug
```

The app runs fine without the binary too — it then falls back to a WASM engine loaded
from a CDN (requires internet), and the header chip shows the engine state.

## Testing the web app in a desktop browser

Open `app/src/main/assets/index.html` in a browser. Append `#demo` to preload a sample
game, or `#demoreview` to also mock a finished review (UI only).
