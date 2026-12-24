package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameRecord.Move;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;
import carcassonne.testutils.TestUserInterface;

/**
 * The goods of Traders and Builders.
 */
class TradersTest {

    private static TestGame newGame() {
        TestGame game = new TestGame(false);
        Expansion.TRADERS_AND_BUILDERS.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        return game;
    }

    @Test
    @DisplayName("The expansion is on when its tiles are in the distribution, and the goods tokens add up to twenty")
    void supplyTest() {
        GameSettings settings = new GameSettings();
        assertFalse(settings.isTradersAndBuildersEnabled());
        Expansion.TRADERS_AND_BUILDERS.addTo(settings.getTileDistribution());
        assertTrue(settings.isTradersAndBuildersEnabled());
        int tokens = 0;
        for (Goods kind : Goods.values()) {
            tokens += kind.getSupply();
        }
        assertEquals(20, tokens);
        int symbols = 0;
        for (TileType type : Expansion.TRADERS_AND_BUILDERS.getTiles().keySet()) {
            symbols += type.getGoods().isPresent() ? 1 : 0;
        }
        assertEquals(20, symbols, "Every goods token has a symbol on a tile");
    }

    @Test
    @DisplayName("The goods turn with the tile")
    void rotationTest() {
        Tile tile = new Tile(TileType.CastleEdgeWine);
        assertEquals(GridDirection.NORTH, tile.getGoodsPosition());
        tile.rotateTo(TileRotation.TILTED_RIGHT);
        assertEquals(GridDirection.EAST, tile.getGoodsPosition());
        tile.rotateTo(TileRotation.UPSIDE_DOWN);
        assertEquals(GridDirection.SOUTH, tile.getGoodsPosition());
        assertTrue(new Tile(TileType.CastleWall).getGoodsPosition() == null);
    }

