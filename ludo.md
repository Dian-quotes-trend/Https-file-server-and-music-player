# LAN FileBox Ludo — AI Studio Implementation Specification

> **Purpose:** Add a complete, polished Ludo game to the existing **Games** tab alongside the existing Chess game. This is an implementation contract for Google AI Studio or another coding agent working in this repository.
>
> **Scope:** Implement Ludo for **2, 3, or 4 local players** on the same device, with complete turn-based rules, a responsive board, sound effects, accessible controls, and reliable game-state handling.
>
> **Important:** Chess already exists. Preserve it and its current behavior. Add Ludo as a separate game entry and screen; do not replace, rewrite, or visually break Chess.

---

## 1. Product requirements

1. Add a **Ludo** game card/entry in the existing Games tab, next to the existing Chess entry.
2. Support 2, 3, and 4 human players in local pass-and-play mode on one device.
3. Each player controls four tokens. Use the four standard colors: Red, Green, Yellow, and Blue.
4. Provide a complete Ludo board, animated dice, selectable tokens, turn indicator, player status, move feedback, sound effects, rules/help, pause/resume where appropriate, and a new-game flow.
5. Work offline after the app is installed. Do not require a remote server, account, network connection, or third-party game service.
6. Keep game logic separate from UI rendering. All moves must be validated by the rules engine; never allow the UI to invent or force a move.
7. Match the existing LAN FileBox visual language and navigation. Do not introduce a second Games tab or duplicate Chess.
8. Make the board usable on small Android phones and tablets, in portrait and landscape where the existing screen supports it.

## 2. Repository-first implementation rules

Before editing:

- Inspect the current Games tab, Chess entry point, navigation, screen/view model patterns, themes, resource conventions, persistence utilities, and test setup.
- Identify whether the existing Games UI is native Android, a WebView, or a combination. Integrate Ludo using the same established architecture rather than creating a parallel app or unrelated framework.
- Read `chess.md` and preserve the Chess implementation and its entry point.
- Reuse existing shared components only where they genuinely fit. Keep Ludo-specific state and rules isolated.
- Check current min/target SDK, language level, WebView compatibility requirements, and asset packaging before choosing APIs.
- Do not change Gradle/AGP, signing configuration, package ID, versioning, permissions, or unrelated application modules for this feature.
- Do not add a network dependency or download sound files at runtime.
- Do not overwrite user data, WhatsApp credentials, engine state, or other app storage.

If the existing Games tab is not found where expected, trace the current navigation from the actual app entry point. Do not create a disconnected demo screen and claim the feature is integrated.

## 3. Game modes and setup

### Player count

Offer exactly these local player-count choices:

- 2 players
- 3 players
- 4 players

For fewer than four players, use the standard opposite-corner layout for two players (Red vs Yellow) and leave one corner unused for three players according to the board layout. Use a deterministic documented seat/color mapping; do not randomly change colors after a game begins.

### Player setup

- Allow each player to enter a short display name (sensible defaults such as Player 1, Player 2, etc.).
- Assign each player one unique color and four matching tokens.
- Provide a clear ready/start action.
- Optionally allow the first player to be selected by an initial roll: each participant rolls once, highest result starts, ties are rerolled among tied players. If this setup flow is omitted, start with the first active seat and document that choice.
- The turn order follows the board's clockwise player order, skipping inactive seats.
- This is local hot-seat play: show a brief hand-over/privacy prompt between players, but do not hide or reset the board state.
- No online multiplayer, matchmaking, chat, accounts, or remote synchronization is required for this release.

## 4. Board and token model

Implement a standard four-color Ludo board:

- One shared outer circuit of **52 track spaces**.
- Four colored home lanes, each with **six positions including the final center/home position** (or an equivalent internally documented 5-step lane plus finish cell).
- Four colored yards/bases, each holding four tokens before entry.
- Four distinct start spaces, one per color.
- Marked safe spaces, including each player's start square and the board's standard star/safe squares.
- A center finish area with a distinct visual representation for all four colors.
- Four tokens per player; total maximum of 16 tokens.

