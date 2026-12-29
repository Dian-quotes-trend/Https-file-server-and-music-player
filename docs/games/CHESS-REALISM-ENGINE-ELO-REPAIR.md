# Chess — Human-Like AI Pacing, Strength Calibration, and Engine Correctness

> **Purpose:** Implementation contract for making LAN FileBox Chess behave like a credible chess game from beginner through grandmaster strength.
> **Scope:** Existing Android chess UI, native engine, browser chess surface, preferences/settings and tests.
> **Important:** The current difficulty labels and displayed Elo values are target claims, not verified playing strengths. Do not present an Elo as measured until the calibration procedure in this document has been completed.

## 1. Goals

1. Preserve the existing chess UI and all standard chess rules.
2. Make computer moves feel considered rather than instantaneous, using varied thinking times.
3. Provide genuinely distinct beginner, easy, medium, hard and grandmaster playing styles/strengths.
4. Make the numeric Elo control meaningful: changing 750 to 850 must change the engine's target behaviour, not merely the label.
5. Correct tactical search defects, especially quiescence behaviour while in check.
6. Validate playing strength through repeatable matches against calibrated reference engines, not by assuming search depth equals Elo.
7. Keep native and browser chess behaviour consistent where both surfaces support computer play.

## 2. Review these existing files first

Inspect current main and trace the complete move/search/settings flow:

- `app/src/main/java/com/example/lanfilebox/hub/ChessEngine.kt`
- `app/src/main/java/com/example/lanfilebox/hub/ChessPreferences.kt`
- `app/src/main/java/com/example/lanfilebox/hub/ChessGameSession.kt`
- `app/src/main/java/com/example/ui/hub/ServerHubChessScreen.kt`
- `app/src/main/java/com/example/ui/hub/ServerHubChessSettingsSheet.kt`
- `app/src/main/java/com/example/lanfilebox/ChessWebUiModule.kt`
- `app/src/test/java/com/example/ChessEngineTest.kt`
- `app/src/test/java/com/example/ServerHubChessScreenTest.kt`

Search for all difficulty enums, Elo slider mappings, search limits, transposition table, quiescence, move selection/randomization, AI delay, cancellation, move commit and browser-side AI logic. Confirm whether browser chess shares the native engine or has separate JavaScript logic. Do not assume the two paths are equivalent.

## 3. Current reviewed baseline and defects to address

The inspected native engine has a sound foundation: iterative deepening, alpha-beta pruning, a transposition table, move ordering, quiescence search and positional evaluation. Existing difficulty settings were approximately:

| Existing level | Existing displayed/nominal Elo | Approximate depth |
|---|---:|---:|
| Beginner | 400 | 1 |
| Easy | 700 | 2 |
| Medium | 1,200 | 3 |
| Hard | 1,700 | 5 |
| Grandmaster | 2,300 | 6 |

These are not measured ratings. The search budget and depth cap do not establish Elo.

Critical issues:

- The settings slider accepts a numeric Elo, but `searchBestMove()` receives only a difficulty enum. Values within the same enum band therefore run the same search configuration. The numeric slider can change the displayed number without changing engine strength.
- `ChessGameSession` stores a difficulty enum rather than the exact numeric target, so exact user-selected strength may be lost.
- Existing tests cover legal moves, mate-in-one, opening recognition and opening variety, but do not calibrate strength, blunder rates or match scores.
- Quiescence search appears to use stand-pat evaluation and capture-only continuation without correctly handling positions where the side to move is in check. A checked side cannot stand pat; it must search all legal evasions, including quiet king moves and interpositions. Confirm and fix this in the current implementation.
- Native thinking thresholds around 320/440/520 ms and browser delay around 440 ms (or 60 ms when disabled) are fixed-style pacing, not natural variation.
- Search depth alone is not a strength model. Shallow depth can miss tactics; random move selection can produce arbitrary blunders rather than believable human play.

## 4. Difficulty and target Elo design

Use the following as initial target bands, not as certified ratings:

