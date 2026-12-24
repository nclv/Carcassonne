# Rules: this implementation versus the official game

What the game does, compared with the official base game (72 tiles, rules "Part 1" and "Part 2" linked from the project README). Of the official game only the 72-tile total is used, not the number of tiles per artwork.

- [Tiles](#tiles)
- [Turn flow](#turn-flow)
- [Placement](#placement)
- [Meeples](#meeples)
- [Scoring](#scoring)
- [End of game](#end-of-game)
- [Options that change the rules](#options-that-change-the-rules)
- [Expansion content](#expansion-content)
  - [Inns and Cathedrals](#inns-and-cathedrals)
  - [Abbey and Mayor](#abbey-and-mayor)
  - [Traders and Builders](#traders-and-builders)
  - [King and Robber](#king-and-robber)
  - [The River](#the-river)
- [Deviations ranked](#deviations-ranked)
- [Test coverage of the rules](#test-coverage-of-the-rules)

## Tiles

| Topic | Implementation |
|---|---|
| Tile types | `TileType` has 34 base types, each with 9 terrain slots (N/E/S/W, NE/SE/SW/NW, centre) and a default count. 33 of them have a default count above 0 (`RoadCrossLarge` has 0). The other types are emblem variants and the tiles of the expansions, all with default count 0 |
| Default stack | **84** tiles (sum of the default counts), not 72 |
| Start tile | Not drawn and **in addition to** the stack: the spring if the River is in the tile distribution, otherwise a `CastleWallRoad` (`TileDistribution.getFoundationType()`). It is placed in the centre of the grid |
| Preset "Carcassonne Original" | Sets 14 tile types to 0 and raises four others, giving **70** stack tiles; with the start tile 71, one short of 72 |
| Preset "Official Base Game" | Exactly 72 tiles with the start tile: 71 stack tiles with the per-type counts of the official game and 10 emblems |
| Stack multiplier | 1x to 6x multiplies the distribution |
| Tile orientation | Every tile gets a random rotation when the stack is created |

The "Original" preset also removes `MonasteryRoad` (2 tiles by default). The official base game has two monasteries with a road.

## Turn flow

1. A new round fills each hand up to the configured size (default one tile).
2. A player draws a tile if the hand has room and the stack is not empty, then places it on a legal spot (the human can rotate it).
3. The player may place one meeple on the new tile or skip.
4. Completed features are scored and their meeples return, then the next player moves.

**No legal placement.** The official rule is to discard the tile and draw a replacement. Here `StatePlacing.skipPlacingTile()` puts the tile into the "returned tiles" queue of the stack and ends the turn without drawing again; a returned tile is only drawn when the main stack is empty, and each tile can be returned once. A human player can skip a tile that has a legal placement, too, with the same effect.

## Placement

| Topic | Implementation |
|---|---|
| Edge matching | All four sides must match the occupied direct neighbours; at least one direct neighbour is required |
| Grid | Bounded rectangle, default 45 x 27, the UI allows 3 to 99 per side; a full grid ends the round |
| Enclaves | Option `allowEnclaves`, **default true** (placements may seal off free spots); false forbids them |

## Meeples

| Topic | Implementation |
|---|---|
| Number | 7 per player (`MAXIMAL_MEEPLES`). Official: 8 including the score marker, which is tracked numerically here |
| Occupied feature | A meeple cannot be placed on a feature that is already occupied, including after merging |
| Own feature | Option `allowFortifying` (default false) allows an extra meeple on a feature the player already occupies |
| Disabling types | Meeples can be disabled per terrain (fields, roads, castles, monasteries) |
| Types | One generic meeple, the large meeple of Inns and Cathedrals, which counts as two, and the mayor, the barn and the wagon of Abbey and Mayor, and the builder and the pig of Traders and Builders; no abbot and so on |
| Return | Meeples return when their feature is scored; field meeples stay until game end |

The icons of the large meeple, the mayor, the wagon, the barn, the builder and the pig are outlines from the FanCloisterZone client (AGPL-3.0-or-later), stored as SVG paths in `src/main/resources/meeple/pieces.txt` and drawn in the colour of the player. The meeple of each terrain is the original art.

## Scoring

| Feature | Implementation |
|---|---|
| Completed castle | 2 per tile plus 2 per emblem |
| Incomplete castle at end | Half of that: 1 per tile and 1 per emblem |
| Road | 1 per tile, complete or not |
| Monastery | 1 for the monastery plus 1 per surrounding tile (9 when complete) |
| Fields | 3 per distinct **completed** castle touching the field, scored at game end, except a field with a barn (see Abbey and Mayor) |
| Majority | Most meeples score; **tied players each get the full points** by default (`splitPatternScore` defaults to false) |
| Split option | `splitPatternScore` divides the score among tied players with `ceil`, so shares can add up to more than the score |
| Emblems | `Tile.hasEmblem()` derives them from the number of castle slots, unless the tile type fixes them (`TileType.getFixedEmblem()`). Without a fixed emblem the emblem positions differ from the official tiles (the wiki says so); the "Official Base Game" preset uses the types with fixed emblems |

The wiki states "points are halved and not shared" for shared features. The source only does this when the split option is switched on; by default tied players each score in full, as in the official game.

The wiki also says points are counted "per castle or street element, not tile". The scoring code multiplies by the number of grid spots (tiles) of the connected pattern, so this wording is inconsistent with the code.

## End of game

A round is over when the grid is full, or when the stack is empty, all hands are empty and no player can place an abbey (`Round.isOver()`). It also ends when the player whose turn it is can place neither a land tile nor an abbey while abbeys are left (`Round.isOutOfTiles()`, see Abbey and Mayor). Then every unfinished feature is scored for the majority holders (including fields) and all players with the highest score win (ties allowed).

## Options that change the rules

| Option | Default | Where |
|---|---|---|
| Players | 2 (2 to 5 allowed) | `GameSettings`, `Round` |
| Grid size | 45 x 27 | `GameSettings` |
| Tiles in hand | 1 (1 to 5) | `GameSettings` |
| Stack size multiplier | 1 (1 to 6) | `GameSettings`, tile distribution dialog |
| Tile distribution | Author's Choice (84 tiles); presets Original, Castle-Heavy, Land of Cathedrals, No Roads, No Monasteries, Official Base Game (72 tiles), and the official base game with Inns & Cathedrals, with The River, with Abbey & Mayor, with Traders & Builders and with all expansions | `TileDistributionPreset` |
| Split pattern score | off | `GameSettings` |
| Allow fortifying | off | `GameSettings` |
| Allow enclaves | on | `GameSettings` |
| Meeple type rules | all on | `GameSettings` |
| King and Robber | off | `GameSettings`, checkbox in the player settings |
| Old Inns and Cathedrals scoring | off | `GameSettings`, checkbox in the player settings |
| Expansions | none | checkboxes and presets in the tile distribution dialog |

## Expansion content

The game has extra tile types of its own (for example `CastleMini`, `CastleSidesQuad`, the `CastleWallEntry` family) and `MonasteryCastle`, a monastery inside a castle. The wiki says that tile is **not** the Inns and Cathedrals cathedral.

The tile distribution dialog has a checkbox for each expansion that adds or removes its tiles, and the presets "Official Base Game with Inns & Cathedrals", "... with The River", "... with Abbey & Mayor", "... with Traders & Builders" and "... with all expansions". The tiles are listed in groups: the base game, one group per expansion and the custom tiles that no official set has. Custom tiles are hidden while their quantity is 0, unless "Show custom tiles" is ticked. Tiles with quantity 0 are greyed out. The art of the expansion tiles comes from the jcz classic tile set and is converted with `tools/TileImport.java`, see [scripts](scripts.md#tileimportjava).

### Inns and Cathedrals

The rules follow the third edition (WikiCarpedia page "Inns and Cathedrals (3rd edition)"). The tile set is the 18 tiles of the second edition, which is the art the game uses; the third edition has a different set of 24 tiles, which is not in the game.

- Tiles: all 18 printed tiles. Two of them need approximations. The crossing tile with two castles has its short roads to the castles left out, like the second edition, where they cannot be occupied or scored. The tile with two road curves has no field inside the bends, so those two small fields cannot be occupied. `CastleSidesQuad` and `CastleWallEntry` are tile types that the expansion shares with the default set.
- Inn: a completed road with an inn scores 2 points per tile, even with several inns on it. At the small junction the inn counts for the two roads next to the field side, not for the road opposite of it.
- Cathedral: a completed castle with a cathedral scores 3 points per tile and per emblem.
- Unfinished at the end of the game: a road with an inn or a castle with a cathedral scores like any other unfinished road or castle. The option "Old Inns and Cathedrals Scoring" gives the rule of the first and second edition, where it scores nothing.
- Large meeple: every player has one when the expansion tiles are in the game. It is placed instead of a standard meeple with Shift+click on a free feature, it counts as two meeples for the majority and returns when the feature is scored. The scoreboard shows the number of standard meeples of a player and the special pieces the player still has. The computer players use it on fields, where no scoring returns a meeple before the end and the double strength wins the majority.
- The gardens, the 6th player and the score tiles are not implemented.

### Abbey and Mayor

The rules follow the second edition (WikiCarpedia page "Abbey and the Mayor"). The art is the first edition art of the jcz classic tile set, which has the same twelve tiles. The third edition replaced this expansion with Messengers and Mayors (town hall, messenger, scarecrow), which is not implemented.

- Tiles: the twelve land tiles are added to the stack. Four of them have a city bridge or pockets of fields enclosed by a city. The enclosed fields are fields of their own, but the bridge is not: the city under and over the bridge is one city here.
- Abbey: every player has one. A player places it instead of a land tile, and the tile stays in hand, but only into a hole, which is a free spot with a tile on each of its four sides. It always fits and completes the side of every tile around it without being part of the road or castle. It is a monastery: a monk can stand on it and it scores 1 point per tile around it, like a monastery. The tile selection shows it next to the hand when a hole exists and the player still has it. The skip button does not drop it.
- The game ends when the stack is empty and the player whose turn it is can place neither a land tile nor their abbey, even if other players still have an abbey. The quantity of the abbey in the tile distribution only switches abbeys, mayors, barns and wagons on; every player gets one of each.
- Mayor: Ctrl+click on a castle places it instead of a standard meeple. Its strength is the number of emblems in the castle (the tile with two printed emblems counts twice), standard meeples have 1 and the large meeple 2. The mayor can only stand in a castle that has no other meeple, or, with the option to allow fortifying, a castle where the player already has a meeple, and it returns when the castle is scored. A castle with only a mayor and no emblem is occupied but scores nothing. The mayor is shown as a crown.
- Computer players place the abbey when the move scores at least 5 points or when the stack is almost empty, and they consider the mayor as a meeple with the strength of the emblems.
- Barn: Ctrl+Shift+click on a corner of the tile that was just placed. It needs a corner where four placed tiles meet and all four show fields there, and the field must not have a barn. Farmers can be on the field. The barn scores the field at once: the farmers with the majority get 3 points per completed castle next to the field, and all farmers leave. A field with a barn takes no farmers. When a tile joins a field with a barn to a field with farmers, the farmers score 1 point per completed castle and leave. At the end of the game every player with a barn on the field scores 4 points per completed castle, also if several barns stand on it. The barn stays until the end and the field scores nothing else. The barn takes the place of the meeple of the turn, because a tile holds one meeple. It is shown as a barn.
- Wagon: Alt+click places it on a road, castle or monastery instead of a standard meeple; it counts as one meeple and is shown as a covered wagon. When its feature is scored it returns, and its owner may move it at once to an unoccupied, unfinished road, castle or monastery on the tile it stood on or on one of the eight tiles around it. Several wagons move one after the other, clockwise from the active player, and a wagon can be placed and moved in the same turn. The wagon does not move after the last turn of the game. A human owner gets the candidate tiles in the tile selection, or clicks one of them on the grid, then clicks a position on it, or skips to keep the wagon. Because a tile holds one meeple here, a wagon can only move to a tile without a meeple; the printed rules allow this on tiles with a meeple of another feature. The computer players move the wagon to the target that is worth the most points now and place it like a meeple that does not use up a standard meeple. The choice is part of the game record (`wagon x y POSITION` or `wagon -`).
- Computer players place a barn by its value as a move: the field scoring they would give and take away.
- Holes only arise in games with enclaves allowed, which is the default.

### Traders and Builders

The rules follow the third edition (WikiCarpedia page "Traders and Builders (3rd edition)"). The art is the classic tile set of the jcz client. The tiles of the second edition are used: 24 tiles, 20 of them show a goods token. The third edition shows chicken instead of wine and has other tiles.

- Tiles: the 24 land tiles are added to the stack, one each. Five of them need approximations: the two tiles with a city tube and a small city count it as one city, the two tiles with the small field inside a city have no such field, and the road crossing with four road ends counts as four separate road ends.
- Goods: a completed castle gives its wine, grain and cloth to the player who placed the tile that completed it, whoever scores the castle and even if nobody lives in it. The supply is nine wine, six grain and five cloth; when it is empty the tokens are not given. At the end of the game the player with the most tokens of a kind scores 10 points for it, and tied players each score 10. The goods show on the scoreboard, for example `(wine 1, grain 2)`.
- Builder: every player has one. The checkbox "With builder or pig" in the placement window puts it next to a standard or large meeple on a road or castle in the same turn. It has no strength and returns with its meeple. When the player later places a tile that continues the road or castle of the builder, the builder moves next to the stacks and the player takes a second turn at the end of this turn, which gives the builder back. A tile placed in the second turn gives no third turn. As in the third edition, only a meeple placed in the same turn can carry the builder.
- Pig: every player has one. The checkbox puts it next to a standard or large meeple on a field. It has no strength. After a turn in which a castle with an emblem was completed, anywhere on the grid, every pig scores 3 points for each completed castle next to its field, starting with the active player and going clockwise, and returns to its owner. The farmer stays on the field, whereas the rules let the owner take it back. The pig gives nothing at the end of the game.
- Computer players put the builder or the pig next to their meeple whenever it fits.
- The builder and the pig are part of the game record (`+builder`, `+pig`) and of the multiplayer protocol, which also sends the goods of each player.

### King and Robber

Option in the player settings. The player who completes a castle bigger than every castle completed before takes the king, the same for roads and the robber. At the end of the game the king scores 1 point per completed castle and the robber 1 point per completed road. The scoreboard shows `K` and `R` after the plus for the players who hold the tokens; the tokens are not drawn on the board.

### The River

- Ten tile types of the first River. The spring is the first tile of the grid and the wall tile that normally starts the game goes onto the stack. The river tiles are drawn first in random order and the lake is the last of them.
- A river tile must meet the river end, and the river must not turn back against the direction it started in (no U-turn).
- Nothing can be placed on a river. The road curve with a river curve has one field more than the printed tile because both share the middle of the tile.
- The second River (fork, volcano, more tiles) is not implemented.

## Deviations ranked

| # | Deviation | Kind | Impact |
|---|---|---|---|
| 1 | 84 default tiles plus start tile, "Original" preset 70 plus start tile (official 72); the "Official Base Game" preset has exactly 72 | Rules fidelity | Game length and tile odds differ |
| 2 | Unplaceable tile is returned to the stack queue instead of discard-and-redraw | Rules fidelity | Slower endgame, different information |
| 3 | A bounded grid can end the game early | Deliberate (digital) | Rare with the default size |
| 4 | Emblems derived from tile geometry (except in the "Official Base Game" preset); extra homebrew tiles in the default set | Deliberate | Score differs from the official game |
| 5 | Split scoring (option) rounds up | Deliberate variant | Can create points |
| 6 | Fortifying (option) | Deliberate variant | Changes meeple tactics |
| 7 | Hands of 1 to 5 tiles, stack multiplier | Deliberate variants | Less luck, longer games |
| 8 | Enclave prohibition (option) | Deliberate variant | Restricts placement |
| 9 | Wiki wording on halved points and "per element" scoring | Documentation | Misleads readers |

## Test coverage of the rules

Covered: city, road and monastery scoring including unfinished features and emblems, majority and split scoring, field scoring for completed cities, placement and enclave rules, move generation values, hands of tiles, state transitions, full AI games with a rule checker.

The expansions and the official preset have test classes of their own under `src/test/java/carcassonne/model`: `OfficialPresetTest` (72 tiles, 10 emblems, the count per type), `InnsAndCathedralsTilesTest`, `InnsAndCathedralsScoringTest`, `LargeMeepleTest`, `AbbeyAndMayorTest`, `BarnTest`, `WagonTest`, `TradersTest`, `KingAndRobberTest` and `RiverTest`.
