# LAN FileBox Ludo — Design 1 UI and Full-Screen Mobile Implementation

> **Selected design:** Design 1 — Modern & Clean.  
> **Purpose:** Companion UI/implementation specification for the complete Ludo rules and gameplay contract in the repository-root `ludo.md`.  
> **Scope:** Implement a polished, responsive, full-screen immersive mobile Ludo game in the existing LAN FileBox Games area, alongside the existing Chess game.

This document supplements `ludo.md`; it does not replace it. If a visual instruction appears to conflict with a game rule, `ludo.md` governs game behaviour. Preserve the existing app architecture and all unrelated features.

## 1. Mandatory repository-first workflow

Before editing code:

1. Inspect the actual repository, current Games tab, Chess entry point, navigation, UI framework, themes, persistence utilities, audio patterns and test framework.
2. Determine whether the existing Games interface is native Android, WebView-based or mixed. Integrate Ludo using the existing architecture and compatibility baseline.
3. Read the complete root `ludo.md`; it is authoritative for rules, AI, state transitions, persistence, sound and test requirements.
4. Identify the exact files to add and modify and report the plan before broad changes.
5. Reuse existing components only where they fit. Keep Ludo rules and state isolated from Chess.
6. Do not create a disconnected demo or duplicate Games tab.

Never modify Chess gameplay, board, engine or navigation; WhatsApp/Baileys code, authentication, services, proxy or stored sessions; file-server functionality; package ID; signing configuration; unrelated build settings; or existing user data. Do not add network dependencies, remote game services, unnecessary permissions or runtime asset downloads.

## 2. Design 1 visual system

Build a professional, modern, clean navy-blue game interface. The board is the main visual element. Use the same design language across setup, gameplay, pause, rules and victory screens.

Suggested centralized design tokens:

| Token | Value |
|---|---|
| Main background | `#071A3D` |
| Secondary background | `#0B2450` |
| Elevated panel | `#102F63` |
| Card background | `#153B75` |
| Primary blue | `#1677FF` |
| Highlight blue | `#35A0FF` |
| Main text | `#FFFFFF` |
| Secondary text | `#B9C9E5` |
| Border | `#294D80` |
| Red player | `#F04452` |
| Green player | `#18B95A` |
| Yellow player | `#F6C644` |
| Blue player | `#2685F5` |

Centralize colours, typography, spacing, radii, elevation and animation timings in theme tokens. Maintain accessible contrast. Use rounded panels, subtle elevation, consistent icon sizing, restrained shadows and clear hierarchy. Avoid excessive gradients, glow, visual clutter and childish/cartoon styling. Player colours must remain consistent across bases, tokens, panels, highlights and status indicators.

## 3. Full-screen immersive (FSI) mobile experience

The gameplay screen must feel like a dedicated mobile game, not a settings page.

- Use available screen space efficiently and support immersive/full-screen presentation through the existing Android host integration.
- Handle status-bar, navigation-bar, gesture and display-cutout insets correctly.
- Keep essential controls out of system gesture areas and camera cutouts.
- Restore system UI correctly when leaving the game; do not permanently suppress Android navigation or safety gestures.
- Support portrait and landscape, different densities and aspect ratios, small phones and tablets.
- Respect system font scaling without clipping essential controls.
- Handle Android back navigation and lifecycle transitions without losing committed game state.
- If WebView-based, native host code must manage Android system bars; CSS alone is not sufficient.

### Portrait layout

Use this order where space permits:

1. Compact header.
2. Active-player/turn indicator.
3. Large square Ludo board.
4. Compact player status strip.
5. Dice and primary action area.
6. Secondary actions such as pause/menu/rules.

Give the board the largest practical share of the screen. Keep the dice/action area reachable and never overlay it on top of the board. If vertical space is limited, compact secondary elements before making the board unusably small. Avoid unnecessary scrolling during active play.

### Landscape layout

Keep the board square and centered, with player information and dice controls in side panels where space permits. Keep all active player identities visible. Never stretch the board to fill a rectangular area. Preserve the same interaction model and visual language as portrait.

### Touch behaviour

- Prefer touch targets of at least 48dp for native controls.
- Make token hit areas slightly larger than visible token artwork where practical.
- Provide pressed, selected, legal, disabled and active states.
- Prevent accidental double taps and overlapping hit targets.
- Never communicate legality or turn ownership using colour alone.

## 4. Header

Create a compact header containing:

- Back navigation.
- Ludo/game identity.
- Active player's name and colour.
- Functional sound toggle.
- Functional game menu/pause control.

Do not let the header consume excessive vertical space. Back navigation must safely preserve the current committed match state and must not silently discard a game.

## 5. Board rendering

Implement a crisp, accurate, square four-corner Ludo board with:

- Red, green, yellow and blue home bases.
- Four tokens in each base.
- A 52-cell shared outer track.
- Four correctly mapped coloured home lanes.
- Correct safe/star cells and four start spaces.
- A clearly distinguished central finishing area.
- Clear cell borders and visual grouping.

### Geometry and rendering

- Use a logical 15×15 board grid or an equivalent precise coordinate model.
- Maintain a strict 1:1 board aspect ratio.
- Scale cells and token positions proportionally.
- Use vector/custom drawing or suitable components in the existing UI framework.
- Do not use a blurry stretched screenshot as the board.
- Map logical positions to visual cells; never store screen pixels as game state.
- Render stacked tokens distinctly using small offsets/clusters.
- Keep the board crisp across screen densities and sizes.

### Tokens

Tokens should have a polished circular body, subtle depth/shadow, center detail/number/symbol, consistent sizing and clearly distinguishable selected/legal states. Their visible position must always correspond to the committed logical position.

### Legal-move indication

After a roll, highlight only tokens that the rules engine says are legal. Use a restrained outline or pulse, show a clear selected state and display a concise instruction such as “Choose a token”. Remove highlights after the move or turn transition. Never make every token appear selectable.

## 6. Player panels and turn status

Each player panel must show:

- Player colour and avatar/icon.
- Display name.
- Human or Computer label.
- Remaining token count.
- Finished token count.
- Active-turn indicator.

Highlight the active player using a border/background treatment and a clear “YOUR TURN” or player-specific label. Keep panels compact; on narrow phones they must not consume more space than the board.

Computer seats must be clearly labelled. During AI turns show “Computer thinking…” with a subtle indicator, and disable human gameplay input until the AI action has been selected and validated. Do not show the thinking state on human turns.

## 7. Dice and action area

Place a prominent dice panel beneath the board in portrait mode. It must include a recognizable six-sided die, a large functional “ROLL DICE” button, active-player label and concise contextual message.

Supported messages include:

- “Roll a 6 to enter”
- “Choose a token”
- “No valid moves”
- “Extra roll”
- “Captured!”
- “Token home”
- “Computer thinking…”
- “You won!”

### Dice animation and button states

Animate the die briefly and settle on the actual value committed by the game engine. Never show a decorative result that differs from the real roll. Ignore additional taps while rolling or resolving a move.

The roll button must be enabled only when the current phase and active controller permit a roll. Disable it during dice animation, token movement, AI thinking, incompatible phases and after game over. Restore it only when the state machine allows another roll. A visually enabled control must never have an invalid/no-op action.

## 8. Functional game menu

Use a proper overlay or bottom sheet with:

- Resume game.
- Restart game.
- Rules / how to play.
- Sound toggle.
- Exit to Games.

Restart must request confirmation when a match is active. Exit must preserve the current committed state. Do not display inert menu items or placeholder controls.

## 9. Setup screen

Use the same navy-blue visual system. Provide:

- Ludo title and short objective.
- Player count: 2, 3 or 4.
- Player name fields.
- Assigned colour and seat order.
- Human/Computer selector for each seat.
- Easy, Normal and Hard difficulty when at least one computer is selected.
- One-tap “Play vs Computer” preset.
- Sound preference.
- Rules/help access.
- Prominent “START GAME” action.

Require at least one human player. Setup selections must construct the real game state. Hide AI difficulty controls when no computer seats are selected. Validate names, player count and controller assignments before starting.

## 10. Pause, victory and error states

### Pause

Show a clear overlay while preserving the board. Provide Resume, Restart and Exit. Suspend animations safely and invalidate pending AI work as required. Resuming must restore the correct player, phase and committed game state.

### Victory

Show the winner's identity and colour, a restrained celebration, final player status, “PLAY AGAIN” and “BACK TO GAMES”. Prevent all further rolls and moves after victory.

### Loading and recovery

Provide deliberate states for game initialization, restoring a saved match, AI thinking, recoverable errors and invalid-save recovery. Never display fake success or silently reset a match.

## 11. Animation system

Use one consistent, restrained animation language for:

- Dice roll and settle.
- Token movement along the actual route.
- Token entry from yard.
- Capture and return to yard.
- Home-lane movement.
- Token finishing.
- Active-player transitions.
- Legal-token highlights.
- Computer-thinking indicator.
- Victory celebration.

Animations must be driven by validated, committed game events. The game state must remain correct if animation is interrupted by backgrounding, rotation, navigation, process recreation, pause or restart. Animation callbacks must never commit a move twice. Keep durations short and smooth, avoid continuous idle loops and respect reduced-motion preferences where supported.

## 12. Sound