| User-facing level | Target Elo band | Intended behaviour |
|---|---:|---|
| Beginner | 300–500 | Frequently misses tactics, hangs material, overlooks simple threats; still makes legal, coherent moves and can occasionally find obvious captures/checks. |
| Easy | 600–900 | Sees basic one-move tactics and simple recaptures; sometimes misses forks, pins, discovered attacks and multi-move threats. |
| Medium | 1,000–1,400 | Finds common tactics, develops pieces, protects king and avoids many one-move blunders; may miss deeper combinations and strategic plans. |
| Hard | 1,500–1,900 | Strong tactical awareness, coherent positional play, calculation several plies deep, fewer elementary blunders; can still make human-like inaccuracies. |
| Grandmaster | 2,000–2,400 | Strong calculation and positional evaluation, high tactical accuracy, reliable defence and endgame technique; must be benchmarked and must not be advertised as 2300 until measured. |

The selected numeric Elo must influence the engine continuously or in sufficiently fine-grained bands. Recommended design:

- Persist `targetElo` as an integer (bounded to a deliberate supported range, initially 300–2400) in preferences/session state.
- Retain named presets for Beginner/Easy/Medium/Hard/Grandmaster, each mapping to a sensible default target within its band.
- Pass `targetElo` into the engine's strength profile/search configuration. Do not reduce it to the old enum before search.
- When a user selects a named preset, set its default Elo. When the user moves the Elo slider, update the actual engine configuration and display the corresponding band.
- Preserve backwards compatibility for existing saved games/preferences that only contain an enum; migrate each enum to its documented default Elo.
- Make it clear in settings whether the value is a target estimate or a benchmark-verified rating.

## 5. Strength control architecture

Avoid using only maximum depth or arbitrary random move choice to weaken the engine. Combine several controlled factors:

1. **Search effort:** depth/time/node budget should scale with target Elo and device capability.
2. **Candidate selection:** for lower levels, consider a bounded set of near-best legal candidates rather than selecting uniformly from all legal moves.
3. **Evaluation noise:** if used, make it bounded and deterministic under test; do not let noise override forced mate, immediate king safety or obvious recaptures without a deliberate beginner profile.
4. **Blunder/inaccuracy model:** use a controlled probability/centipawn-loss budget calibrated against reference positions. Lower Elo should make more plausible mistakes, not illegal or nonsensical moves.
5. **Opening variety:** preserve a sound opening repertoire and modest variety. Avoid selecting a random opening move that immediately loses material.
6. **Endgame behaviour:** scale search and use exact endgame knowledge where practical. Do not let a low-level profile accidentally break rule correctness.
7. **Tactical safeguards:** even weak profiles must never make illegal moves, ignore check legality or corrupt board state.

Strength reduction should be explainable and testable. A lower Elo profile may intentionally choose a suboptimal legal move, but selection must be based on candidate quality and calibrated error distribution, not pure randomness.

## 6. Search correctness and tactical reliability

### 6.1 Quiescence in check — priority zero

Correct quiescence contract:

- Determine whether the side to move is in check before applying stand-pat logic.
- If in check, stand-pat is forbidden.
- Generate and search every legal evasion, including quiet king moves, blocks/interpositions and captures.
- If not in check, stand-pat may be used and tactical continuations should include legal captures and any additional safe tactical moves supported by the engine design.
- Respect alpha-beta bounds, repetition/draw handling, ply limits and cancellation.
- Avoid infinite check/evasion recursion with a safe maximum ply and a correct terminal evaluation.
- Ensure mate scores and mate distance are propagated consistently.
- Add regression positions where the only safe evasion is a quiet move, where a capture is an evasion, where all evasions lose, and where the checked side is checkmated.

### 6.2 Rules and state integrity

Audit and test:
- legal move generation for all piece types;
- castling rights and through-check restrictions;
- en passant legality and discovered-check cases;
- all four promotion choices;
- check, checkmate and stalemate;
- threefold repetition and 50-move claim/automatic draw semantics as implemented;
- insufficient material;
- position hashing, en-passant normalization and castling state;
- make/unmake or immutable-state restoration;
- search cancellation and time/node cutoff fallback;
- terminal root position handling;
- transposition table bounds, depth and mate-score normalization.