Represent positions logically, not as screen pixels. Suggested model:

- `yard`: token has not entered the shared track.
- `track`: token has a progress index from 0 through 51 relative to its own start position.
- `homeLane`: token has entered its owner's private lane and has a lane progress index.
- `finished`: token has reached the center and cannot move again.

Each token must have a stable ID, owner/color, and position. The board renderer maps logical positions to visual cells. Do not store pixel coordinates as game state.

Define and document one canonical mapping from each color's progress index to the 52 shared track cells. The mapping must be tested for all four colors, including wrap-around at index 51 → 0 and the exact transition into that color's home lane. Opponents must never enter another color's home lane.

For stacked tokens, render every token distinctly (offset/cluster them inside the same cell); never make tokens disappear beneath one another.

## 5. Canonical rules for this implementation

Use the following consistent standard rules as the default. Do not silently mix house-rule variants.

### 5.1 Entering the board

- All four tokens begin in their owner's yard.
- A player must roll a **6** to bring a token from the yard onto that player's start space.
- A token entering from the yard consumes the six; it is placed on the start cell and does not also move six spaces.
- A player may choose any eligible yard token when a six is rolled.
- If the player has no token on the track and does not roll a six, the turn ends.
- If a six is rolled and at least one legal action exists, the player receives the normal extra roll after completing the chosen action.

### 5.2 Moving on the shared track

- Tokens travel clockwise.
- A token moves exactly the die value.
- A token completes the shared circuit relative to its own start before entering its own colored home lane.
- Calculate the destination before applying a move. Reject moves that overshoot the final home position.
- A token already in the home lane may move only within that lane and must reach the center with an exact roll.
- Finished tokens cannot be selected or moved.
- If any legal move exists, the player must choose one. Do not silently skip a legal move.
- If no legal move exists, show a clear “No valid moves” message and advance the turn according to the extra-roll rules.

### 5.3 Captures

- Landing exactly on an opponent's single token on a capturable shared-track cell sends that opponent token back to its yard.
- A captured token must roll a six to re-enter.
- A token on a safe cell cannot be captured.
- Tokens in home lanes and at home are always safe.
- Landing on a cell containing multiple opponent tokens is not a capture opportunity: it is a blockade and the move is illegal.
- Captures do not grant an extra roll in this specification. Only a six grants an extra roll. Keep this rule consistent in the UI and tests.

### 5.4 Safe spaces and blockades

- Start cells and the board's marked star cells are safe.
- A token on a safe cell cannot be captured.
- Two or more same-color tokens on one shared-track cell form a blockade.
- Opponents cannot land on or pass through an opponent blockade.
- A move is illegal if any intermediate cell or destination would violate blockade rules.
- Same-color tokens may share a cell and form a blockade. Define the same-color stacking behavior consistently and test it.
- Do not allow a token to pass through a blockade just because the animation can visually draw the path.

### 5.5 Extra turns and consecutive sixes

- A six grants another roll after the selected move has completed.
- Track consecutive sixes for the current turn.
- On the **third consecutive six**, the current turn ends immediately; the third six is forfeited and cannot move a token.
- Reset the consecutive-six counter when the turn changes.
- A non-six ends the extra-roll chain after its move and passes control to the next active player, unless the game has ended.
- If a six is rolled but there is no legal action, handle the extra roll consistently: allow the player to roll again because the six was rolled, while still preventing an illegal token move. Add tests for this edge case.

### 5.6 Winning and finishing

- A token enters the center only with an exact roll.
- The first player to get all four tokens home wins.
- Once a winner exists, stop accepting dice rolls and token selections.
- Display the winner clearly and offer **Play Again** and **Back to Games**.
- For 3- and 4-player games, optionally allow the remaining players to continue for placement positions; if supported, label the winner and rankings clearly. Otherwise end the match immediately after the first winner. Do not leave the game in an ambiguous half-finished state.

## 6. Turn and game state machine

Use a single authoritative game state. Suggested phases:

- `setup`
- `waitingForRoll`
- `rolling`
- `awaitingTokenSelection`
- `movingToken`
- `turnTransition`
- `gameOver`
- `paused`

