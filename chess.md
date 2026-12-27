# LAN FileBox Chess — AI Studio Implementation Manual

> **Purpose:** Bring the existing chess feature in LAN FileBox to a complete, polished, reliable chess experience that feels like a real chess application. This document is the implementation contract for Google AI Studio (or any coding agent working on this repository).
>
> **Important:** Chess already exists in this repository. This is an audit, completion, correction and UI-quality task—not permission to create a second chess game or replace working code without evidence.

## 1. Repository and current implementation

Repository: `Dian-quotes-trend/Https-file-server-and-music-player`  
Target branch: `main`

Known chess implementation files:

- `app/src/main/java/com/example/lanfilebox/hub/ChessEngine.kt` — Kotlin chess rules, position representation, legal moves, evaluation and computer search.
- `app/src/main/java/com/example/lanfilebox/hub/ChessGameSession.kt` — game/session state and chess API behavior.
- `app/src/main/java/com/example/lanfilebox/hub/ChessPreferences.kt` — persisted chess preferences.
- `app/src/main/java/com/example/ui/hub/ServerHubChessScreen.kt` — native Jetpack Compose chess screen.
- `app/src/main/java/com/example/ui/hub/ServerHubChessSettingsSheet.kt` — chess settings UI.
- `app/src/main/java/com/example/lanfilebox/ChessWebUiModule.kt` — browser chess interface (legacy-browser compatibility is intentional).
- Tests: `app/src/test/java/com/example/ChessEngineTest.kt`, `ChessApiTest.kt`, and `ServerHubChessScreenTest.kt`.
- A chess screenshot/reference asset is present under `public/assets/aistudio/`; inspect it and the existing app design before changing visual direction.

The current engine already includes a custom Kotlin implementation with alpha-beta/negamax search, iterative deepening, quiescence search, transposition-table support, move ordering, an opening book and difficulty-aware/human-style selection. The Compose screen already invokes the engine off the UI thread using `Dispatchers.Default`. Preserve and improve this implementation rather than replacing it with a toy engine.

## 2. Non-negotiable engineering rules

1. **Audit before editing.** Read all chess source files, related navigation/routes, app theme/components, persistence code and existing chess tests. Trace how the chess screen is opened and how the browser chess module is served.
2. **Preserve LAN FileBox.** Do not break file browsing, transfer, music playback, WhatsApp features, navigation, server lifecycle, permissions, boot behavior or unrelated screens.
3. **No duplicate chess implementation.** Reuse the existing `ChessEngine`, `ChessGameSession`, preferences, screen and API. Extract shared code only when a demonstrated defect or maintainability need requires it.
4. **Rules are authoritative.** All moves must be validated by the Kotlin chess rules/engine. Never let the UI or JavaScript decide that a move is legal.
5. **Offline-first.** Human-vs-computer chess must work without network access, account sign-in, remote services or API keys. Do not make a network AI call.
6. **No silent engine substitution.** Do not download, bundle or introduce Stockfish or another engine unless the repository owner explicitly requests it. If proposing Stockfish as a future optional engine, document its binary size, Android ABI coverage, UCI integration, GPLv3 compliance and distribution obligations separately.
7. **Keep browser compatibility.** `ChessWebUiModule.kt` intentionally targets old browsers and uses ES5-style JavaScript. Do not introduce modern JavaScript syntax, CSS Grid, CSS custom properties or unsupported browser APIs into that module unless the compatibility target is deliberately changed and tested.
8. **Do not weaken tests.** Do not delete assertions, skip tests, relax expected behavior, hide exceptions or replace real tests with superficial snapshot checks to make the build pass.
9. **Avoid broad refactors.** Make small, reviewable changes. Do not change unrelated app architecture, package names, build tooling, SDK/NDK settings or dependencies.
10. **No fake functionality.** Every visible button, setting and menu item must work. If a feature is not implemented, do not display it as if it were functional.

## 3. Required product experience

The chess feature should feel like a complete standalone chess mode inside LAN FileBox, while respecting the app's existing design system. It must be intuitive on small Android phones and remain usable on tablets and browser clients.

