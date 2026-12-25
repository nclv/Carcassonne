package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.testutils.TestUserInterface;

/**
 * Whole games of computer players with every expansion at once. After every change of the state, every piece of every
 * player is somewhere exactly once, no score is negative and the floors and ingots are all accounted for. The games are
 * replayed from their records.
 */
class ExpansionsInteractionTest {
    private static final int GRID = 15;
    private static final int GAMES_PER_PLAYER_COUNT = 2;
    private static final List<MeepleKind> UNIQUE_KINDS = List.of(MeepleKind.LARGE, MeepleKind.MAYOR, MeepleKind.WAGON, MeepleKind.BARN,
            MeepleKind.PIG);

    private record Counters(int towerDecisions, int goldChoices, int wagonMoves, int doubleTurnsOrGoods) {
    }

    private static GameSettings settingsFor(int players, long seed) {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setGridWidth(GRID);
        settings.setGridHeight(GRID);
        settings.setNumberOfPlayers(players);
        settings.setTilesPerPlayer(1);
        settings.setTileStackSeed(seed);
        settings.setStackSizeMultiplier(2);
        TileDistributionPreset.OFFICIAL_ALL.applyTo(settings.getTileDistribution());
        for (int player = 0; player < players; player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        return settings;
    }

    private static void check(Round round, Grid grid, GameSettings settings, List<String> problems, String where) {
        int floorsOnBoard = 0;
        int ingotsOnBoard = 0;
        for (int x = 0; x < grid.getWidth(); x++) {
            for (int y = 0; y < grid.getHeight(); y++) {
                if (grid.getSpot(x, y).isOccupied()) {
                    Tile tile = grid.getSpot(x, y).getTile();
                    floorsOnBoard += tile.getTowerFloors();
                    ingotsOnBoard += tile.getGoldIngots();
                    if (tile.getTowerMeeple() != null && tile.getTowerFloors() == 0) {
                        problems.add(where + ": a meeple stands on a tower without floors at " + x + "," + y);
                    }
                }
            }
        }
        int floorsLeft = 0;
        int ingotsCollected = 0;
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            Player player = round.getPlayer(seat);
            floorsLeft += player.getTowerFloors();
            ingotsCollected += player.getGold();
            if (player.getScore() < 0) {
                problems.add(where + ": player " + seat + " has the score " + player.getScore());
            }
            checkPieces(round, player, problems, where);
        }
        if (settings.isTowerEnabled() && floorsOnBoard + floorsLeft != round.getPlayerCount() * Tower.floorsPerPlayer(round.getPlayerCount())) {
            problems.add(where + ": " + floorsOnBoard + " floors on the board and " + floorsLeft + " left");
        }
        if (settings.isGoldMinesEnabled() && ingotsOnBoard + ingotsCollected + round.goldLeft() != Round.GOLD_SUPPLY) {
            problems.add(where + ": " + ingotsOnBoard + " ingots on tiles, " + ingotsCollected + " collected");
        }
    }

