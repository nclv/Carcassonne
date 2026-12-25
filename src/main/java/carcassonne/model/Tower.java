package carcassonne.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;

/**
 * The rules of The Tower: how many floors each player has, which tiles can get a floor, which meeples a tower can
 * capture, what happens to a captured meeple and what a player pays to buy a meeple back.
 */
public final class Tower {
    /** The points that a player pays to buy back a captured meeple. */
    public static final int RANSOM = 3;
    private static final int[] FLOORS_BY_PLAYERS = {0, 0, 10, 9, 7, 6, 5};

    /**
     * A turn action with a tower instead of a meeple on a feature.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     * @param meeple is true to put a meeple on the tower, false to build a floor.
     */
    public record Action(int x, int y, boolean meeple) {
    }

    /**
     * A meeple that a tower can capture.
     * @param x is the x coordinate of the tile.
     * @param y is the y coordinate of the tile.
     * @param onTower is true for the meeple on the tower of the tile, false for the meeple on a feature of the tile.
     */
    public record Capture(int x, int y, boolean onTower) {
    }

    /**
     * A prisoner that goes back to its owner.
     * @param jailer is the player who held it.
     * @param prisoner is the meeple.
     */
    public record Release(Player jailer, Prisoner prisoner) {
    }

    /**
     * What happened when a meeple was captured.
     * @param captured is the meeple that was captured.
     * @param releases are the prisoners that went back to their owners: the own meeple of a player who captured it, or the
     * two meeples of an exchange.
     */
    public record Outcome(Prisoner captured, List<Release> releases) {
    }

    /**
     * A prisoner of another player that a player can buy back.
     * @param jailer is the player who holds the meeple.
     * @param kind is the kind of the meeple.
     */
    public record Ransom(Player jailer, MeepleKind kind) {
    }

    private Tower() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Returns the number of tower floors that each player gets.
     * @param players is the number of players.
     * @return 10 floors for two players, 9 for three, 7 for four, 6 for five and 5 for six.
     */
    public static int floorsPerPlayer(int players) {
        return FLOORS_BY_PLAYERS[Math.max(2, Math.min(players, FLOORS_BY_PLAYERS.length - 1))];
    }

    /**
     * Checks whether a tower can capture a kind of meeple. The barn is not captured, and the builder and the pig are not
     * meeples of their own.
     * @param kind is the kind.
     * @return true for the standard and the large meeple, the mayor and the wagon.
     */
    public static boolean isCapturable(MeepleKind kind) {
        return kind == MeepleKind.STANDARD || kind == MeepleKind.LARGE || kind == MeepleKind.MAYOR || kind == MeepleKind.WAGON;
    }

    /**
     * Finds the tiles where a floor can be built: the tower foundation of any placed tile, and any tower that no meeple
     * closed.
     * @param grid is the grid.
     * @return the tiles, row by row.
     */
    public static List<Tile> floorTargets(Grid grid) {
        return towers(grid, false);
    }

    /**
     * Finds the towers where a meeple can stand: the ones with at least one floor that no meeple closed yet.
     * @param grid is the grid.
     * @return the tiles, row by row.
     */
    public static List<Tile> meepleTargets(Grid grid) {
        return towers(grid, true);
    }

    private static List<Tile> towers(Grid grid, boolean withFloors) {
        List<Tile> found = new ArrayList<>();
        for (int y = 0; y < grid.getHeight(); y++) {
            for (int x = 0; x < grid.getWidth(); x++) {
                GridSpot spot = grid.getSpot(x, y);
                if (spot.isOccupied() && spot.getTile().isTowerOpen() && (!withFloors || spot.getTile().getTowerFloors() > 0)) {
                    found.add(spot.getTile());
                }
            }
        }
        return found;
    }

    /**
     * Finds the meeples that the tower on a tile can capture. From the tile of the tower the tower reaches as many tiles in
     * each of the four directions as it has floors, also over empty spots and other towers.
     * @param grid is the grid.
     * @param tower is the tile of the tower.
     * @return the meeples, which are the ones of the tower tile first.
     */
    public static List<Capture> captureTargets(Grid grid, Tile tower) {
        return captureTargets(grid, tower, tower.getTowerFloors());
    }