### 3.1 Game modes

Provide and verify these modes:

- **Play vs Computer:** local offline AI plays the opposite color.
- **Pass and Play:** two human players share the device; rotate the board or otherwise make turns clear without changing the actual position.
- If an existing browser/API mode exposes additional supported modes, preserve them and keep behavior consistent.

### 3.2 New-game setup

A clear New Game flow must allow the player to choose:

- Game mode: Computer or Pass and Play.
- Player color: White, Black or Random (for Computer mode).
- Computer difficulty: Beginner, Easy, Medium, Hard or Grandmaster.
- Time control: at minimum Untimed, 1+0, 3+0, 3+2, 5+0, 5+3, 10+0, 10+5 and 15+10, if clocks are supported by the existing architecture. Clearly label base minutes and increment seconds.
- Board orientation/theme, where supported.

Show a concise confirmation/summary before starting. Starting a new game must reset board, move history, captured pieces, clocks, selection, promotion dialog, hints, result state, AI-thinking state and undo history. Confirm before discarding an active game.

### 3.3 Chessboard

Build a polished, responsive, tappable 8×8 board:

- Correct alternating light/dark squares, with strong piece/square contrast.
- Standard recognizable chess pieces; use crisp vector/drawable assets or a consistent Unicode fallback only if the current asset approach requires it. Do not mix visual styles.
- Rank and file coordinates (a–h and 1–8), oriented correctly for both White and Black.
- Selected-square highlight, legal destination indicators, capture indicators and last-move from/to highlights.
- Clear check highlight on the checked king.
- Distinct but restrained colors for selection, legal moves, captures and check; do not make the board visually noisy.
- Board must stay square, fit the available width, respect system insets and never cause horizontal scrolling or clipped controls.
- Touch targets must be reliable. Tapping a piece then a legal destination must work; tapping another own piece changes selection. Tapping outside or an invalid square must not corrupt state.
- Support board flip/orientation without changing the underlying position or move history.
- Support accessibility descriptions for squares and pieces, adequate contrast and scalable text.
- Avoid animations that delay input or make the board feel unresponsive. Animate moves subtly when feasible, but preserve correctness and reduced-motion/accessibility behavior.

### 3.4 Legal chess rules

Verify the engine and UI end-to-end for all standard chess rules:

- Standard initial position and side to move.
- Legal movement and captures for all six piece types.
- A move that leaves the moving side's king in check must be rejected.
- Check, checkmate and stalemate detection.
- Kings may never be captured.
- Castling both sides, including all restrictions: king/rook have not moved, path is clear, king is not currently in check, and king does not cross or land on an attacked square. Moving a rook or king must update castling rights correctly.
- En passant only on the immediately eligible reply and with correct discovered-check validation.
- Pawn promotion on the final rank, with a clear choice of Queen, Rook, Bishop or Knight. Do not silently force a queen unless the user explicitly chooses a quick-queen action.
- Pawn double-step and en-passant target handling.
- Correct move counters and fullmove number.
- Draw by stalemate, threefold repetition, fifty-move rule, insufficient material, and any other draw rules already represented by the engine. If claimable draws require a user action, expose a Claim Draw action when valid; do not announce a claimable draw as automatic unless the chosen rules explicitly make it automatic.
- Resignation and agreed draw in human-vs-human mode; offer draw/resign controls only where they make sense.
- Correct game result and winner display for checkmate, draw, resignation and timeout.

Use canonical test positions/FENs where practical. Verify edge cases, not just the normal opening.

### 3.5 Game controls and information

Provide a tidy control area that works on a phone without excessive scrolling:

