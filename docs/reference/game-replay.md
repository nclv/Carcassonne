# Game replay

Every game played by a `StateMachine` is recorded and can be played again. In the Swing window the **Game** menu has **Save Game Record...** and **Replay Game Record...**; from code use `ControllerFacade.requestSaveGameRecord` and `requestReplayGameRecord`, or `GameRecord`, `GameReplay` and `GameRecorder` directly. The behaviour is tested in `GameReplayTest` and `ReplayThroughControllerTest`.

- [What is recorded](#what-is-recorded)
- [Text format](#text-format)
- [Replaying a record](#replaying-a-record)
- [In the window](#in-the-window)
- [Automatic saving](#automatic-saving)
- [Limits](#limits)

## What is recorded

`StateMachine.getRecorder()` returns the `GameRecorder` of the state machine. It holds the record of the current or the last round:

- **Setup** (at the start of a round): player count, grid size, tiles per hand, stack multiplier, the seed of the tile stack, the enclave, fortifying and split-score rules, the rule options (King and Robber, Old Inns and Cathedrals scoring), the meeple rules and the tile amounts that differ from the default distribution. Names, colours, AI difficulties and delays are not part of it, because they do not change the game.
- **Decisions**, in order: a `Move` (tile type, rotation, x, y, optional meeple position, the meeple kind: standard, large, mayor, wagon or barn, and the builder or pig next to it), a `Drop` (the tile that a turn skipped: with one tile in hand it is discarded and the same player draws again, otherwise it was put back under the stack), a `Wagon` (where a returned wagon moved to, or that its owner left it; recorded after the move of the turn), a `Gold` (the tile that got the second gold ingot of a gold tile; recorded right after the move of the turn), a `TowerFloor` (a floor that the player built instead of a meeple, with the meeple it captured, if any; recorded after the move of the turn), a `TowerMeeple` (a meeple that the player put on a tower instead of a feature; recorded after the move of the turn) or a `BuyBack` (a ransom that the active player paid; recorded where it happened, which is before the move of the turn even if the player bought the meeple back after the tile, because the replay buys it back at the start of the turn, where the score is the same). A move is complete when the turn ends, so a tile placement that was aborted before its meeple decision is not recorded.
- **Result**: the final scores of the players, and whether the game was aborted.

The tile stack is always seeded for this: `AbstractGameState.startNewRound()` uses `GameSettings.getTileStackSeed()` if it is set and draws a random seed otherwise, and records it. The rotation of a tile is recorded as one of its distinct rotations (a tile with a symmetric terrain has one, two or four), so equal placements are equal records.

Humans and computer players are recorded the same way, at the same places: `StatePlacing` (tile placed, tile dropped, ransom) and `StateGold` (second ingot) and `StateManning` (meeple placed, floor built, capture chosen, meeple put on a tower, ransom, turn ended) and `StateWagon` (wagon moved).

## Text format

`GameRecord.toText()` and `GameRecord.parse(String)` use a line based format. Lines starting with `#` and empty lines are ignored when reading. Example (decisions shortened):

```
carcassonne-replay 2
players 2
grid 45 27
hand 1
stack 1 -7712095834129875321
rules enclaves=true fortifying=false split=false
meeples CASTLE=true ROAD=true MONASTERY=true FIELDS=true
move RoadCurve UP 22 14 -
move CastleWall TILTED_LEFT 21 14 NORTH
drop Monastery
result 143 128
```

| Line | Meaning |
|---|---|
| `players n` | Number of players |
| `grid w h` | Grid width and height |
| `hand n` | Tiles per player |
| `stack m seed` | Stack size multiplier and the seed of the tile stack |
| `rules ...` | `enclaves`, `fortifying` and `split` as `true` or `false`, then `options=` with the switched-on rule options (for example `KING_AND_ROBBER,LEGACY_INNS_AND_CATHEDRALS`) if there are any |
| `meeples ...` | Whether meeples can be placed on `CASTLE`, `ROAD`, `MONASTERY` and `FIELDS` |
| `distribution Type=n ...` | Only present if a tile amount differs from the default |
| `move Tile Rotation x y Meeple [kind] [+companion]` | Tile type (`TileType` name), rotation (`TileRotation` name), grid position and the meeple position (`GridDirection` name) or `-` for none. A meeple that is not a standard one adds its kind in lower case: `large`, `mayor`, `wagon` or `barn`. A builder or pig placed next to the meeple adds `+builder` or `+pig` (with the kind `standard` in front of it if the meeple is a standard one) |
| `drop Tile` | A skipped turn with the dropped tile type. From format 2 on, a tile that fits nowhere is discarded and the same player draws and plays again; before, the turn passed to the next player |
| `wagon x y Position` or `wagon -` | A wagon that moved to the feature at that position of the tile on `x y`, or was left unplaced |
| `gold x y` | The tile on `x y` got the second gold ingot of the gold tile of the move before. Not recorded when no ingot was left or no tile could get it |
| `floor x y -` or `floor x y cx cy tower` or `floor x y cx cy feature` | A floor that the move before was followed by, on the tower of the tile on `x y`: it captured nothing (`-`), the meeple on the tower of the tile on `cx cy` (`tower`) or the meeple on a feature of that tile (`feature`) |
| `towermeeple x y kind` | The meeple of this kind (`STANDARD` or `LARGE`) that the move before was followed by, which stands on the tower of the tile on `x y` |
| `buyback jailer kind` | The active player bought back the meeple of this kind from the player with this number, at the start of the turn of the move after it |
| `result s1 s2 ...` | Final scores, only for a game that ended |
| `aborted` | The game was aborted |

The version number in the first line is the version of the format. `GameRecord.parse` reads the formats 1 and 2. A record of format 1 gets the rule option `LEGACY_TILE_DROPPING`, so its skipped tiles are replayed the way they were played, and the text written afterwards has the header of format 2 and that option. Invalid text fails with an `IllegalArgumentException`.

## Replaying a record

```java
GameRecord record = GameRecord.parse(text);
GameRecord replayed = GameReplay.play(record, userInterface);
```

`GameReplay.play` rebuilds the settings with `settingsOf(record)` (all players computer-controlled, no AI delay) and plays the record with a `ReplayAI`. The `ReplayAI` does not decide anything: it looks each recorded move up among the legal moves of the current position (`Grid.getPossibleMoves`) and fails with an `IllegalStateException` if the move is not legal there. The replay records itself, so a faithful replay of a game that ended returns a record with the same text, including the scores. The tests compare `record.toText()` with `replayed.toText()`.

The user interface is any `GameUserInterface`: a test double for a headless replay, or the Swing one to watch it (the AI delay is 0 in `settingsOf`, so a viewer would set its own delay).

A record that ends before the game is over is played up to its last decision and the replay has no scores. An aborted record is aborted at the same point.

## In the window

- **Save Game Record...** asks for a file (extension `.replay`, added if missing, with a confirmation before replacing a file) and writes the record of the current or the last game. If no game was started yet the user is told so. A game that is still running is saved up to its last finished turn.
- **Replay Game Record...** is refused while a game is running. Otherwise the controller reads the file and plays it in the same window with the settings of the record: all its players are computer-controlled and the configured AI move delay applies, so the replay can be watched. While it runs the **Abort Current Game** entry works as usual. Afterwards the previous rules, tile stack seed, tile distribution and player types are restored; the replayed board stays visible until the next round.
- A file that cannot be read or is not a record is reported as an error. A record that ends early or contains a move that is not legal in the replayed game is aborted at that point and the user gets a warning.

The controller does this with a `SwitchingAI`, which forwards to the normal `RuleBasedAI` and is pointed at a `ReplayAI` while a record is played. The replay is recorded like any game, so saving after a replay writes the same record again.

## Automatic saving

The window saves the record of every game with at least one human player and at least one decision to `~/.carcassonne/games` (`GameAutoSave`), so a game that went wrong can be replayed with **Replay Game Record...**. The files stay on the computer and are named `<date>-<time>-<number>-<reason>.replay`. The reason is `finished`, `aborted`, `error` (a request failed, the record is saved before the error message) or `interrupted` (the program ended in the middle of a game). Only the newest 20 files are kept. Replays and games with only computer players are not saved. The menu entry **Game > Save Games Automatically** switches it off; the choice is kept in the user preferences and the default is on.

## Limits

- No command line entry point.
- Only the last round of a state machine is kept.
- A game that was aborted while a tile was placed but its meeple decision was open is replayed without that tile, so its scores after the abort can differ. Games that ended are exact.
- `TileDistribution.shuffle()` is a random operation on the settings, not on the game; its result is recorded through the tile amounts.
- A record is valid for the rules of the version that wrote it; there is no migration between format versions other than the one for the dropped tiles above.
