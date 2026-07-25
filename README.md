# Chess Analyzer (Android)

A fully offline chess game analyzer for Android with a chess.com-style Game Review
look and feel. A single-Activity Kotlin WebView shell loads a self-contained
`index.html` (chess rules library + UI + app logic, zero runtime network use) and
talks to a bundled **Stockfish 18** binary over UCI.

## How it works

- `MainActivity.kt` - WebView shell, loads `file:///android_asset/index.html` and
  exposes a `NativeEngine` JavaScript interface (`isAvailable` / `send` / `restart`).
- `StockfishEngine.kt` - launches the bundled engine binary from
  `applicationInfo.nativeLibraryDir` via `ProcessBuilder` and forwards every UCI
  output line to the page through `window.__engineLine(line)`.
  Threads = `min(4, cores - 1)`.
- `app/src/main/assets/index.html` - everything else: a compact 0x88 chess rules
  library (legal moves, SAN, FEN, PGN replay, castling, en passant, promotions,
  undo), all CSS, live analysis, game review with move classification and
  accuracy, variations, eval graph, import, etc.
- The engine ships as `app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so`
  with `packaging { jniLibs { useLegacyPackaging = true } }` so it gets extracted
  to an executable location at install time. If the binary is missing, the page
  falls back to a WASM CDN build (the only case where network is used).

## Building with GitHub Actions (recommended)

Push this repository to GitHub. The workflow in `.github/workflows/build.yml`:

1. Downloads the official `stockfish-android-armv8` release tar,
2. extracts the binary into `app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so`,
3. builds `assembleDebug` + `assembleRelease` (JDK 17, Gradle 8.7),
4. uploads both APKs as workflow artifacts (`chess-analyzer-debug` / `-release`).

Grab the APK from the run's **Artifacts** section and install it (arm64 devices,
Android 8.0+).

## Building locally

1. Download the Stockfish android-armv8 tar from the
   [official releases](https://github.com/official-stockfish/Stockfish/releases)
   and copy the binary to
   `app/src/main/jniLibs/arm64-v8a/libstockfish_engine.so`.
2. With JDK 17 and the Android SDK (compileSdk 34) installed:

   ```sh
   gradle assembleDebug
   # or in Android Studio: open the project and Run
   ```

## App features

- Live Stockfish analysis (depth 16-22, MultiPV 1-3) with eval bar, engine lines
  and best-move arrows.
- One-tap **Game Review**: per-move classification (Brilliant / Great / Best /
  Good / Book / Inaccuracy / Mistake / Blunder), chess.com-style accuracy for
  both sides, clickable eval graph and a summary table.
- Variations: exploring alternative moves never truncates the game; branches
  render inline in parentheses in the move strip.
- PGN / FEN import, promotion picker, keyboard navigation, board flipping.
- **Play vs. engine**: pick your color (White / Black / Random) and a strength
  level (600-3000 Elo) set via `UCI_LimitStrength` + `UCI_Elo`, with a
  `Skill Level` fallback for the weakest levels. Takebacks and resign are
  supported, and live analysis / arrows are hidden while a game is in progress.
- **Game library**: save games to `localStorage` with name, tags, date and
  result. Review results are cached with the game, so re-opening a saved game
  restores the full Game Review instantly without re-analyzing.
