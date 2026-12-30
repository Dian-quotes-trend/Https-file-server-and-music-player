# Ludo — Real-Game UI, Turn Pacing, and Interaction Repair

> **Purpose:** Implementation contract for AI Studio to make LAN FileBox Ludo look, occupy the screen, and behave like a polished native Ludo game.
> **Read first:** `/ludo.md` and `docs/games/LUDO-DESIGN-1-UI-SPEC.md`. This document supplements both; it does not replace the rules or the selected Design 1 visual direction.
> **Ownership:** AI Studio implements the application changes. Do not treat this document as permission to change unrelated features.

## 1. Goals and acceptance standard

The result must feel like a familiar commercial Ludo game, not a board demo with a generic action panel beneath it.

1. Render a recognizable four-corner Ludo board with four coloured home bases, four tokens per base, a continuous cross-shaped track, coloured home lanes, centre/home finish, safe squares and clear player ownership.
2. Put a player's dice/roll control beside that player's home base. There must be four player-specific dice controls, not one global Roll button.
3. Use the available screen area intelligently. The board and player controls should dominate the game surface; avoid a large unused bottom region or unnecessary scrolling.
4. Give computer turns human-like, variable thinking time and visible movement pacing.
5. Preserve the actual Ludo rules, existing persistence, player configuration and game state. Do not fake a move or report a turn as complete before the engine commits it.
6. Keep the chosen Design 1 Modern & Clean visual language and make it consistent across portrait and landscape.

## 2. Required repository review before editing

Inspect the current main branch and the actual implementations before changing anything:

- `app/src/main/java/com/example/ui/hub/ServerHubLudoScreen.kt`
- `app/src/main/java/com/example/ui/hub/LudoBoardCanvas.kt`
- `app/src/main/java/com/example/ui/hub/LudoUiComponents.kt`
- `app/src/main/java/com/example/ui/hub/LudoTheme.kt`
- `app/src/main/java/com/example/lanfilebox/hub/LudoAi.kt`
- `app/src/test/java/com/example/LudoPersistenceAndUiTest.kt`
- `app/src/test/java/com/example/LudoEngineAndAiTest.kt`
- `ludo.md`
- `docs/games/LUDO-DESIGN-1-UI-SPEC.md`

Search for all roll controls, dice state, active-player state, AI coroutine/timer, token animation, screen constraints, save/restore paths and tests. Reuse existing game engine and components where sound. Do not create a second rules engine or duplicate state.

## 3. Visual structure — real Ludo board

### 3.1 Board geometry

- Use a square 15×15 logical board (or an equivalent vector/canvas coordinate system) with the four home yards in the corners.
- Preserve four distinct home colours and the established Design 1 palette: deep navy/slate surfaces, clean light board cells, saturated but controlled player colours, clear contrast and restrained emerald/cyan accents.
- The board must visually read as a traditional Ludo cross:
  - four 3×3 home yards;
  - outer track around the cross;
  - four coloured home lanes leading to the centre;
  - clear centre finish/home area;
  - safe/star cells visibly marked;
  - entry/start cells visibly distinguishable.
- Show all four tokens in each home yard with consistent sizing, borders, shadows and clear separation. Tokens on the track/home lane must remain legible at phone size.
- Do not draw player bases as plain labels or generic cards detached from the board.
- Preserve exact track indexing and mapping from the rules engine. UI coordinates must not redefine movement rules.
- Use one shared board geometry model for drawing, hit-testing, token placement, accessibility bounds and animation paths. Avoid separate approximate coordinate calculations that drift.

### 3.2 Four player panels and dice controls

Each player has a visually attached panel/control zone positioned next to their own base:

- Red and green controls at the top corners; yellow and blue controls at the bottom corners, subject to the existing orientation mapping.
- Each player zone shows colour/name, avatar or simple player marker, human/computer indicator, remaining/home/finished token summary and that player's own die.
- Each zone has its own tappable dice surface and roll affordance. The die should be visually prominent and should show the latest roll for that player.
- Only the active player’s control is enabled. Other dice controls remain visible but disabled/dimmed, never hidden or misleadingly active.
- A roll tap must be routed to the active player's existing engine action exactly once. Disable repeat taps while rolling, resolving or animating.
- If the current rules permit a player to roll again, the same player's control becomes active again only after the engine says the extra turn is valid.
- A player panel must not overlap the board, cover tokens, clip its dice, or create tiny touch targets.
- Use minimum comfortable touch target dimensions (approximately 48dp) and provide accessible labels such as “Roll red player's dice” and state descriptions such as “Red, computer, waiting”.
- Do not show four independently working dice if the game state only permits one active roll. Four controls are per-player representations of the same turn-gated action, not four simultaneous dice games.

### 3.3 Layout and screen usage