- New Game.
- Undo (one ply in Pass and Play; in Computer mode undo the computer reply and the player's preceding move as one user-facing turn, unless the existing UX clearly documents a different behavior).
- Flip Board.
- Hint (show the suggested move visually and explain briefly; do not make the move for the player).
- Legal move indicators toggle, if settings support it.
- Move list in algebraic notation (SAN), grouped by move number, with current move highlighted.
- Captured pieces, preferably grouped by color and ordered consistently.
- Material balance, clearly identified as an estimate and not a guaranteed evaluation.
- Current turn and player labels.
- Check/checkmate/stalemate/draw status.
- Computer thinking indicator and, if available, last move explanation/search depth. Never block the UI while the AI thinks.
- Optional sound and vibration toggles only if implemented correctly and with user control.

Move history should be scrollable independently where needed. Selecting a historical move may show that position for review, but must not silently alter the live game. If history navigation is implemented, provide an obvious return-to-current-position action.

### 3.6 Clocks

If time controls are offered, clocks must be real game clocks:

- Decrement only the active player's clock.
- Apply increment after a legal move, not after an illegal attempt.
- Stop both clocks immediately when the game ends, the app pauses according to the selected pause policy, or the game is abandoned.
- Handle lifecycle/backgrounding without granting extra time or subtracting huge amounts incorrectly. Use monotonic elapsed time and persist a reliable timestamp/state if games resume after process recreation.
- Timeout must award the correct result, including draw when the opponent has insufficient mating material under the selected rules.
- Clearly show whose clock is active and highlight low time without flashing or obstructing the board.
- Untimed mode must not show a running or misleading clock.

If reliable lifecycle-safe clocks cannot be completed in this pass, keep time controls hidden rather than shipping inaccurate clocks.

## 4. Computer AI requirements

### 4.1 Reuse the existing engine

Use `ChessEngine.searchBestMove(...)` for difficulty-aware computer play and preserve the existing `pickBestMove` compatibility helper where callers/tests still depend on it. Do not duplicate move generation or evaluation in the Compose UI or web JavaScript.

Expected difficulty choices already present:

- Beginner
- Easy
- Medium
- Hard
- Grandmaster

Keep difficulty mapping centralized in the engine. Verify that every level returns a legal move, handles terminal positions by returning no move, and responds within a reasonable device-appropriate time budget. Do not promise a specific Elo rating without measured engine-vs-engine or benchmark evidence.

### 4.2 Responsiveness and concurrency

- Run all search and expensive hint calculations on a background dispatcher/executor, never the Android main thread.
- Show a thinking state while searching and prevent duplicate moves or user input that would corrupt the position.
- Use an immutable position snapshot and version/token check before committing the result. If the game was reset, undone, navigated away from or otherwise changed during search, discard the stale result.
- Cancel or invalidate an in-flight search when starting a new game, changing mode, undoing, leaving the screen or replacing the position.
- Always clear the thinking state in a `finally`/cancellation-safe path.
- Catch and surface recoverable failures without crashing the app or silently making a random move.
- Do not use arbitrary delays as a substitute for search; optional human-like pacing must be bounded and must not block the UI.
- Ensure AI plays the correct color after the human chooses Black or Random.
- Ensure the AI never moves in Pass and Play or after a terminal result.

### 4.3 Opening book and human-like behavior

Preserve opening-book support and the human-style candidate selection if tests confirm it works. It should not cause illegal moves or repeat the same move mechanically. Beginner/Easy may deliberately choose weaker candidates, but should still obey all rules and avoid obviously nonsensical illegal behavior.

### 4.4 Hints

Hints must be generated from the same legal engine and current position. A hint must not mutate the game, advance the turn, alter clocks or pollute move history. Discard a hint if the position changes before it is displayed.

## 5. UI design direction

Use the current LAN FileBox app theme, typography, spacing and navigation patterns. Inspect the supplied chess screenshot and current app screens first. The goal is a professional chess interface, not a generic web page embedded inside the app.

Recommended layout hierarchy:

1. Top app bar: back/navigation, “Chess”, and a compact overflow/settings action.
2. Compact game status row: opponent/player, side to move, status and clock when enabled.
3. Large centered square chessboard as the visual focus.
4. Below the board: captured material/evaluation summary and compact action controls.
5. Move list/history in a collapsible or independently scrollable panel.
6. New-game/settings sheet for setup and options.

On a typical phone, prioritize keeping the board visible and controls reachable. Avoid oversized headers, large empty cards, unnecessary gradients, excessive rounded containers and nested scrolling. Use a restrained, consistent surface treatment. Support light and dark app themes if the rest of LAN FileBox supports both; ensure chess pieces and board colors remain legible in each theme.

Settings should be organized and understandable, not a long unstructured list. Use clear labels and show selected values. Dialogs/sheets must fit small screens and handle back navigation.

Browser chess UI must retain its own responsive layout and ES5 compatibility constraints. Share API semantics with the native screen, but do not assume the browser can reuse Compose UI components.

## 6. Game state, persistence and API consistency

- Keep one authoritative game state per session.
- Make move application atomic: validate against the current version, apply once, update derived state once, increment version once.
- Preserve stale-request/version checks in `ChessGameSession`; extend them if a race is found.
- Ensure undo restores the complete previous position: board, turn, castling rights, en-passant target, counters, repetition tracking, captured pieces, SAN/UCI history, opening name, clocks and status.
- Ensure reset creates a clean initial state and clears stale AI/hint results.
- Preferences should persist across launches, but transient state (selection, animation, pending promotion dialog, thinking spinner) should not be restored as if it were a valid active move.
- If active games are persisted, store enough validated state to restore correctly and reject corrupt/incompatible data safely.
- Keep native and browser/API behavior aligned for move validation, turn order, promotion, terminal states, undo and AI settings.
- Validate all API input (square notation, promotion piece, mode, difficulty, version, FEN if accepted). Return structured, predictable errors; malformed requests must not crash the server or mutate the game.
- Do not expose filesystem paths, secrets or internal stack traces in browser/API errors.

## 7. Browser chess interface

Inspect `ChessWebUiModule.kt` and its route/hosting code. The browser experience should expose the same essential features as the native game where the API supports them:

- Responsive board and coordinates.
- Select piece and make only server-validated legal moves.
- Clear selected/legal/last-move/check states.
- New game, mode, difficulty, player color, undo, hint, move list and game result.
- Promotion selection.
- Thinking indicator and stale-state handling.
- Clear connection/API errors and retry behavior.

Use the existing API contract and ES5-compatible syntax. Do not make the browser's local board authoritative. Refresh or reconcile from the server response after every accepted action.

## 8. Testing requirements

First run the existing chess tests and record the baseline. Then add or improve tests for every changed behavior.

### 8.1 Engine unit tests

At minimum verify:

- Starting position has exactly 20 legal moves.
- Basic piece movement and blocked paths.
- Illegal self-check moves are rejected.
- Check, checkmate and stalemate.
- Kingside and queenside castling, plus each castling restriction.
- En passant and the discovered-check edge case.
- All four promotion choices, including capture-promotion.
- Threefold repetition and fifty-move draw handling.
- Insufficient material cases.
- Undo/replay restores exact FEN, counters, rights, histories and status.
- AI returns a legal move for every difficulty and returns null for terminal positions.
- Hint does not mutate state.
- Opening-book move is legal and valid for the current position.
- Search cancellation/deadline behavior returns a previously completed legal result when possible, never a partially corrupted board.

Use known perft positions/counts if the move generator supports a perft helper; otherwise add a test-only helper. Perft is especially useful for finding subtle move-generation errors.

### 8.2 Session/API tests

Verify:

- New game/reset, legal move, illegal move, undo and hint.
- AI mode only allows the AI to move for its configured side.
- Pass and Play never triggers AI.
- Stale version requests do not mutate state.
- Concurrent AI requests are rejected or safely coalesced.
- Reset/undo during an AI search cannot commit a stale move.
- Promotion payload validation.
- Terminal game rejects further moves.
- Invalid inputs return controlled errors.
- Native and browser API responses expose consistent state and legal moves.

### 8.3 Compose/UI tests

Verify:

- Board renders 64 squares with correct coordinates/orientation.
- Selection and legal move destinations are displayed.
- Valid move updates the board and history.
- Illegal move does not mutate the position.
- Promotion dialog offers Queen, Rook, Bishop and Knight.
- Check and terminal-result indicators render.
- New game, undo, flip board, settings and hint controls work.
- AI thinking does not freeze the main thread and stale AI results are discarded.
- Layout works on narrow phone and tablet dimensions, both orientations and supported themes.
- No clipped board, horizontal overflow or inaccessible controls.

### 8.4 Build and regression

Run the repository's existing Gradle test/build tasks appropriate to the project. At minimum:

- Run all chess unit/UI tests.
- Run the full app unit test suite.
- Run the Android debug build.
- Inspect lint/static-analysis output if configured.
- Confirm the app installs and opens.
- Manually test an offline game from new game through checkmate/draw and restart.
- Verify file server, transfers, music player and other major app flows still work.

Do not claim a test passed unless the command actually completed successfully. Report failures and environmental blockers honestly.

## 9. Implementation sequence

Work in small phases. After each phase, run the relevant tests before proceeding.

**Phase A — Audit and baseline**
- Read the complete chess files, routes, tests and app theme.
- Map native and browser flows.
- Run existing tests/build and record failures before changes.
- Produce a short defect list with file paths and evidence.

**Phase B — Rules and state correctness**
- Fix only demonstrated engine/session defects.
- Add regression tests for special moves, draws, terminal states, undo and stale AI results.
- Verify FEN/history/state restoration.

**Phase C — Native UI completion**
- Improve board visuals, coordinates, highlights, responsive sizing and accessibility.
- Complete game setup, controls, move list, promotion and result dialogs.
- Ensure all visible controls work.

**Phase D — AI reliability**
- Verify difficulty levels, color selection, offline operation, background search, cancellation and race protection.
- Add AI tests and confirm no illegal/stale move can be committed.

**Phase E — Browser/API parity**
- Complete the browser UI against the existing server-authoritative API.
- Preserve ES5 compatibility and test on narrow/mobile viewports.

**Phase F — Final verification**
- Run chess tests, full tests, build and regression checks.
- Review the diff for unrelated changes, dead code, placeholder UI, new unnecessary dependencies and accidental secrets.
- Update this document only if implementation decisions materially change.

Do not start a later phase while a critical correctness failure from an earlier phase remains unresolved.

## 10. Definition of done

The task is complete only when all applicable statements are true:

- [ ] Existing chess implementation was reused; no duplicate game/engine was introduced.
- [ ] Standard chess rules, special moves and terminal/draw conditions work correctly.
- [ ] Computer AI works fully offline at all five difficulty levels.
- [ ] AI search never blocks the UI or commits a stale/illegal move.
- [ ] New game, color, mode, difficulty, undo, hint and board flip work.
- [ ] Promotion offers all four legal choices.
- [ ] Move history, captured pieces, check state and game result are correct.
- [ ] Clocks work correctly if exposed; otherwise unsupported clock controls are hidden.
- [ ] Native UI is polished, responsive, accessible and consistent with LAN FileBox.
- [ ] Browser chess works against the authoritative API and retains its compatibility target.
- [ ] Existing and new tests pass; Android build succeeds.
- [ ] Unrelated LAN FileBox functionality remains intact.
- [ ] Final report lists files changed, behavior implemented, tests/commands actually run, results, and any remaining limitations.

## 11. Required AI Studio working protocol

Before editing, respond with:
1. The chess files and routes you inspected.
2. The current behavior that already works.
3. The verified defects or missing features.
4. A phased change plan and the tests you will run.

Then implement the phases in order. Do not stop after producing a plan unless blocked by a genuine missing requirement. Do not claim to have edited or tested the GitHub repository unless the changes were actually applied and verified in the target workspace.

At completion, provide:
- Summary of the delivered chess experience.
- Exact changed-file list.
- Tests/build commands and real outcomes.
- Any known limitations or follow-up work.
- Confirmation that no unrelated LAN FileBox features were intentionally changed.

**Priority order:** chess-rule correctness → state/concurrency safety → usable responsive board → complete game controls → AI quality → visual polish. A beautiful board with incorrect chess rules is not acceptable.