Suggested state fields:

- game ID and rules version
- player count and ordered player records
- active player index
- token positions for every player
- current die value (nullable when no roll is active)
- consecutive six count
- legal token IDs for the current roll
- last move and capture result
- move history / event log
- winner and optional finishing order
- sound enabled flag
- phase and timestamps if needed for persistence

### State transition requirements

1. A dice roll is accepted only in `waitingForRoll`.
2. Generate a die value from an injectable random source (1–6). Production uses a fair random generator; tests use a deterministic fake.
3. After rolling, calculate all legal token actions from the rules engine.
4. If there are legal actions, enter `awaitingTokenSelection`.
5. If there are no legal actions, show the reason and resolve the turn/extra roll without waiting forever for user input.
6. A token selection is accepted only if it is in the current legal-action list.
7. Apply the move atomically, including capture, home entry, finish, and win detection.
8. Prevent double taps, repeated rolls, duplicate moves, and animation callbacks from applying a move twice.
9. Do not advance to the next turn until the move animation and state commit have completed. The committed game state must remain correct if an animation is interrupted.
10. Disable all gameplay input while the state is in an incompatible phase.
11. Provide undo only if it can restore the complete previous state, including dice, turn, token positions, capture, consecutive six count, and move history. If undo is not implemented, do not show a nonfunctional undo button.
12. A restart must create a clean new game and ask for confirmation if a game is already in progress.

The rules engine should be pure/testable where practical. Keep random dice generation, persistence, sound playback, and rendering outside the core move-validation functions.

## 7. Dice behavior and animation

- Render a recognizable six-sided die with face values 1–6.
- The Roll button must be prominent and clearly show whose turn it is.
- Animate the die briefly when rolled, then settle on the actual generated value.
- Never display a decorative random animation result that differs from the committed game result.
- Use a short, smooth animation that performs well on low-end Android devices.
- Respect reduced-motion/accessibility settings where available.
- Ignore additional roll taps while a roll or move is being resolved.
- Show the last roll and any extra-roll state clearly.

## 8. Sound design

Provide sound effects during play, with a visible sound toggle in the game UI and a persisted user preference.

Required sound events:

- Dice roll / dice settle
- Token movement (subtle tick or step)
- Token enters from yard
- Capture
- Token reaches home
- Player turn changes
- Victory / game finished
- Invalid action feedback (optional, subtle)

Sound requirements:

- Package short, royalty-safe/original audio assets locally in the app. Do not hotlink or download sound files at runtime.
- Keep files small and compressed appropriately. Avoid long music tracks; short effects are sufficient.
- Preload/cache audio when the game opens where the existing architecture permits.
- Prevent overlapping audio from becoming noisy. Throttle repeated movement sounds and stop obsolete effects when leaving the screen.
- Add a sound on/off toggle. When off, no game sound should play; the visual game must remain fully functional.
- Respect Android audio focus and app lifecycle. Release audio resources when the screen is destroyed or the game is closed.
- If the existing screen is a WebView, use locally packaged audio and test the WebView's user-gesture/autoplay restrictions. Start audio only after an explicit user action such as tapping Start or Roll.
- Provide a graceful silent fallback if audio initialization or playback fails. A sound failure must never crash the game.
- Do not use copyrighted game sounds, music, or assets copied from another Ludo app.

## 9. UI / UX specification

### Games tab

- Add a polished Ludo card beside Chess.
- Include a simple Ludo icon/illustration, title, short description (“Classic Ludo · 2–4 players”), and Play action.
- Preserve the Chess card, layout, navigation, and existing game state.
- The Ludo card must open the real integrated game screen, not a placeholder.

### Setup screen

- Show the Ludo title and short objective.
- Player count selector: 2 / 3 / 4.
- Player name fields with defaults.
- Display assigned colors and seat order.
- Start Game button.
- Rules/help link or expandable section.
- Sound preference control.

### Gameplay screen

