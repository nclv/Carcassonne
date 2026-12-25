package carcassonne.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import carcassonne.model.grid.Grid;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * An object of the round class simulates a game round. It does not actively control the game. It represents the round
 * and its information in an object.
 * @author Timur Saglam
 */
public class Round {

    private static final String NOTHING = "";
    private static final int GOODS_POINTS = 10;
    /** The number of gold ingots of The Gold Mines. */
    public static final int GOLD_SUPPLY = 16;
    private static final int GOLD_FEW = 3; // up to this many ingots, each one scores one point
    private static final int GOLD_SOME = 6;
    private static final int GOLD_MANY = 9;
    private static final String SQUARE_BRACKETS = "[\\[\\]]";

    private int activePlayerIndex;
    private final Grid grid;
    private Player[] players;
    private final int playerCount;
    private final TileStack tileStack;
    private final boolean[] handBackAtNextTurn = new boolean[GameSettings.MAXIMAL_PLAYERS];
    private final KingAndRobber kingAndRobber = new KingAndRobber();
    private final Deque<WagonJump> wagonJumps = new ArrayDeque<>();
    private int goldOnBoard;
    private boolean boughtBack;

    /**
     * Simple constructor that creates the grid, the tile stack and the players.
     * @param playerCount is the amount of players of the round.
     * @param tileStack is the stack of tiles.
     * @param grid is the grid of the round.
     * @param settings are the {@link GameSettings}.
     */
    public Round(int playerCount, TileStack tileStack, Grid grid, GameSettings settings) {
        this.grid = grid;
        this.playerCount = playerCount;
        this.tileStack = tileStack;
        createPlayers(settings);
    }

    /**
     * Getter for the King and Robber tokens of the round, which only matter if the settings include them.
     * @return the tokens.
     */
    public KingAndRobber getKingAndRobber() {
        return kingAndRobber;
    }

    /**
     * Getter for the active players of the round.
     * @return the players whose turn it is.
     */
    public Player getActivePlayer() {
        return players[activePlayerIndex];
    }

    /**
     * Checks if there are any human players in a match.
     * @return true if at least human player is taking part.
     */
    public boolean hasHumanPlayers() {
        return Arrays.stream(players).anyMatch(it -> !it.isComputerControlled());
    }

    /**
     * Getter for a specific players of the round.
     * @param playerNumber is the number of the specific players.
     * @return returns the players.
     */
    public Player getPlayer(int playerNumber) {
        return players[playerNumber];
    }

    /**
     * Getter for the amount of players in the round.
     * @return the amount of players.
     */
    public int getPlayerCount() {
        return playerCount;
    }

    /**
     * Method determines the winning players by the highest score.
     * @return a list of names of the winning players.
     */
    public String winningPlayers() {
        List<String> winnerList = new LinkedList<>();
        int maxScore = 0;
        for (Player player : players) {
            if (player.getScore() >= maxScore) {
                if (player.getScore() > maxScore) {
                    winnerList.clear();
                }
                winnerList.add(player.getName());
                maxScore = player.getScore();
            }
        }
        return winnerList.toString().replaceAll(SQUARE_BRACKETS, NOTHING);
    }

    /**
     * Checks whether the game round is over. A game round is over if the grid is full or the stack of tiles is empty (no
     * tiles left) and no player can place an abbey tile in a hole anymore.
     * @return true if the game is over.
     */
    public boolean isOver() {
        return grid.isFull() || tileStack.isEmpty() && Arrays.stream(players).allMatch(Player::hasEmptyHand) && !isAbbeyPlaceable();
    }

    /**
     * Checks whether a player cannot take a turn because the land tiles are gone and the player has no abbey to place. The
     * game ends if this happens to the player whose turn it is while abbeys are left, even if other players still have
     * theirs.
     * @param player is the player in question.
     * @return true if the tiles are gone and the player can place no abbey.
     */
    public boolean isOutOfTiles(Player player) {
        return tileStack.isEmpty() && Arrays.stream(players).allMatch(Player::hasEmptyHand) && !(player.hasAbbey() && grid.hasHole());
    }

    /**
     * Checks whether the abbey of a player can be placed, which needs a hole in the grid.
     * @return true if a player has an abbey and there is a hole.
     */
    public boolean isAbbeyPlaceable() {
        return Arrays.stream(players).anyMatch(Player::hasAbbey) && grid.hasHole();
    }

    /**
     * Returns how many goods tokens of a kind are left in the supply.
     * @param kind is the kind of goods.
     * @return the number of tokens that no player has.
     */
    public int goodsLeft(Goods kind) {
        return kind.getSupply() - Arrays.stream(players).mapToInt(it -> it.getGoodsCount(kind)).sum();
    }

    /**
     * Gives goods tokens from the supply to a player, as far as the supply lasts.
     * @param player is the player who completed the city.
     * @param goods are the number of symbols per kind of goods that the city shows.
     */
    public void awardGoods(Player player, Map<Goods, Integer> goods) {
        goods.forEach((kind, count) -> player.addGoods(kind, Math.min(count, goodsLeft(kind))));
    }

    /**
     * Scores the goods at the end of the game: for each kind, every player with the most tokens of it gets 10 points.
     */
    public void scoreGoods() {
        for (Goods kind : Goods.values()) {
            int most = Arrays.stream(players).mapToInt(it -> it.getGoodsCount(kind)).max().orElse(0);
            for (Player player : players) {
                if (most > 0 && player.getGoodsCount(kind) == most) {
                    player.addPoints(GOODS_POINTS, TerrainType.CASTLE);
                }
            }
        }
    }

    /**
     * Returns how many gold ingots are left in the supply.
     * @return the number of ingots that neither lie on a tile nor belong to a player.
     */
    public int goldLeft() {
        return GOLD_SUPPLY - goldOnBoard - Arrays.stream(players).mapToInt(Player::getGold).sum();
    }

