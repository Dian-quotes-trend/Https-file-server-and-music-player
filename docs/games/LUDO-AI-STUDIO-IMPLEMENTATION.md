# AI Studio Implementation Brief — LAN FileBox Ludo

> **Objective:** Implement the polished, realistic Ludo screen shown in the supplied visual reference, and make dice rolls feel like physical dice in a commercial mobile Ludo game.
>
> **Implementation owner:** Google AI Studio.
>
> **Important:** This is an implementation brief, not permission to change unrelated LAN FileBox features. The visual reference image must be attached to the AI Studio prompt as an image. Treat that image as the primary visual target; this Markdown file defines the implementation and behaviour.

## 1. Read these files first

Read the current repository versions before making changes:

1. `ludo.md` — authoritative game rules and expected gameplay.
2. `docs/games/LUDO-DESIGN-1-UI-SPEC.md` — selected Design 1 visual direction.
3. `docs/games/LUDO-REALISM-UI-AND-AI-REPAIR.md` — detailed layout, interaction, AI pacing, dice animation and test requirements.
4. Existing Ludo implementation and tests listed in the repair document.

Do not replace existing rules or build a second game engine. Inspect the current main branch and adapt the existing implementation.

## 2. Visual reference is the acceptance target

Use the attached reference image to reproduce the intended screen as closely as practical. Do not merely create a screen that is generally “Ludo themed”.

Match the reference's:
- Portrait mobile composition and overall proportions.
- Deep navy background and clean, modern game styling.
- Four player areas in their respective corners, with distinct red, green, yellow and blue identities.
- Large, traditional four-colour Ludo board occupying most of the usable screen.
- Four home bases, four tokens per base, cross-shaped track, coloured home lanes, safe cells and central finish.
- Player labels, human/computer indicators and compact token status.
- One dedicated dice/roll control adjacent to each player's base.
- Comfortable spacing, rounded surfaces, visual hierarchy, typography, shadows and restrained highlights.

The screenshot is a visual target, not a source of game-state values. All displayed names, dice results, token positions and turn status must come from the real app state.

## 3. Required screen composition

### 3.1 Board

- Use the existing engine's exact track mapping and legal movement logic.
- Keep a recognizable traditional 15×15 Ludo geometry or an equivalent coordinate model.
- Show four corner home yards, outer track, four home lanes, safe cells, start cells and centre finish.
- Render four distinct tokens in each home yard.
- Use a single geometry source for drawing, token hit-testing, accessibility bounds and animation paths.
- Scale the board from available window constraints. Do not cap it at an unnecessarily small fixed width.
- Make the board the visual centrepiece and use most of the available viewport.
- Avoid unnecessary vertical scrolling during normal play.
- Support portrait and landscape layouts without clipping, overlap or tiny controls.

### 3.2 Four player controls

- Render four separate player panels/control zones adjacent to the corresponding board bases.
- Each panel shows player colour/name, human or computer status, token summary and its own die.
- All four dice remain visible, but only the current player's control is enabled.
- The active control must invoke the existing engine roll action exactly once.
- Disable repeat taps while rolling, resolving or animating.
- Show the correct player's most recent result; do not copy one player's dice value into another player's display.
- Use touch targets of approximately 48dp or larger and meaningful accessibility labels.
- Keep the controls visually integrated with the board, not in one detached global action card below it.

## 4. Realistic physical dice

A static square with dots or a Unicode dice character is not acceptable.

### 4.1 Dice appearance

Build a reusable dice component shared by all four player panels.

- Rounded 3D cube with visible front and side faces.
- Warm white/ivory material, subtle bevels, believable thickness and soft contact shadow.
- Correctly placed circular inset pips for values 1 through 6.
- Consistent perspective and lighting.
- Player-colour accent may be used around the die or as a subtle glow, but keep the pips high-contrast and readable.
- Avoid excessive gloss, neon glow, flat-card appearance or emoji styling.
- The final visible face must represent the actual committed engine result.

