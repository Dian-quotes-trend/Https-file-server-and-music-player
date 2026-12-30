# LAN FileBox Ludo — Premium 3D Board Implementation Specification

**Selected visual direction: Premium 3D (Style 3).**

This document is the implementation contract for the Ludo board and gameplay presentation. It supplements `ludo.md` and `LUDO-DESIGN-1-UI-SPEC.md`. Where this document describes visual treatment, it supersedes the earlier flat/modern-clean styling suggestions. The existing game engine, rules, state model, persistence schema, player order and board geometry remain authoritative and must not be redesigned.

## 1. Non-negotiable preservation rules

1. Keep the existing Jetpack Compose implementation and current Ludo screen/navigation entry point.
2. Keep the canonical 15×15 grid, 52-cell shared track, four home lanes, start indices, safe/star cells, home positions, token slot IDs and all coordinate mappings exactly as implemented by `LudoEngine` and `LudoBoardCanvas`.
3. Keep all game rules, dice outcomes, legal-move generation, capture rules, blockades, turn transitions, AI difficulty, persistence and saved-game compatibility unchanged except for the separately specified AI tie-breaking correction.
4. Do not replace the board with a screenshot, bitmap, WebView, external game, remote asset or downloaded model.
5. Do not change token positions in the domain model to match visual effects. Pixel positions are rendering-only.
6. Do not change Chess, WhatsApp, file-server, browser, signing, build workflow or unrelated app functionality.
7. The board must remain readable and usable at phone and tablet sizes, in portrait and landscape.

## 2. Design target

Create a premium tabletop Ludo board: a physical, slightly raised board with glossy coloured plastic tokens, softly bevelled track tiles, inset token sockets and realistic directional lighting. It should look like a polished physical board game photographed/rendered in a studio, not a neon arcade, flat vector diagram, cartoon illustration or cluttered 3D toy scene.

The board is the hero element. Keep the surrounding app shell dark navy so the lighter board and four player colours stand out. Use one consistent light source from the upper-left. Shadows must all fall down and to the lower-right. Avoid random gradients, excessive glow, noisy textures, glitter, thick decorative frames or large ornamental objects.

## 3. Exact colour tokens

Use these values as the single source of truth. Do not invent alternate shades in individual drawing functions.

| Role | Colour |
|---|---|
| App/game background | `#071A3D` |
| Secondary background | `#0B2450` |
| Raised panel | `#102F63` |
| Card surface | `#153B75` |
| Board outer rim | `#D8D5CE` |
| Board rim shadow | `#77736B` |
| Main board surface | `#F4F1E9` |
| Track tile | `#FFFEFA` |
| Track tile edge | `#D5D0C6` |
| Track inset/shadow | `#B8B1A5` |
| Red | `#F04452` |
| Red dark bevel | `#B4232F` |
| Red pale inset | `#FDE8EA` |
| Green | `#18B95A` |
| Green dark bevel | `#117A3B` |
| Green pale inset | `#E2F7EB` |
| Yellow | `#F6C644` |
| Yellow dark bevel | `#A16207` |
| Yellow pale inset | `#FEF6DC` |
| Blue | `#2685F5` |
| Blue dark bevel | `#1558AC` |
| Blue pale inset | `#E5F0FE` |
| Primary text | `#FFFFFF` |
| Secondary text | `#B9C9E5` |

The four player colours must remain identical across their yard, tokens, home lane, player panel, turn indicator and dice accent. Use the pale inset shade for the inner yard tray and the dark shade only for bevels/depth edges. Do not shift the hues.

## 4. Board proportions and physical construction

All measurements below are relative to the existing 15×15 cell size (`cell`). Preserve the existing square board and existing `LudoBoardGeometry` coordinate transform.

### 4.1 Outer board

- Maintain a strict 1:1 aspect ratio.
- Outer rim: approximately 0.28 cell thick, with a softly rounded outside corner (about 0.42 cell radius).
- Add a restrained lower-right contact shadow, offset approximately 0.10 cell, blur/softness equivalent to a subtle native shadow.
- Main surface: warm ivory, inset from the rim by 0.10 cell.
- Do not add perspective skew to the board itself; all 15×15 logical cell centres must remain aligned with engine coordinates.
- Board must not be cropped or stretched.

### 4.2 Four home bases

Keep each base in its existing 6×6 grid region and current colour/corner assignment.

Each base must have these visible layers, from bottom to top:

1. Soft contact shadow beneath the base.
2. Coloured raised base plate, with a subtle upper-left highlight and lower-right dark bevel.
3. Thin darker outer edge, not a thick black outline.
4. Pale, inset inner tray, centred in the existing base region.
5. Four round token sockets in a precise 2×2 arrangement.
6. Four physical tokens when the tokens are in the yard; otherwise show empty sockets.