    /**
     * Puts a gold ingot from the supply on a tile, if the supply has one.
     * @param tile is the tile.
     * @return true if an ingot was placed.
     */
    public boolean placeGold(Tile tile) {
        if (goldLeft() <= 0) {
            return false;
        }
        tile.addGoldIngot();
        goldOnBoard++;
        return true;
    }

    /**
     * Gives the gold ingots on the tiles of a completed feature to the owners of the feature. The ingots go piece by piece
     * to the owners, clockwise and starting with the active player.
     * @param tiles are the tiles of the feature.
     * @param owners are the players with the majority on the feature.
     * @return the tiles that had ingots, which have none now.
     */
    public List<Tile> awardGold(Collection<Tile> tiles, Collection<Player> owners) {
        List<Tile> changed = new ArrayList<>();
        if (owners.isEmpty()) {
            return changed;
        }
        int first = getActivePlayer().getNumber();
        List<Player> order = owners.stream().sorted(Comparator.comparingInt(it -> (it.getNumber() - first + playerCount) % playerCount)).toList();
        int total = 0;
        for (Tile tile : tiles) {
            int taken = tile.takeGoldIngots();
            if (taken > 0) {
                changed.add(tile);
                total += taken;
            }
        }
        goldOnBoard -= total;
        for (int piece = 0; piece < total; piece++) {
            order.get(piece % order.size()).addGold(1);
        }
        return changed;
    }

    /**
     * Returns the points that each gold ingot is worth for a player who has a number of them.
     * @param ingots is the number of gold ingots of the player.
     * @return 1 for up to 3 ingots, 2 for 4 to 6, 3 for 7 to 9 and 4 for more.
     */
    public static int pointsPerGoldIngot(int ingots) {
        if (ingots <= GOLD_FEW) {
            return 1;
        }
        if (ingots <= GOLD_SOME) {
            return 2;
        }
        return ingots <= GOLD_MANY ? 3 : 4;
    }

    /**
     * Scores the gold at the end of the game: the ingots that still lie on tiles are discarded, and every player scores for
     * each collected ingot as many points as {@link #pointsPerGoldIngot(int)} gives for the number of collected ingots.
     */
    public void scoreGold() {
        for (Player player : players) {
            player.addPoints(player.getGold() * pointsPerGoldIngot(player.getGold()), TerrainType.CASTLE); // like the goods, in the castle column of
                                                                                                           // the statistics
        }
    }

    /**
     * Queues the wagons that were returned at the end of a turn, in the order in which their owners move them.
     * @param jumps are the wagons.
     */
    public void addWagonJumps(List<WagonJump> jumps) {
        wagonJumps.addAll(jumps);
    }

    /**
     * Takes the next wagon whose owner may move it.
     * @return the wagon, or null if there is none.
     */
    public WagonJump pollWagonJump() {
        return wagonJumps.poll();
    }

    /**
     * Checks whether returned wagons wait for their owners to move them.
     * @return true if there are some.
     */
    public boolean hasWagonJumps() {
        return !wagonJumps.isEmpty();
    }

    /**
     * Checks whether the active player already bought back a meeple in this turn, which is allowed once.
     * @return true if a meeple was bought back.
     */
    public boolean hasBoughtBack() {
        return boughtBack;
    }

    /**
     * Lets the active player buy back a meeple, if the turn has no ransom yet and the points and the prisoner are there.
     * @param jailer is the player who holds the meeple.
     * @param kind is the kind of the meeple.
     * @return true if the meeple was bought back.
     */
    public boolean buyBack(Player jailer, MeepleKind kind) {
        if (boughtBack || !Tower.buyBack(getActivePlayer(), jailer, kind)) {
            return false;
        }
        boughtBack = true;
        return true;
    }

    /**
     * Method the starts the turn of the next players a draws a tile from the stack. A player whose builder waits next to
     * the stacks has a second turn instead, and gets the builder back.
     */
    public void nextTurn() {
        if (players[activePlayerIndex].takeBuilderBack()) {
            return;
        }
        activePlayerIndex = ++activePlayerIndex % players.length;
        boughtBack = false; // a second turn of the builder is still the same turn
        for (int i = 0; i < players.length; i++) {
            if (handBackAtNextTurn[i]) {
                handBackAtNextTurn[i] = false;
                players[i].setComputerControlled(false);
            }
        }
    }

    /**
     * Lets a player that the computer plays for the moment, because the human left, be played by the human again from the
     * next turn on. The turn that is going on is finished by the computer.
     * @param playerNumber is the number of the player.
     */
    public void handBackAtNextTurn(int playerNumber) {
        handBackAtNextTurn[playerNumber] = true;
    }

    /**
     * Lets the computer play a player for the rest of the round and cancels a hand back that was planned.
     * @param playerNumber is the number of the player.
     */
    public void giveToComputer(int playerNumber) {
        handBackAtNextTurn[playerNumber] = false;
        players[playerNumber].setComputerControlled(true);
    }

    /**
     * creates the players objects and sets the first players as active players. The maximum is limited by
     * GameOptions.MAXIMAL_PLAYERS.
     */
    private void createPlayers(GameSettings settings) {
        if (playerCount <= 1 || playerCount > GameSettings.MAXIMAL_PLAYERS) {
            throw new IllegalArgumentException(playerCount + " is not a valid players count");
        }
        players = new Player[playerCount]; // initialize the players array.
        for (int i = 0; i < players.length; i++) {
            players[i] = new Player(i, settings); // create the players.
            if (settings.isTowerEnabled()) {
                players[i].setTowerFloors(Tower.floorsPerPlayer(playerCount));
            }
        }
    }
}