- Make the game screen immersive and edge-to-edge using the app's existing insets conventions; do not hide system UI in a way that breaks navigation or accessibility.
- Prefer a responsive layout that fits the board and four player zones in one viewport on common phones.
- Portrait: use a compact top/bottom or corner arrangement that maximizes board size while keeping each dice control adjacent to its base. The board should use most of the usable width and height.
- Landscape/tablet: use a balanced board-centred layout with player zones around the board or in narrow side rails, avoiding a small board in a large empty canvas.
- Use BoxWithConstraints/window size classes or the project's established responsive mechanism. Derive dimensions from available constraints; remove arbitrary fixed max widths that unnecessarily cap the board.
- Avoid vertical scrolling during normal play. Scrolling is acceptable only for secondary settings/help or genuinely small screens where a measured layout cannot fit.
- Reserve compact space for status, turn indicator and optional actions. Do not let a large bottom action card consume the board's space.
- Use proportional spacing, consistent corner radii and aligned panel edges. Controls must not be crowded together.
- Ensure board remains large enough for accurate token selection. If necessary, collapse nonessential labels before shrinking the board.
- Respect system bars, cutouts, font scaling and accessibility. Test small phones, tall phones, landscape and tablet widths.

## 4. Interaction and feedback

- Active player and turn status must be unmistakable: “Your turn”, “Computer thinking”, “Roll the dice”, “Choose a token”, “No valid move”, etc.
- Show a short dice roll animation and settle on the engine-generated value. Never animate a fabricated number.
- Highlight legal selectable tokens after a roll. Highlight legal destinations after token selection. Tapping an invalid token/destination must not mutate game state.
- Animate token movement along the exact path returned/derived from the rules engine, cell by cell or with a smooth path. The visual token position must remain synchronized with committed state.
- Give brief, distinct feedback for capture, safe-square landing, entering home lane, finishing a token, extra turn and game completion. Sound/haptics must respect existing settings and device capability.
- Use a small, non-blocking turn/status banner rather than modal dialogs for routine feedback.
- Prevent double taps and stale animation callbacks from committing a move twice.
- Keep Undo/restart/pause/settings behaviour consistent with current product design and rules. Do not remove existing supported controls.

## 5. Computer-player pacing

### 5.1 Replace fixed instant-feeling delays

Current reviewed screen pacing used approximately 480 ms before rolling and 380 ms before token selection, with reduced-motion values around 220/180 ms. Replace fixed delays with bounded, randomized human-like thinking intervals.

Recommended baseline ranges:

| Computer action | Delay before action |
|---|---:|
| Begin thinking / decide to roll | 800–1,500 ms |
| Consider legal token after dice result | 600–1,400 ms |
| Brief pause after capture or entering home | 350–700 ms |
| Brief pause after finishing a token | 450–850 ms |

- Generate a fresh delay for each decision using an injectable random source or deterministic test seam.
- Do not use one constant delay for every computer turn.
- Keep the range configurable internally and avoid excessively long pauses.
- Show “Computer thinking…” immediately while the delay runs.
- For a multi-step turn, separate roll, token choice and animation phases so the user can follow the game.
- Do not add thinking delay on top of every animation frame. The delay is for decision time; animation duration is separate.

### 5.2 Reduced motion and accessibility

- Reduced-motion preference should shorten or simplify visual animations, not silently make the computer play instantly.
- Keep a reasonable minimum decision pause even with reduced motion (for example 450–900 ms before a computer action), while respecting an explicit fast-play setting if one exists.
- Never rely on motion alone to communicate a state change; provide text/accessibility announcements.

### 5.3 Coroutine safety

- Use lifecycle-aware coroutine scope and cancellable delay.
- Before rolling or moving, verify the same game session, active player, turn ID and expected phase still apply.
- Cancel pending AI work on restart, reset, exit, pause if required by existing semantics, restore/load, player configuration change or disposal.
- Never let a delayed action from a previous turn mutate a new game.
- Ensure only one AI job is active. Use a turn token/generation or equivalent stale-work guard.
- Do not block the main thread.
- If a computer player has no legal move, use the existing engine's pass/turn transition. Do not invent a token move.

## 6. Rules and state preservation

- Treat `ludo.md` as authoritative for sixes, extra turns, three-six rule, entering from base, captures, safe cells, blockades, exact finish, home lanes, turn progression and win conditions.
- UI must call the existing rules engine and display its results. Do not reimplement rule decisions in Compose callbacks.
- Keep saved game schema compatible. If state changes are unavoidable, add explicit migration/default handling and preserve old saves.
- Keep player order, colour-to-seat mapping, human/computer assignments and game settings stable.
- Ensure a roll result is committed once, token selection is based on the exact legal-move set and end-of-turn logic is engine-owned.
- Preserve current pause/resume and app lifecycle behaviour.

## 7. Tests required before completion

Update existing tests instead of merely adding superficial snapshots.