The inset tray must have equal margins on all sides. The four socket centres must be symmetric and aligned on a square grid. Derive socket centres strictly from `LudoEngine.yardCoord`. The current authoritative yard slots are at adjacent grid cells (1.0-cell centre spacing), so do not apply the earlier 2.05-cell spacing suggestion or move the token slots. Use recessed socket wells approximately 0.72–0.78 cell in diameter, leaving a visible gap between neighbouring wells. Keep the four sockets symmetric and preserve the existing 2×2 slot mapping. Socket centres must be derived from the current base geometry; do not hard-code screen pixel coordinates.

Socket appearance:
- Outer recessed ring: pale player tint, approximately 0.08 cell wide.
- Inner well: slightly darker neutral/tinted fill.
- Inner highlight at upper-left and soft shadow at lower-right.
- No star, number or text inside empty sockets.
- A token seated in a socket must appear centred, not float above the socket.

### 4.3 Track cells and home lanes

- Preserve every current track-cell coordinate and home-lane coordinate.
- Track cells are warm-white, slightly raised tiles with a narrow bevel and small consistent gaps/edges.
- Use a top face with a very subtle vertical or diagonal ivory gradient; the tile side should be visibly darker than the top face.
- Track tile corner radius: approximately 0.10 cell. Avoid pill-shaped cells.
- Safe/star cells must remain in their exact logical locations. Draw a clean embossed star, clearly legible but not larger than the tile.
- Start cells use the correct player colour as an inset stripe or centre mark, not a new position or altered cell.
- Home-lane tiles use the relevant player's pale tint with a coloured raised centre detail.
- Do not let 3D bevels shrink the effective hit targets or shift token centres.

### 4.4 Centre finish

- Keep the existing four-colour centre triangles and exact centre geometry.
- Give the centre a shallow raised medallion/ring treatment, but do not cover the coloured finish triangles or alter their visible boundaries.
- Preserve all finished-token counts and their current data source.
- The centre should be visually strong but smaller/less prominent than the four home bases.

## 5. Token model and appearance

Tokens must look like solid, glossy, moulded game pieces, not flat circles.

For each token:
- Circular footprint; diameter approximately 0.78–0.86 cell on the shared track and 0.82–0.90 cell in a yard socket, clamped to prevent overlap.
- Darker player-colour side wall/bevel visible along the lower-right edge.
- Main top face uses the exact player colour, with a subtle upper-left highlight and a soft specular reflection.
- Add a small raised centre boss or inset circular detail. Keep it understated; do not put arbitrary numbers on tokens.
- Add a soft contact shadow beneath the piece, offset consistently down-right.
- Use the same light direction and material response for all four colours.
- Keep the player's token distinguishable when several tokens share a cell.

### Stacked tokens

If multiple tokens occupy one logical cell:
- Render every token; never hide or merge tokens.
- Use a stable, deterministic compact cluster/offset layout based on token slot.
- Keep each token's visible centre within the logical cell's hit region.
- Preserve a clear indication that multiple pieces are present.
- During animation, draw the moving token above stationary tokens.
- Do not change token positions or legal-move data to create visual separation.

### Selected/legal states

- Legal tokens receive a thin bright outer ring and a restrained pulse.
- Selected token receives a stronger but still clean rim and a small lift/shadow increase.
- Do not recolour the token itself to indicate legality.
- Maintain accessible contrast and a non-colour-only state cue.

## 6. Dice and surrounding interface

The dice should match the physical board material: warm ivory cube, bevelled edges, visible side thickness, dark recessed pips and a grounded contact shadow. The existing real dice value remains the only authoritative result. Animation must never display a different final value from the engine.

Keep the app shell navy and player controls compact. Player panels must not crowd or shrink the board. Do not add a new control layout if the current layout already supports the board and player controls clearly. The active player's dice/action control must remain obvious and other players' controls disabled when it is not their turn.

## 7. Lighting, depth and rendering quality

- Use one consistent upper-left key light.
- Top-facing surfaces are brighter; right/lower bevels are darker.
- Shadows are soft, restrained and consistently down-right.
- Use gradients only to describe physical material and light, not as decoration.
- Avoid harsh black outlines, heavy drop shadows, neon glows, random highlights and excessive reflections.
- Keep antialiasing enabled and use Compose Canvas/vector drawing at runtime.
- Avoid per-frame allocations in Canvas draw code where practical.
- Use density-independent proportions derived from the existing cell size.
- On small screens, reduce shadow blur and bevel thickness before reducing token readability.

## 8. Movement animation — physical, deliberate, human-paced

Token movement must be continuous, not a sequence of teleporting jumps.