Never let strength randomization bypass legal move generation or terminal-state detection.

### 6.3 Evaluation improvements

Review evaluation by measurable tests before adding complexity. Candidate areas:

- material values and phase-aware piece-square tables;
- king safety and castling development;
- pawn structure (isolated, doubled, passed and protected pawns);
- mobility and piece coordination;
- rook activity/open files;
- bishop pair;
- outposts and piece activity;
- passed-pawn advancement;
- king activity in endgames;
- tempo and drawish-position handling.

Avoid double-counting terms or making evaluation unstable across game phases. Add tactical and positional regression suites before claiming improvement.

### 6.4 Search improvements

Prioritize correctness, then performance:
- iterative deepening with a legal fallback move at all times;
- alpha-beta / principal variation search if justified;
- transposition table with correct bound semantics and collision-safe verification;
- move ordering: TT move, winning captures, promotions, killers/history and remaining moves;
- quiescence with check evasions;
- aspiration windows and late move reductions only with verified re-search conditions;
- repetition and draw handling inside search;
- time/node limits and cancellation checks at safe points;
- avoid UI-thread search and memory growth without bounds.

Grandmaster mode may use deeper search, larger budgets and stronger endgame handling, but Android thermal throttling and device variation must be considered. Report actual depth, nodes, elapsed time and cutoff reason in redacted diagnostics or developer tests, not user-facing clutter.

## 7. Human-like thinking time — native and browser

Thinking duration must vary and feel intentional, while keeping the game responsive.

Suggested total wall-clock time from the start of the computer turn to move commit:

| Situation | Suggested range |
|---|---:|
| Forced recapture / only legal move | 500–1,000 ms |
| Opening-book move | 800–1,400 ms |
| Ordinary position | 1,000–2,000 ms |
| Complex tactical/strategic position | 1,500–3,000 ms |

Implementation requirements:

- Use a fresh bounded random duration per computer move. Inject the random source/clock for deterministic tests.
- Classify position complexity using available legal-move count, check/tactical indicators, candidate score spread or search effort; do not infer complexity from arbitrary UI state.
- Start the “Computer thinking…” indicator immediately.
- Run search off the UI thread.
- Treat search elapsed time as part of the total thinking duration. If search finishes early, wait only the remaining time; if it exceeds the target, commit when search completes. Never add the entire delay after search.
- Do not delay beyond the configured maximum merely to look human.
- Verify position hash, active side, game/session ID and turn generation before committing the result.
- Cancel stale searches on restart, undo, new game, load/restore, side change, screen disposal and relevant lifecycle transitions.
- Ensure there is at most one active search/commit per turn.
- Keep the pacing policy independent of animation/reduced-motion settings. Reduced motion may shorten move animation but should not make the engine instant.
- Apply the same pacing contract to native and browser chess. If browser chess uses a separate engine, avoid two divergent implementations by sharing a common policy specification and equivalent tests.

## 8. Elo calibration — required before publishing ratings

A displayed rating is not a measured Elo until validated.

### 8.1 Reference opponents

Use calibrated reference engines or a controlled pool of opponents with known ratings. Record engine/version, configuration, hardware and time control. Avoid using an uncalibrated online opponent as the only reference.

### 8.2 Match protocol

For each target setting:

- Play a statistically useful number of games against multiple reference strengths; aim for at least 100 games per setting for an initial estimate, then expand where confidence intervals remain wide.
- Swap colours and starting order evenly.
- Use varied opening positions/opening books to reduce opening bias.
- Use identical time controls and resource limits where comparisons require it.
- Keep random seeds recorded and repeat a subset with different seeds.
- Separate native-device results by hardware tier if performance materially changes search strength.
- Track wins, draws, losses, score percentage, confidence interval and estimated Elo difference.

Expected score relation:

[
E = \frac{1}{1+10^{-D/400}}
]