- Header: game title, active player/color, turn number if useful, sound toggle, pause/menu.
- Board: square, centered, crisp, legible, and scaled to available screen width. Preserve a 1:1 board aspect ratio.
- Place the four bases in their correct corners, with a visually clear 52-cell outer path, colored home lanes, safe stars, and central home.
- Token shapes must be distinguishable even without color (number, letter, or subtle pattern).
- Clearly highlight only tokens that are legal to move after a roll. Provide a visible selected/pressed state.
- Dice and Roll button should remain easy to reach without covering the board.
- Player strip/list should show color, name, remaining tokens, finished tokens, and whose turn it is.
- Show concise contextual messages: “Roll a 6 to enter”, “Choose a token”, “No valid moves”, “Extra roll”, “Captured!”, “Token home”, and winner state.
- Use responsive layout: board first on narrow portrait screens; controls/player status below or in a compact panel. On wider screens, controls can sit beside the board.
- Avoid horizontal scrolling and clipped controls.
- Support Android back navigation and return to Games without corrupting a saved match.
- Use touch targets of comfortable size (prefer at least 48dp for native controls).
- Include TalkBack/content descriptions for tokens, die, buttons, active player, and board status. Do not rely on color alone.

### Visual style

- Follow LAN FileBox's current theme and typography. Keep the game colorful and friendly but not childish or visually cluttered.
- Use distinct, accessible red, green, yellow, and blue tokens with sufficient contrast.
- Use subtle elevation, borders, and motion to clarify hierarchy; avoid excessive gradients, glow, or distracting animation.
- Board geometry and token hit areas must remain accurate at all supported sizes.

## 10. Persistence and lifecycle

- Save an in-progress game locally so accidental navigation or process recreation does not silently destroy it.
- Restore only a valid game state with a supported rules version. Validate restored token positions, player count, active player, phase, and winner before using it.
- If a saved state is corrupt or from an unsupported schema, show a safe recovery option to start a new game; never crash or enter an impossible state.
- Do not persist transient animation state or audio playback state.
- Persist the sound preference independently from an individual match.
- Pause animations and release audio when the app backgrounds. On resume, restore the committed game state and present the correct active player.
- Do not allow lifecycle callbacks to commit a move twice.

## 11. Accessibility, performance, and compatibility

- Keep interactions responsive on low-memory and lower-end Android devices.
- Avoid a continuously running animation loop when the screen is idle.
- Use efficient board rendering; update only affected cells/tokens where practical.
- Support portrait and landscape without distorting the board.
- Respect system font scaling without clipping essential controls.
- Provide text labels and screen-reader descriptions for all important actions.
- Ensure dice results and turn messages are not communicated by color or sound alone.
- If the existing Games/Chess web surface must remain compatible with older WebViews or iPad 2 Safari, use the same compatibility baseline: ES5 JavaScript and CSS2-compatible layout for that surface. Avoid requiring modern syntax/APIs without a tested fallback. For native Android UI, follow the project's existing SDK/language constraints instead.

## 12. Error handling and anti-cheat correctness

- The rules engine is the source of truth. UI highlights are advisory only; validate every requested move again before committing it.
- Never trust a token ID, die value, or destination supplied by an animation callback.
- Handle rapid taps, stale callbacks, screen rotation, app backgrounding, and restored games.
- Never let a player move another player's token.
- Never allow a token to leave the yard without a six.
- Never allow an overshoot of home.
- Never capture on a safe cell or through an opponent blockade.
- Never move a finished token.
- Never roll when it is not the active player's roll phase.
- Surface recoverable errors with a clear message; do not silently reset the match.

## 13. Testing requirements

Add automated tests using the repository's existing test framework. Keep the rules engine testable without launching the full Android UI.

### Rules engine tests