- Follow the exact `animationPath` returned by the rules engine. Never derive a different route in the UI.
- Interpolate continuously between adjacent cell centres at display-frame cadence.
- Target approximately 180–220 ms per square under normal motion (about 0.9–1.3 seconds for a five/six-square move).
- Use a smooth ease-in/ease-out curve for each square or a continuous path curve that does not overshoot cell centres.
- Keep the token visually above the board and other pieces while it is moving.
- Add a subtle vertical lift of no more than 0.08 cell and a restrained shadow change; do not bounce excessively.
- Play movement sound at a restrained cadence, not on every animation frame.
- Capture return-to-yard animation should be smooth and visibly travel from the captured cell to its correct yard socket.
- Entering a home lane and finishing must follow the same continuous movement path.
- Respect reduced-motion settings with a shorter, non-disorienting transition.
- Pause, background, rotation, navigation, restart and restore must invalidate stale animation jobs safely. Never commit a move twice.

## 9. AI token selection correctness

The AI must evaluate all legal token IDs returned by the same engine used for human moves.

- Never assume the first token in the list is the preferred token.
- For Normal and Hard, score every legal candidate and choose among the highest-scoring candidates.
- When two or more legal tokens have equal best scores, use controlled random tie-breaking so equivalent pieces do not cause a permanent first-token bias.
- Easy may make a random legal choice, but must still consider the complete legal candidate list.
- A token in the yard is eligible only when the engine marks it legal for the actual die result.
- If multiple tokens share the starting cell and are all legal, each must be a candidate. Do not treat their shared visual position as a single token.
- Keep AI choices deterministic under an injected seeded random source for tests.
- Never bypass `LudoEngine.legalMoves`, `LudoEngine.applyMove` or other existing rule validation.
- If no legal candidate exists, follow the engine's existing no-move/turn-transition path; do not silently select an illegal token.

## 10. Architecture and files

Keep the existing implementation locations unless repository inspection proves a small extraction is necessary:

- `app/src/main/java/com/example/ui/hub/LudoBoardCanvas.kt` — board, yards, track, centre, token materials and visual geometry.
- `app/src/main/java/com/example/ui/hub/LudoUiComponents.kt` — dice and player controls.
- `app/src/main/java/com/example/ui/hub/ServerHubLudoScreen.kt` — movement orchestration, animation lifecycle and turn pacing.
- `app/src/main/java/com/example/lanfilebox/hub/LudoAi.kt` — AI scoring and tie-breaking.
- `app/src/main/java/com/example/lanfilebox/hub/LudoEngine.kt` and `LudoModels.kt` — authoritative rules and geometry; change only if a proven rules defect requires it.
- Existing tests — add regression tests rather than replacing coverage.

Centralize the visual values in the existing Ludo theme-token system. Do not scatter raw colour literals and independent sizing constants across multiple draw functions.

## 11. Required tests and acceptance criteria

### Geometry and visual
- Board remains square at all tested screen sizes.
- Every existing 15×15 cell centre maps to the same logical coordinate before and after the visual change.
- All four home bases retain their exact 6×6 regions and correct colour assignment.
- Each yard has four correctly centred sockets with no overlap.
- Track, star, start, home-lane and centre-finish locations are unchanged.
- All 16 tokens render; stacked tokens remain individually visible.
- No board crop, stretch, clipping, unreadable label or inaccessible control in portrait/landscape.

### Game and AI
- Existing rules-engine test suite remains green.
- A test with two or more equivalent legal tokens confirms the AI can choose every tied candidate across seeded runs.
- Tests confirm the AI never chooses an ID outside `legalTokenIds`.
- Test yard-entry decisions with multiple tokens in the yard and a six.
- Test Normal and Hard scoring, tie-breaking and Easy random selection.
- Existing persistence round-trip and legacy-save tests remain green.

### Animation
- Test that a multi-square move produces intermediate positions between each pair of adjacent cells, not only endpoint jumps.
- Confirm normal movement timing is within the specified range.
- Confirm reduced-motion mode is shorter.
- Confirm capture return, home-lane and finish animations use the actual engine path.
- Confirm pause/restart/background cancellation cannot commit a move twice.

### Completion gate
Do not claim this work is finished based only on source edits. Run the relevant unit/UI tests and an Android build. Inspect real-device or emulator screenshots at phone portrait and landscape sizes. Compare against this specification and correct visible deviations before declaring completion.

## 12. AI Studio implementation instruction

Implement this document as a strict visual and behavioural contract. Do not reinterpret the selected Premium 3D direction or redesign the board. First inspect the current source and root `ludo.md`; then make the smallest complete changes needed. Preserve all engine geometry and state semantics. Do not replace the board with generated images. Do not change unrelated application features. Report changed files, tests actually run, build result and any remaining device-visual verification honestly.