where (D) is the engine's rating minus the opponent's rating. Estimate the engine rating from observed scores and the known reference pool; report uncertainty. Do not claim false precision.

### 8.3 Quality metrics

Measure more than match score:

- average centipawn loss and blunder/inaccuracy/mistake rates using a trusted analysis reference;
- tactical puzzle accuracy by level;
- mate-in-one and mate-in-two detection;
- missed forced mates and missed defensive resources;
- opening legality and basic opening principles;
- endgame conversion and drawing technique;
- move-time distribution and cancellation reliability;
- performance, thermal stability and memory on supported Android devices.

Do not use centipawn loss as the sole Elo estimator. It is a diagnostic metric, not a substitute for match calibration.

### 8.4 Rating labels

- Before calibration, label values “target strength” or “estimated difficulty”, not “verified Elo”.
- Publish a rounded measured rating or band only after adequate testing.
- If the measured rating differs from target, tune the profile and repeat the match suite.
- Never claim Grandmaster-level 2300+ merely because the engine reaches depth 6 or searches for a few seconds.

## 9. Required tests

### Engine correctness
- Quiescence while in check searches quiet evasions and does not stand pat.
- Checkmate, stalemate, mate-in-one, mate-in-two and forced defence.
- Castling, en passant, promotions and discovered-check edge cases.
- Repetition, 50-move/75-move semantics and insufficient material.
- Search timeout returns a legal fallback move.
- Cancellation stops work and cannot commit a stale move.
- Transposition table returns consistent results across repeated positions.

### Strength profile
- Numeric Elo is passed through to the actual search/selection policy.
- Two different Elo values inside one named band can produce meaningfully different configured budgets/selection behaviour.
- Beginner/Easy profiles show a higher calibrated error rate than Medium/Hard, while all moves remain legal.
- Higher settings do not perform worse systematically in a statistically meaningful test pool.
- Forced mate and immediate king-safety rules remain respected at every level unless a documented beginner blunder model explicitly permits a legal miss; never permit illegal moves.
- Test with fixed seeds for repeatability and multiple seeds for distribution.

### Pacing
- Random durations remain inside the configured situation-specific bounds.
- Search time is included in total thinking time.
- Forced-move, opening, ordinary and complex position categories use their correct ranges.
- Reduced-motion affects animation only, not the minimum thinking pause.
- Native and browser implementations show a thinking indicator and do not commit early.
- Undo/reset/load/disposal cancels the prior search and stale results are discarded.
- Only one move is committed for a computer turn.

### UI/settings/persistence
- Elo slider changes actual engine target strength and survives app restart.
- Named presets map to documented default target values.
- Existing enum-only saved settings migrate correctly.
- Displayed level and numeric target stay synchronized.
- Existing chess board, controls, move history, promotion, undo/restart, check/checkmate and save/restore remain functional.

## 10. Implementation order

1. Trace current engine and UI paths; write down actual state ownership and native/browser differences.
2. Fix quiescence-in-check correctness and add regression tests before tuning strength.
3. Refactor difficulty input so exact target Elo reaches the engine and persists safely.
4. Introduce a testable strength profile with bounded, calibrated candidate selection.
5. Improve evaluation/search only where benchmark and regression tests demonstrate a benefit.
6. Implement shared human-like timing policy for native and browser play, including cancellation and stale-result guards.
7. Build the benchmark harness and calibrate each target band against reference opponents.
8. Update settings labels to distinguish target from measured Elo.
9. Run the full chess and app regression suite.

## 11. Definition of done

- Standard chess rules and current UI remain intact.
- Beginner through Grandmaster have genuinely distinct, tested behaviour.
- Numeric Elo changes engine behaviour and persists.
- Quiescence handles check correctly, including quiet evasions.
- Computer moves have varied, natural thinking time in native and browser chess.
- Search is cancellable and stale results cannot alter a changed game.
- Elo claims are supported by documented match calibration and uncertainty.
- Existing game, persistence and app tests pass; results are reported honestly.
- No unrelated LAN FileBox features, Ludo rules, browser functionality, WhatsApp state, signing or release configuration are changed.