- New game creates four tokens per active player in the correct yards.
- 2-, 3-, and 4-player configurations have correct active seats and colors.
- A token cannot leave the yard on 1–5.
- A token enters on a six at its owner's correct start cell.
- A six grants an extra roll.
- Three consecutive sixes forfeit the third roll and end the turn.
- No legal move resolves the turn without hanging.
- Track movement is clockwise for all four colors.
- Track index wraps correctly for all colors.
- Each color enters only its own home lane.
- Exact roll is required to finish; overshoots are rejected.
- Finished tokens cannot move.
- Landing on an opponent's unprotected single token captures it and returns it to the yard.
- Safe cells prevent captures.
- Opponent blockades cannot be landed on or crossed.
- Same-color stacking/blockade behavior is correct.
- A player wins only when all four tokens are home.
- Once a winner exists, no additional roll or move can be committed.
- Random generator can be replaced by deterministic test rolls.
- Invalid player, token, phase, and stale-action inputs are rejected.

### UI / lifecycle / audio tests

- Ludo opens from the Games tab and Chess still opens and works unchanged.
- Setup correctly creates 2-, 3-, and 4-player games.
- Only legal tokens are selectable after a roll.
- Double taps cannot apply two moves or two rolls.
- Dice animation settles on the committed die result.
- Capture, entry, movement, home, turn, and victory sounds are triggered by the correct events.
- Sound toggle silences all effects and persists after reopening.
- Audio failure does not crash gameplay.
- App background/foreground and screen recreation preserve the committed state.
- Board fits narrow portrait and landscape layouts without clipping.
- Screen-reader labels identify the die, tokens, players, and controls.

### Manual acceptance test

1. Open Games and confirm Chess and Ludo both appear.
2. Open Chess and verify its current functionality is unchanged.
3. Start a 2-player game; play until one token enters, moves, is captured, and reaches home.
4. Verify safe squares and blockade rules with actual moves.
5. Verify six grants an extra roll and the third consecutive six ends the turn as specified.
6. Verify an exact roll is required to finish.
7. Repeat setup for 3 and 4 players and confirm turn order skips unused seats.
8. Toggle sound off and on; verify each sound event and silent fallback.
9. Background and reopen the app during a match; confirm state restoration.
10. Finish a game and verify the winner screen, Play Again, and Back to Games.
11. Reopen Chess and confirm it remains intact.

## 14. Implementation sequence

Implement in small, reviewable phases:

**Phase A — Repository audit**
- Trace Games tab and Chess navigation.
- Identify architecture, UI toolkit, persistence, test framework, and compatibility baseline.
- Report exact files to be changed before broad refactoring.

**Phase B — Pure Ludo rules engine**
- Implement player setup, 52-cell track mapping, home lanes, legal move generation, dice/turn state machine, captures, safe cells, blockades, six rules, and victory.
- Add deterministic unit tests before UI work.

**Phase C — Board and gameplay UI**
- Implement board rendering and touch selection.
- Add legal-move highlights, dice, turn/player indicators, contextual feedback, and responsive layout.
- Integrate as a new Games entry without changing Chess.

**Phase D — Sound and persistence**
- Add local sound assets and sound toggle.
- Add save/restore with schema validation and lifecycle-safe transitions.

**Phase E — Regression and release checks**
- Run all existing tests plus new Ludo tests.
- Build the Android app using the repository's existing workflow and permanent release signing configuration.
- Confirm no changes to package identity, signing key, WhatsApp authentication, or unrelated features.
- Test on a real Android device at small-screen dimensions.
- Do not call the feature complete until the manual acceptance test passes.

## 15. Explicit non-goals and preservation rules

- Do not rewrite or remove Chess.
- Do not replace the Games tab or create duplicate game navigation.
- Do not add online multiplayer, remote game servers, accounts, chat, ads, or in-app purchases.
- Do not download assets at runtime.
- Do not add unnecessary permissions.
- Do not alter WhatsApp/Baileys code, authentication, services, SSE, proxy, or storage.
- Do not change app signing, package ID, build system, or unrelated features.
- Do not claim Ludo is implemented merely because the card or a static board is visible. It is complete only when the rules engine, gameplay, sound, persistence, tests, and acceptance checks work.

---

## Definition of done

Ludo is successfully integrated when a user can open it from the existing Games tab, configure 2–4 local players, play a complete rule-correct match with all 16 possible tokens, hear and control sound effects, leave and resume safely, and finish with a clear winner screen—while the existing Chess game and all unrelated LAN FileBox features continue working.