If efficient true 3D rendering is not available, use a convincing perspective 2.5D implementation with layered faces, shadows and controlled X/Y rotation. Prefer existing Compose graphics and animation APIs; do not add a large rendering dependency just for dice.

### 4.2 Roll sequence

1. User taps the active player's die/control, or the computer's turn begins.
2. Validate the request against the existing game state and active player.
3. Call the existing engine once and obtain its committed result.
4. Animate the die for approximately 650–950 ms: quick acceleration, several changing orientations, subtle bounce/translation, deceleration and a clean settle.
5. Reveal and hold the exact engine result.
6. Continue the existing legal-move/turn flow.

The animation must never generate or modify the dice result. Intermediate faces are visual only. Prevent duplicate engine calls from rapid taps or animation callbacks.

Computer decision delay and dice animation duration are separate phases. Show a short “Computer thinking…” status before the computer rolls.

Reduced-motion mode should use a shorter, restrained flip/fade or minimal rotation, while preserving a clear result and reasonable computer thinking time.

### 4.3 Dice correctness tests

- Verify pip layouts for all six values.
- Verify the settled face always equals the engine result.
- Verify one tap causes no more than one roll.
- Verify animation and controls recover after success, cancellation, reset and screen disposal.
- Verify reduced-motion mode remains readable and functional.

## 5. Natural computer-player behaviour

Implement bounded random decision delays, not the same fixed delay every turn:

| Computer action | Target delay |
|---|---:|
| Think before rolling | 800–1,500 ms |
| Think before selecting a token | 600–1,400 ms |
| Pause after capture/entering home | 350–700 ms |
| Pause after finishing a token | 450–850 ms |

- Show “Computer thinking…” immediately.
- Use an injectable random source or deterministic test seam.
- Keep decision delay separate from token animation time.
- Reduced motion must not make the computer play instantly.
- Cancel stale AI jobs on reset, restart, exit, restore/load, player configuration changes and disposal.
- Before acting, verify the same session, turn, active player and expected phase are still current.
- Never allow a delayed action from an earlier turn to mutate a new game.

## 6. Preserve game correctness and existing app functionality

- Treat `ludo.md` as authoritative for all rules, including entering from base, sixes, extra turns, three-six rule, captures, safe cells, blockades, exact finish and win conditions.
- Keep engine-owned legal move validation and turn progression.
- Preserve save/restore compatibility and existing game settings.
- Preserve player order, colours and human/computer assignments.
- Do not fake dice outcomes, token moves, turn completion or AI success.
- Do not modify unrelated browser, file server, music, WhatsApp, chess, storage, navigation, signing, release or build configuration.

## 7. Implementation and verification process

1. Inspect the current Ludo source, engine, state model and tests.
2. Map the existing game state to the reference screen; identify layout differences.
3. Implement the responsive board and four player-adjacent dice controls.
4. Implement the reusable 3D/2.5D dice and engine-driven roll animation.
5. Implement randomized, cancellable computer decision pacing.
6. Preserve existing rules and persistence.
7. Update UI, engine, AI and persistence tests.
8. Build the Android app and run relevant tests/lint.
9. Capture portrait and landscape screenshots and compare them against the attached reference.
10. Fix visible differences, clipping, spacing, incorrect dice faces and interaction defects before reporting completion.

Do not report a successful build or passing tests unless the commands were actually run and their results verified. If a test cannot run in the AI Studio environment, state exactly which test was not run and why.

## 8. Definition of done

- The implemented screen closely matches the supplied visual reference, not merely the general Ludo theme.
- The board is large and balanced on a phone screen.
- Four player-specific dice controls are positioned beside their respective bases.
- Dice look dimensional and roll with convincing physical motion.
- Final dice values always match the engine's committed results.
- Computer turns have natural, variable pauses and visible movement.
- All game rules, legal moves, persistence and turn progression remain correct.
- Portrait and landscape layouts are usable and free of overlap/clipping.
- Relevant tests and Android build results are reported accurately.
- No unrelated LAN FileBox functionality is changed.
