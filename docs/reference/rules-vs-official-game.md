# Rules: this implementation versus the official game

What the game does, compared with the official base game (2000 edition, 72 tiles, rules "Part 1" and "Part 2" linked from the project README). "Read" means the statement was checked in the source while writing this page; "reported" means a read-only code review produced it with file and method references and it has not been re-read by hand. Per-artwork tile counts of the official game were **not** checked against a source: only the 72-tile total is used.

- [Tiles](#tiles)
- [Turn flow](#turn-flow)
- [Placement](#placement)
- [Meeples](#meeples)
- [Scoring](#scoring)
- [End of game](#end-of-game)
- [Options that change the rules](#options-that-change-the-rules)
- [Expansion content](#expansion-content)
- [Deviations ranked](#deviations-ranked)
- [Test coverage of the rules](#test-coverage-of-the-rules)

## Tiles

| Topic | Implementation | Checked |
|---|---|---|
| Tile types | 34 playable types in `TileType`, each with 9 terrain slots (N/E/S/W, NE/SE/SW/NW, centre) and a default count | read |
| Default stack | **84** tiles (sum of the default counts), not 72 | read |
| Start tile | Not drawn: every `Grid` places one fixed `CastleWallRoad` tile in the centre; it is **in addition to** the stack | reported |
| Preset "Carcassonne Original" | Sets 14 tile types to 0 and raises four others, giving **70** stack tiles; with the start tile 71, one short of 72 | read |
| Stack multiplier | 1x to 4x multiplies the distribution | read |
| Tile orientation | Every tile gets a random rotation when the stack is created | read |

The "Original" preset also removes `MonasteryRoad` (2 tiles by default). To the best of my knowledge the official base game has two monasteries with a road; this was not checked against the official inventory.

## Turn flow

1. A new round fills each hand up to the configured size (default one tile).
2. A player draws a tile if the hand has room and the stack is not empty, then places it on a legal spot (the human can rotate it).
3. The player may place one meeple on the new tile or skip.
4. Completed features are scored and their meeples return, then the next player moves.

**No legal placement.** The official rule is to discard the tile and draw a replacement. Here `StatePlacing.skipPlacingTile()` puts the tile into the "returned tiles" queue of the stack and ends the turn without drawing again; a returned tile is only drawn when the main stack is empty, and each tile can be returned once. Read.

## Placement

| Topic | Implementation | Checked |
|---|---|---|
| Edge matching | All four sides must match the occupied direct neighbours; at least one direct neighbour is required | reported |
| Grid | Bounded rectangle, default 45 x 27, the UI allows 3 to 99 per side; a full grid ends the round | read (default and `isOver`), UI limit reported |
| Enclaves | Option `allowEnclaves`, **default true** (placements may seal off free spots); false forbids them | read |

## Meeples

| Topic | Implementation | Checked |
|---|---|---|
| Number | 7 per player (`MAXIMAL_MEEPLES`). Official: 8 including the score marker, which is tracked numerically here | read |
| Occupied feature | A meeple cannot be placed on a feature that is already occupied, including after merging | reported |
| Own feature | Option `allowFortifying` (default false) allows an extra meeple on a feature the player already occupies | read |
| Disabling types | Meeples can be disabled per terrain (fields, roads, castles, monasteries) | read |
| Types | One generic meeple, and the large meeple of Inns and Cathedrals, which counts as two; no abbot, builder, pig and so on | reported |
| Return | Meeples return when their feature is scored; field meeples stay until game end | reported |

## Scoring

| Feature | Implementation | Checked |
|---|---|---|
| Completed castle | 2 per tile plus 2 per emblem | reported |
| Incomplete castle at end | Half of that: 1 per tile and 1 per emblem | reported |
| Road | 1 per tile, complete or not | reported |
| Monastery | 1 for the monastery plus 1 per surrounding tile (9 when complete) | reported |
| Fields | 3 per distinct **completed** castle touching the field, scored only at game end | reported |
| Majority | Most meeples score; **tied players each get the full points** by default | read (`splitPatternScore` defaults to false) |
| Split option | `splitPatternScore` divides the score among tied players with `ceil`, so shares can add up to more than the score | reported |
| Emblems | Not stored per tile: `Tile.hasEmblem()` derives them from the number of castle slots, so emblem positions differ from the official tiles (the wiki says so) | reported |

The wiki states "points are halved and not shared" for shared features. The source only does this when the split option is switched on; by default tied players each score in full, as in the official game.

The wiki also says points are counted "per castle or street element, not tile". The scoring code multiplies by the number of grid spots (tiles) of the connected pattern, so this wording looks inconsistent with the code (reported, not confirmed as a bug).

## End of game

A round is over when the grid is full, or when the stack is empty **and** all hands are empty (`Round.isOver()`, read). Then every unfinished feature is scored for the majority holders (including fields) and all players with the highest score win (ties allowed).

## Options that change the rules

| Option | Default | Where |
|---|---|---|
| Players | 2 (2 to 5 allowed) | `GameSettings`, `Round` |
| Grid size | 45 x 27 | `GameSettings` |
| Tiles in hand | 1 (1 to 5) | `GameSettings` |
| Stack size multiplier | 1 | `GameSettings` |
| Tile distribution | Author's Choice (84 tiles); presets Original, Castle-Heavy, Land of Cathedrals, No Roads, No Monasteries | `TileDistributionPreset` |
| Split pattern score | off | `GameSettings` |
| Allow fortifying | off | `GameSettings` |
| Allow enclaves | on | `GameSettings` |
| Meeple type rules | all on | `GameSettings` |
| King and Robber | off | `GameSettings`, checkbox in the player settings |
| Old Inns and Cathedrals scoring | off | `GameSettings`, checkbox in the player settings |
| Expansions | none | checkboxes and presets in the tile distribution dialog |

## Expansion content

The game has extra tile types of its own (for example `CastleMini`, `CastleSidesQuad`, the `CastleWallEntry` family) and `MonasteryCastle`, a monastery inside a castle. The wiki says that tile is **not** the Inns and Cathedrals cathedral.

The tile distribution dialog has a checkbox for each expansion that adds or removes its tiles, and the presets "Official Base Game with Inns & Cathedrals", "... with The River" and "... with all expansions". The art of the expansion tiles comes from the jcz classic tile set and is converted with `tools/TileImport.java`, see [scripts](scripts.md#tileimportjava).

### Inns and Cathedrals

The rules follow the third edition (WikiCarpedia page "Inns and Cathedrals (3rd edition)"). The tile set is the 18 tiles of the second edition, which is the art the game uses; the third edition has 24 other tiles.

- Tiles: all 18 printed tiles. Two of them need approximations. The crossing tile with two castles has its short roads to the castles left out, like the second edition, where they cannot be occupied or scored. The tile with two road curves has no field inside the bends, so those two small fields cannot be occupied. `CastleSidesQuad` and `CastleWallEntry` are tile types that the expansion shares with the default set.
- Inn: a completed road with an inn scores 2 points per tile, even with several inns on it. At the small junction the inn counts for the two roads next to the field side, not for the road opposite of it.
- Cathedral: a completed castle with a cathedral scores 3 points per tile and per emblem.
- Unfinished at the end of the game: a road with an inn or a castle with a cathedral scores like any other unfinished road or castle. The option "Old Inns and Cathedrals Scoring" gives the rule of the first and second edition, where it scores nothing.
- Large meeple: every player has one when the expansion tiles are in the game. It is placed instead of a standard meeple with Shift+click on a free feature, it counts as two meeples for the majority and returns when the feature is scored. The scoreboard shows only the standard meeples. The computer players use it only when they have no standard meeple left.
- The gardens, the 6th player and the score tiles are not implemented.

### King and Robber

Option in the player settings. The player who completes a castle bigger than every castle completed before takes the king, the same for roads and the robber. At the end of the game the king scores 1 point per completed castle and the robber 1 point per completed road. The tokens are not shown in the window yet.

### The River

- Ten tile types of the first River. The spring is the first tile of the grid and the wall tile that normally starts the game goes onto the stack. The river tiles are drawn first in random order and the lake is the last of them.
- A river tile must meet the river end, and the river must not turn back against the direction it started in (no U-turn).
- Nothing can be placed on a river. The road curve with a river curve has one field more than the printed tile because both share the middle of the tile.
- The second River (fork, volcano, more tiles) is not implemented.

The model has no traders, builders, pigs, abbey, mayor or other special meeples (reported). Adding them needs new scoring rules and new meeple types, not just tiles.

## Deviations ranked

| # | Deviation | Kind | Impact |
|---|---|---|---|
| 1 | 84 default tiles plus start tile, "Original" preset 70 plus start tile (official 72) | Rules fidelity | Game length and tile odds differ |
| 2 | Unplaceable tile is returned to the stack queue instead of discard-and-redraw | Rules fidelity | Slower endgame, different information |
| 3 | A bounded grid can end the game early | Deliberate (digital) | Rare with the default size |
| 4 | Emblems derived from tile geometry; extra homebrew tiles in the default set | Deliberate | Score differs from the official game |
| 5 | Split scoring (option) rounds up | Deliberate variant | Can create points |
| 6 | Fortifying (option) | Deliberate variant | Changes meeple tactics |
| 7 | Hands of 1 to 5 tiles, stack multiplier | Deliberate variants | Less luck, longer games |
| 8 | Enclave prohibition (option) | Deliberate variant | Restricts placement |
| 9 | Wiki wording on halved points and "per element" scoring | Documentation | Misleads readers |

## Test coverage of the rules

Covered (reported): city, road and monastery scoring including unfinished features and emblems, majority and split scoring, field scoring for completed cities, placement and enclave rules, move generation values, hands of tiles, state transitions, full AI games with a rule checker.

Not covered (reported): the 72-tile or per-type inventory, the "Original" preset total, discard-and-redraw, tied winners, bridges or other special field topology, field-majority ties.
