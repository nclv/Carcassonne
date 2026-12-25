package carcassonne.model.ai;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import carcassonne.model.Meeple;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.Tower;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;

/**
 * The choices of the computer players in The Tower. They build a floor when it captures a meeple of an opponent, and
 * the more valuable the meeple is, the more they give up for it: a floor replaces the meeple of the turn only for a
 * large meeple or for an exchange.
 */
final class TowerValue {
    private static final int OWN_MEEPLE = -5;
    private static final int EXCHANGE_BONUS = 4;
    private static final int THRESHOLD_WITHOUT_MEEPLE = 2;
    private static final int THRESHOLD_WITH_MEEPLE = 5;

    private TowerValue() {
        // private constructor ensures non-instantiability!
    }

    static Optional<Tower.Action> chooseAction(ArtificialIntelligence ai, Player player, Grid grid) {
        if (player.getTowerFloors() == 0) {
            return Optional.empty();
        }
        boolean meepleIsPlanned = ai.getCurrentMove().filter(AbstractCarcassonneMove::involvesMeeplePlacement).isPresent();
        int needed = meepleIsPlanned ? THRESHOLD_WITH_MEEPLE : THRESHOLD_WITHOUT_MEEPLE;
        Tile bestTower = null;
        int best = needed - 1;
        for (Tile tile : Tower.floorTargets(grid)) {
            for (Tower.Capture capture : Tower.captureTargets(grid, tile, tile.getTowerFloors() + 1)) {
                int value = of(capture, player, grid);
                if (value > best) {
                    best = value;
                    bestTower = tile;
                }
            }
        }
        if (bestTower == null) {
            return Optional.empty();
        }
        return Optional.of(new Tower.Action(bestTower.getGridSpot().getX(), bestTower.getGridSpot().getY(), false));
    }

    static Optional<Tower.Capture> chooseCapture(Player player, Grid grid, List<Tower.Capture> options) {
        return options.stream().filter(it -> of(it, player, grid) > 0).max(Comparator.comparingInt(it -> of(it, player, grid)));
    }

    static Optional<Tower.Ransom> chooseRansom(Player player, Round round) {
        if (round.hasBoughtBack() || player.getScore() < 2 * Tower.RANSOM) {
            return Optional.empty();
        }
        return Tower.ransoms(round, player).stream().max(Comparator.comparingInt((Tower.Ransom it) -> new Prisoner(player, it.kind()).value()))
                .filter(it -> player.getFreeMeeples() <= 1 || new Prisoner(player, it.kind()).value() >= 3);
    }

    // what it is worth to capture a meeple: nothing for an own meeple, the strength of the meeple of an opponent and a
    // bonus when the
    // opponent holds a meeple of the player that is exchanged for it
    private static int of(Tower.Capture capture, Player player, Grid grid) {
        Tile tile = grid.getSpot(capture.x(), capture.y()).getTile();
        Meeple meeple = capture.onTower() ? tile.getTowerMeeple() : tile.getMeeple();
        if (meeple.getOwner() == player) {
            return OWN_MEEPLE;
        }
        int value = 2 * new Prisoner(meeple.getOwner(), meeple.getKind()).value();
        if (meeple.getOwner().getPrisoners().stream().anyMatch(it -> it.owner() == player)) {
            value += EXCHANGE_BONUS;
        }
        return capture.onTower() ? value + 1 : value;
    }
}