    /**
     * Finds the meeples that a tower on a tile would reach with a number of floors.
     * @param grid is the grid.
     * @param tower is the tile of the tower.
     * @param reach is the number of floors, which is the number of tiles in each direction.
     * @return the meeples, which are the ones of the tower tile first.
     */
    public static List<Capture> captureTargets(Grid grid, Tile tower, int reach) {
        List<Capture> found = new ArrayList<>();
        int x = tower.getGridSpot().getX();
        int y = tower.getGridSpot().getY();
        for (int distance = 0; distance <= reach; distance++) {
            int[][] offsets = distance == 0 ? new int[][] {{0, 0}} : new int[][] {{0, -distance}, {distance, 0}, {0, distance}, {-distance, 0}};
            for (int[] offset : offsets) {
                int tileX = x + offset[0];
                int tileY = y + offset[1];
                if (tileX < 0 || tileY < 0 || tileX >= grid.getWidth() || tileY >= grid.getHeight() || grid.getSpot(tileX, tileY).isFree()) {
                    continue;
                }
                Tile tile = grid.getSpot(tileX, tileY).getTile();
                if (tile.getMeeple() != null && isCapturable(tile.getMeeple().getKind())) {
                    found.add(new Capture(tileX, tileY, false));
                }
                if (tile.getTowerMeeple() != null && isCapturable(tile.getTowerMeeple().getKind())) {
                    found.add(new Capture(tileX, tileY, true));
                }
            }
        }
        return found;
    }

    /**
     * Captures a meeple. A player who captures an own meeple puts it back into the supply. Otherwise the player holds it as
     * a prisoner, and if its owner holds a meeple of this player, the two are exchanged at once: this player takes back the
     * most valuable of them. The builder or pig next to the captured meeple goes back to its owner.
     * @param grid is the grid.
     * @param target is the meeple.
     * @param capturer is the player who built the floor.
     * @return what happened to the prisoners.
     */
    public static Outcome capture(Grid grid, Capture target, Player capturer) {
        Tile tile = grid.getSpot(target.x(), target.y()).getTile();
        Meeple meeple = target.onTower() ? tile.captureTowerMeeple() : tile.captureMeeple();
        Prisoner prisoner = new Prisoner(meeple.getOwner(), meeple.getKind());
        List<Release> releases = new ArrayList<>();
        capturer.addPrisoner(prisoner);
        Player owner = prisoner.owner();
        if (owner == capturer) {
            capturer.releasePrisoner(prisoner);
            releases.add(new Release(capturer, prisoner));
        } else {
            owner.getPrisoners().stream().filter(it -> it.owner() == capturer).max(Comparator.comparingInt(Prisoner::value)).ifPresent(exchanged -> {
                owner.releasePrisoner(exchanged);
                capturer.releasePrisoner(prisoner);
                releases.add(new Release(owner, exchanged));
                releases.add(new Release(capturer, prisoner));
            });
        }
        return new Outcome(prisoner, releases);
    }

    /**
     * Lists the meeples of a player that other players hold, which the player can buy back.
     * @param round is the round.
     * @param payer is the player.
     * @return one entry for each jailer and kind of meeple.
     */
    public static List<Ransom> ransoms(Round round, Player payer) {
        List<Ransom> found = new ArrayList<>();
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            Player jailer = round.getPlayer(seat);
            for (Prisoner prisoner : jailer.getPrisoners()) {
                Ransom ransom = new Ransom(jailer, prisoner.kind());
                if (prisoner.owner() == payer && !found.contains(ransom)) {
                    found.add(ransom);
                }
            }
        }
        return found;
    }

    /**
     * Lets a player buy back a meeple: the player pays the ransom to the jailer and the meeple returns to the supply.
     * @param payer is the player who owns the meeple.
     * @param jailer is the player who holds it.
     * @param kind is the kind of the meeple.
     * @return false if the jailer does not hold such a meeple or the player has not enough points, so nothing happened.
     */
    public static boolean buyBack(Player payer, Player jailer, MeepleKind kind) {
        Prisoner prisoner = new Prisoner(payer, kind);
        if (payer == jailer || payer.getScore() < RANSOM || !jailer.getPrisoners().contains(prisoner)) {
            return false;
        }
        payer.addPoints(-RANSOM, TerrainType.OTHER); // like the goods and the gold, the ransom is a bonus that no feature scores
        jailer.addPoints(RANSOM, TerrainType.OTHER);
        jailer.releasePrisoner(prisoner);
        return true;
    }
}