    private static void checkPieces(Round round, Player player, List<String> problems, String where) {
        List<Prisoner> held = new ArrayList<>();
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            round.getPlayer(seat).getPrisoners().stream().filter(it -> it.owner() == player).forEach(held::add);
        }
        long placedStandard = player.getPlacedMeeples().stream().filter(it -> it.getKind() == MeepleKind.STANDARD).count();
        long heldStandard = held.stream().filter(it -> it.kind() == MeepleKind.STANDARD).count();
        if (player.getFreeMeeples() + placedStandard + heldStandard != GameSettings.MAXIMAL_MEEPLES) {
            problems.add(where + ": player " + player.getNumber() + " has " + player.getFreeMeeples() + " free, " + placedStandard + " placed and "
                    + heldStandard + " captured standard meeples");
        }
        for (MeepleKind kind : UNIQUE_KINDS) {
            long free = player.hasSpecialMeeple(kind) ? 1 : 0;
            long placed = player.getPlacedMeeples().stream().filter(it -> it.getKind() == kind).count()
                    + player.getPlacedMeeples().stream().filter(it -> it.getCompanion() != null && it.getCompanion().getKind() == kind).count();
            long captured = held.stream().filter(it -> it.kind() == kind).count();
            if (free + placed + captured != 1) {
                problems.add(where + ": player " + player.getNumber() + " has " + free + " free, " + placed + " placed and " + captured + " captured "
                        + kind);
            }
        }
        for (Meeple meeple : player.getPlacedMeeples()) {
            if (meeple.getCompanion() != null && !meeple.isPlaced()) {
                problems.add(where + ": an unplaced meeple of player " + player.getNumber() + " keeps its companion");
            }
        }
    }

    private static Counters play(int players, long seed, List<String> problems) {
        GameSettings settings = settingsFor(players, seed);
        StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                new RuleBasedAI(settings, new Random(seed)), settings, false);
        String where = players + " players, seed " + seed;
        int[] changes = {0};
        machine.setStateChangeListener(() -> {
            if (machine.getGrid() != null && machine.getRound() != null && problems.size() < 20) {
                changes[0]++;
                check(machine.getRound(), machine.getGrid(), settings, problems, where + ", change " + changes[0]);
            }
        });
        machine.getCurrentState().newRound(players);
        GameRecord record = machine.getRecorder().getRecord().orElseThrow();
        assertFalse(record.scores().isEmpty(), where + " did not end");
        GameRecord replayed = GameReplay.play(record, TestUserInterface.create(false));
        assertEquals(record.toText(), replayed.toText(), where + ": the replay differs");
        long tower = record.decisions().stream()
                .filter(it -> it instanceof GameRecord.TowerFloor || it instanceof GameRecord.TowerMeeple || it instanceof GameRecord.BuyBack)
                .count();
        long gold = record.decisions().stream().filter(GameRecord.Gold.class::isInstance).count();
        long wagons = record.decisions().stream().filter(GameRecord.Wagon.class::isInstance).count();
        long goods = 0;
        for (int seat = 0; seat < players; seat++) {
            for (Goods kind : Goods.values()) {
                goods += machine.getRound().getPlayer(seat).getGoodsCount(kind);
            }
        }
        return new Counters((int) tower, (int) gold, (int) wagons, (int) goods);
    }

    @Test
    @DisplayName("Games with every expansion keep every piece, floor and ingot accounted for and can be replayed, for two to five players")
    void everyExpansionTest() {
        List<String> problems = new ArrayList<>();
        int tower = 0;
        int gold = 0;
        int wagons = 0;
        int goods = 0;
        for (int players = 2; players <= GameSettings.MAXIMAL_PLAYERS; players++) {
            for (long seed = 1; seed <= GAMES_PER_PLAYER_COUNT; seed++) {
                Counters counters = play(players, seed, problems);
                tower += counters.towerDecisions();
                gold += counters.goldChoices();
                wagons += counters.wagonMoves();
                goods += counters.doubleTurnsOrGoods();
            }
        }
        assertEquals(List.of(), problems);
        assertTrue(tower > 0 && gold > 0 && wagons > 0 && goods > 0,
                "Every expansion is used: " + tower + " tower decisions, " + gold + " gold choices, " + wagons + " wagon moves, " + goods + " goods");
    }

    @Test
    @DisplayName("The same holds with fortifying, split scoring and the old scoring of Inns and Cathedrals")
    void optionsTest() {
        List<String> problems = new ArrayList<>();
        for (long seed = 11; seed <= 13; seed++) {
            GameSettings settings = settingsFor(3, seed);
            settings.setAllowFortifying(true);
            settings.setSplitPatternScore(true);
            settings.setEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS, true);
            settings.setEnabled(RuleOption.KING_AND_ROBBER, true);
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            String where = "options, seed " + seed;
            machine.setStateChangeListener(() -> {
                if (machine.getGrid() != null && machine.getRound() != null && problems.size() < 20) {
                    check(machine.getRound(), machine.getGrid(), settings, problems, where);
                }
            });
            machine.getCurrentState().newRound(3);
            GameRecord record = machine.getRecorder().getRecord().orElseThrow();
            assertFalse(record.scores().isEmpty(), where + " did not end");
            assertEquals(record.toText(), GameReplay.play(record, TestUserInterface.create(false)).toText(), where);
        }
        assertEquals(List.of(), problems);
    }
}