### UI/layout tests
- Four player-specific dice controls are present.
- Each control has correct player identity and accessible description.
- Only active player's roll control is enabled.
- Active control changes correctly after turn switch and extra turn.
- Dice value is displayed beside the corresponding player's base.
- Board uses available viewport; no unnecessary vertical scroll in supported phone sizes.
- Portrait, landscape and tablet layouts do not overlap or clip the board, tokens or controls.
- Tokens and hit targets remain aligned at different screen sizes and font scales.
- Replace old tests that assert a single `ludo_roll_btn` with tests for all four controls and turn gating.

### Gameplay/AI tests
- Computer delay samples always stay inside configured bounds.
- Injected random source produces deterministic tests.
- Roll and token selection happen in the correct order.
- AI job cancels on reset/restart/disposal and cannot mutate a later session.
- No duplicate roll/move under rapid taps or stale coroutine completion.
- Capture, safe-square, extra-turn, no-legal-move and game-finished paths remain correct.
- Reduced-motion mode shortens animation without eliminating reasonable AI decision pacing.
- Persistence round-trip preserves board, dice, turn, players and phase.

### Regression
- Run all existing Ludo engine, AI, UI and persistence tests.
- Run the full project unit-test suite and relevant Android UI/instrumentation tests available in CI.
- Verify build and lint. Report exact commands and outcomes; never claim a test passed if it was not run.

## 8. Implementation sequence

1. Map current UI state to engine state and document the existing board coordinate mapping.
2. Refactor board geometry into one responsive source of truth.
3. Rebuild the screen composition around the full-size board and four player-adjacent dice zones.
4. Add active-player turn gating and accessibility semantics.
5. Add randomized, cancellable AI decision pacing with test injection.
6. Polish dice/token/feedback animations without changing rules.
7. Update tests and run regression suite.
8. Compare screenshots on portrait and landscape against the selected Design 1 and familiar commercial Ludo layouts; correct proportions, spacing and clipping.

## 9. Definition of done

- Looks recognizably like a real four-player Ludo game at first glance.
- Four player bases and four corresponding dice controls are visible and correctly positioned.
- Board occupies most of the usable screen without avoidable scrolling or empty space.
- Computer turns are paced naturally and vary between turns.
- Human interaction, legal moves, persistence and game rules remain correct.
- Tests prove control gating, responsive layout, AI delay bounds and cancellation.
- No unrelated LAN FileBox features, navigation, storage, WhatsApp, browser, chess or release configuration are changed.

## 3.4 Realistic 3D dice — mandatory visual and motion treatment

The dice must look and behave like physical dice in a polished mobile Ludo game. Do not render a flat square containing static dots, a Unicode die character, or a number that simply swaps instantly.

**Resting appearance**
- Render a rounded 3D cube with visible front and side faces, believable thickness, soft bevelled edges, subtle material highlights, ambient occlusion and a soft contact shadow.
- Use a clean, high-contrast die material (warm white or ivory) with inset circular pips. Pips must be correctly arranged for values 1–6, evenly spaced, circular and consistently sized.
- Use a player-colour accent only for the rim, glow or surrounding control; keep pips dark and readable. The die face must remain legible at phone size.
- Give the die a stable perspective and consistent lighting. Avoid a flat card, emoji, glossy overexposure or excessive glow.
- The visible top/front face must match the actual committed dice result. Never display a random decorative face that differs from engine state.

**Roll animation**
- On a valid roll request, animate the same 3D die through a short, believable tumble (target about 650–950 ms): quick acceleration, several changing orientations, slight deceleration and a clean settle.
- Rotate on both X and Y axes with perspective; include small controlled translation/bounce and a soft shadow that changes subtly with height. Avoid endless spinning, excessive bounce, teleporting, or motion that obscures the result.
- During the tumble, show intermediate faces only as animation. When the animation settles, display the exact value returned by the existing Ludo engine.
- The result must be generated/committed by the rules engine once. Animation must consume that result; it must never roll its own random number or alter game state.
- Disable the active roll control while the roll is resolving. Ignore duplicate taps and stale animation completions.
- Use the same dice component and animation behaviour for all four player controls, with the active player's die emphasized and inactive dice visibly disabled.
- For computer turns, show a brief anticipation pause before the tumble. The computer's decision delay and the die animation duration are separate timing phases.
- Respect reduced-motion settings by using a short flip/fade or minimal rotation while still showing the correct final result. Do not remove the readable result or make computer decision pacing instant.
- If the platform renderer cannot produce a true 3D cube efficiently, implement a convincing perspective 2.5D cube with layered faces and controlled rotation. Prefer native Compose graphics/animation primitives already in the project; do not add a heavy dependency for this effect.

**Dice acceptance tests**
- Verify all six faces/pip layouts are correct.
- Verify final visible face always equals the engine's committed roll value.
- Verify no extra roll is generated by animation or rapid taps.
- Verify animation finishes and controls recover after success, cancellation, reset and screen disposal.
- Verify reduced-motion mode remains understandable and the die remains readable.