    @Test
    @DisplayName("The player who completes a city gets its goods, whoever scores it")
    void completionTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        // the foundation (3, 3) has a castle in the north; the tile above it shows wine and has castles in the south and west
        game.placeTile(TileType.CastleEdgeWine, TileRotation.TILTED_LEFT, 3, 2);
        game.state().placeMeeple(GridDirection.SOUTH, MeepleKind.STANDARD); // the first player owns the city
        assertEquals(0, first.getGoodsCount(Goods.WINE), "The city is not complete");
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.TILTED_RIGHT, 2, 2); // the second player closes it

        assertEquals(1, second.getGoodsCount(Goods.WINE));
        assertEquals(0, first.getGoodsCount(Goods.WINE));
        assertEquals(6, first.getScore(), "The city of three tiles scores 2 points per tile for its owner, as usual");
    }

    @Test
    @DisplayName("The supply of goods runs out, and the player with the most tokens of a kind scores 10 points")
    void endScoringTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        round.awardGoods(first, java.util.Map.of(Goods.WINE, 8));
        round.awardGoods(second, java.util.Map.of(Goods.WINE, 3, Goods.CLOTH, 1));
        assertEquals(1, second.getGoodsCount(Goods.WINE), "Only nine wine tokens exist");
        assertEquals(0, round.goodsLeft(Goods.WINE));

        round.scoreGoods();
        assertEquals(10, first.getScore(), "Eight wine against one");
        assertEquals(10, second.getScore(), "The cloth");

        round.awardGoods(first, java.util.Map.of(Goods.CLOTH, 1));
        int before = first.getScore();
        round.scoreGoods();
        assertEquals(before + 20, first.getScore(), "A tie gives both players the points: wine and cloth");
    }

    @Test
    @DisplayName("A tile that continues the feature of the builder gives a second turn, and the builder returns")
    void builderTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        assertTrue(first.hasSpecialMeeple(MeepleKind.BUILDER));
        assertTrue(first.hasSpecialMeeple(MeepleKind.PIG));
        game.placeTile(TileType.CastleEdgeWine, TileRotation.TILTED_LEFT, 3, 2);
        game.state().placeMeeple(GridDirection.SOUTH, MeepleKind.STANDARD, MeepleKind.BUILDER);
        assertFalse(first.hasSpecialMeeple(MeepleKind.BUILDER), "The builder stands next to the knight");
        assertEquals(MeepleKind.BUILDER, first.getPlacedMeeples().get(0).getCompanion().getKind());
        assertEquals(second, game.getRound().getActivePlayer());

        game.placeTileWithoutMeeple(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3);
        assertEquals(first, game.getRound().getActivePlayer());
        game.placeTileWithoutMeeple(TileType.CastleEdge, TileRotation.UP, 2, 2); // the city grows and stays open
        assertEquals(first, game.getRound().getActivePlayer(), "The builder grants a second turn");
        assertTrue(first.hasSpecialMeeple(MeepleKind.BUILDER), "The builder is back in the supply");
        assertTrue(first.getPlacedMeeples().get(0).getCompanion() == null);

        game.placeTileWithoutMeeple(TileType.Road, TileRotation.TILTED_RIGHT, 5, 3);
        assertEquals(second, game.getRound().getActivePlayer(), "There is no third turn");
    }

    @Test
    @DisplayName("A tile that continues the builder's city and completes it still gives the second turn")
    void builderCompletionTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        game.placeTile(TileType.CastleEdgeWine, TileRotation.TILTED_LEFT, 3, 2);
        game.state().placeMeeple(GridDirection.SOUTH, MeepleKind.STANDARD, MeepleKind.BUILDER);
        game.placeTileWithoutMeeple(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3); // the second player

        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.TILTED_RIGHT, 2, 2); // closes the city of the builder

        assertEquals(6, first.getScore(), "The city of three tiles scores as usual");
        assertEquals(1, first.getGoodsCount(Goods.WINE), "The player who completes the city gets its goods");
        assertTrue(first.getPlacedMeeples().isEmpty(), "The knight returned");
        assertEquals(first, game.getRound().getActivePlayer(), "The builder was set aside before the scoring, so the player has a second turn");
        assertTrue(first.hasSpecialMeeple(MeepleKind.BUILDER), "The builder is back in the supply");
    }

    @Test
    @DisplayName("A completed city without an emblem does not score the pigs")
    void pigWithoutEmblemTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        game.placeTile(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3);
        game.state().placeMeeple(GridDirection.NORTH, MeepleKind.STANDARD, MeepleKind.PIG);
        game.placeTileWithoutMeeple(TileType.CastleEdge, TileRotation.UPSIDE_DOWN, 3, 2);
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.TILTED_RIGHT, 2, 2); // completes the city, which shows no emblem

        assertEquals(0, first.getScore(), "Nobody lives in the city and the pigs do not score");
        assertFalse(first.hasSpecialMeeple(MeepleKind.PIG), "The pig stays next to its farmer");
    }

    @Test
    @DisplayName("A builder and a pig only fit next to a meeple on a matching feature")
    void companionFitTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        game.placeTile(TileType.CastleEdgeWine, TileRotation.TILTED_LEFT, 3, 2);
        Tile tile = game.getGrid().getSpot(3, 2).getTile();
        assertTrue(tile.allowsCompanion(GridDirection.SOUTH, first, MeepleKind.STANDARD, MeepleKind.BUILDER));
        assertFalse(tile.allowsCompanion(GridDirection.SOUTH, first, MeepleKind.STANDARD, MeepleKind.PIG), "The pig belongs on a field");
        assertTrue(tile.allowsCompanion(GridDirection.NORTH, first, MeepleKind.STANDARD, MeepleKind.PIG));
        assertFalse(tile.allowsCompanion(GridDirection.NORTH, first, MeepleKind.STANDARD, MeepleKind.BUILDER));
    }

    @Test
    @DisplayName("A completed city with an emblem scores the pig for its field, and the pig returns while the farmer stays")
    void pigTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        game.placeTile(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3);
        game.state().placeMeeple(GridDirection.NORTH, MeepleKind.STANDARD, MeepleKind.PIG);
        assertFalse(first.hasSpecialMeeple(MeepleKind.PIG));
        game.placeTileWithoutMeeple(TileType.CastleEdgePennant, TileRotation.UPSIDE_DOWN, 3, 2);
        assertEquals(0, first.getScore(), "The city is not complete");
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.TILTED_RIGHT, 2, 2);

        assertEquals(3, first.getScore(), "Three points for the one completed city next to the field");
        assertTrue(first.hasSpecialMeeple(MeepleKind.PIG));
        assertEquals(1, first.getPlacedMeeples().size(), "The farmer stays");
        assertTrue(first.getPlacedMeeples().get(0).getCompanion() == null);
    }

    @Test
    @DisplayName("The record keeps the builder and the pig of a move")
    void recordTest() {
        Move builder = new Move(TileType.CastleWall, TileRotation.UP, 3, 2, GridDirection.NORTH, MeepleKind.STANDARD, MeepleKind.BUILDER);
        Move pig = new Move(TileType.Road, TileRotation.UP, 4, 3, GridDirection.WEST, MeepleKind.LARGE, MeepleKind.PIG);
        GameRecord record = GameRecord.start(new GameSettings(), 2, 5L).withDecisions(List.of(builder, pig));
        assertEquals(record, GameRecord.parse(record.toText()));
        assertTrue(record.toText().contains("move CastleWall UP 3 2 NORTH standard +builder\n"));
        assertTrue(record.toText().contains("move Road UP 4 3 WEST large +pig\n"));
    }

    @Test
    @DisplayName("Games of computer players with goods, builders and pigs can be replayed")
    void replayTest() {
        int companions = 0;
        int goods = 0;
        for (long seed = 1; seed <= 6; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(11);
            settings.setGridHeight(11);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            Expansion.TRADERS_AND_BUILDERS.addTo(settings.getTileDistribution());
            settings.setPlayerComputerControlled(true, 0);
            settings.setPlayerComputerControlled(true, 1);
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            machine.getCurrentState().newRound(2);
            GameRecord record = machine.getRecorder().getRecord().orElseThrow();
            assertFalse(record.scores().isEmpty(), "State " + machine.getCurrentState().getClass().getSimpleName() + ", stack "
                    + machine.getTileStack().getSize() + ", decisions " + record.decisions().size());
            companions += record.decisions().stream().filter(it -> it instanceof Move move && move.companion() != null).count();
            goods += machine.getRound().goodsLeft(Goods.WINE) < Goods.WINE.getSupply() ? 1 : 0;
            GameRecord replayed = GameReplay.play(record, TestUserInterface.create(false));
            assertEquals(record.toText(), replayed.toText(), "Seed " + seed);
        }
        assertTrue(companions > 0, "The AI should place a builder or pig in some of the games");
        assertTrue(goods > 0, "The wine of some games is traded");
    }
}