Follow the complete sound contract in `ludo.md`. Provide functional effects for dice, token movement, entry, capture, home, turn change and victory. Use locally packaged original or royalty-safe assets. Persist the sound preference, respect lifecycle/audio focus, prevent noisy overlapping playback and provide a silent fallback. Sound failure must never crash gameplay; sound must never be required to understand game state.

## 13. Rules engine and computer opponents

The root `ludo.md` is authoritative. Implement its complete rules, including 2–4 players, four tokens per player, 52-cell mapping, home lanes, six-to-enter, captures, safe squares, blockades, exact finishing, extra rolls, three consecutive sixes, win detection and Easy/Normal/Hard local AI.

The rules engine is the single source of truth. UI highlights are advisory only. Validate every action again before committing it. AI must use the same legal-action generator and state transition as humans, use fair dice, never cheat and never block the UI thread. Require at least one human seat. Cancel/invalidate stale AI work after pause, restart, restore or game over.

## 14. Architecture and implementation boundaries

Follow the repository's existing architecture. Separate these responsibilities, using project-appropriate names and file boundaries:

- **LudoRulesEngine:** legal actions, movement, captures, blockades, home entry, finishing and victory.
- **LudoGameState:** players, tokens, active seat, dice, phase, history and winner.
- **LudoAI:** difficulty policies, bounded evaluation, legal selection and safe fallback.
- **LudoBoardRenderer:** geometry, cells, bases, lanes, tokens and highlights.
- **LudoGameScreen:** layout, panels, dice controls, menus, messages and navigation.
- **LudoPersistence:** save/restore, schema validation and recovery.
- **LudoAudio:** local sound loading, playback, mute and lifecycle cleanup.

These are responsibility boundaries, not mandatory filenames. Keep rules independent of rendering, logical positions independent of pixels, and audio/persistence/randomness outside pure move-validation functions. Use immutable state updates or equivalent safe state management. Prevent concurrent rolls/moves, reject stale AI results, and avoid blocking the Android main thread.

If the current Games surface is WebView-based, preserve its existing compatibility baseline. Use ES5 JavaScript and CSS2-compatible techniques where the project requires legacy WebView support. Do not introduce unsupported syntax or APIs without a tested fallback.

## 15. Accessibility

Provide TalkBack/content descriptions for buttons, die, tokens (including owner and token identity), players and board status. Maintain readable contrast, scalable text, non-colour-only indicators, reduced-motion handling where supported and clear disabled-state feedback. Announce dice results and active-player changes accessibly.

## 16. Testing and acceptance

Do not declare completion based on a screenshot or static board.

### Visual acceptance

- Matches Design 1's navy-blue Modern & Clean appearance.
- Board is square, crisp and correctly proportioned.
- Four colours are distinct and consistently applied.
- No clipped controls, overlapping panels, board or dice.
- Portrait and landscape layouts work.
- Small phones remain usable.
- Insets, cutouts and gesture areas are respected.
- No unnecessary horizontal scrolling.

### Functional acceptance

- All setup controls work and create the selected match.
- 2-, 3- and 4-player games work.
- Human, computer and mixed seats work.
- All AI difficulty levels work.
- Dice display the actual committed result.
- Only legal tokens can move.
- Captures, safe cells and blockades work.
- Exact home finishing, extra rolls and three-six rule work.
- Victory prevents further input.
- Restart, exit, save and restore work safely.
- Sound toggle silences/restores all effects.
- Every visible button performs its advertised action.
- AI thinking state appears only on AI turns and clears correctly.

### Regression acceptance

- Existing Chess still opens and works unchanged.
- Existing Games navigation remains intact.
- No WhatsApp, file-server or unrelated feature regressions.
- No package identity, signing or unrelated build changes.
- All existing tests and new Ludo tests pass.

Use the automated rules, AI, lifecycle, audio and UI tests specified in `ludo.md`, then perform manual tests on a real Android device at small-screen dimensions.

## 17. Required implementation sequence

1. Audit the repository and report exact files to change.
2. Implement the rules engine and deterministic tests.
3. Implement the accurate board renderer.
4. Build the full-screen responsive Design 1 gameplay UI.
5. Connect every visible control to real game actions.
6. Implement and test computer opponents.
7. Add animations and sound.
8. Add persistence and lifecycle handling.
9. Run all automated and manual acceptance tests.
10. Report exact files changed, tests run, results and remaining issues.

Do not stop after a static mockup or screenshot. Do not claim the game is complete until it is genuinely playable and all acceptance checks pass.

## Definition of done

Ludo must match Design 1, operate as a full-screen immersive mobile game, support 2–4 human/computer players, enforce the complete rules in `ludo.md`, provide smooth animations and functional sound, save and restore matches, and work offline. Every visible control must work. No placeholder actions, fake game results, broken layouts or disconnected demo screens. Existing Chess and all unrelated LAN FileBox functionality must remain intact.
