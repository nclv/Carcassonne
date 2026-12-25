package carcassonne.model.ai;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import carcassonne.model.Player;
import carcassonne.model.Round;
import carcassonne.model.Tower;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;

/**
 * An AI that forwards to another AI, which can be replaced while the game logic keeps its reference. It lets the game
 * controller play a recorded game with a different AI and return to the normal one afterwards.
 */
public class SwitchingAI implements ArtificialIntelligence {
    private final ArtificialIntelligence defaultAI;
    private ArtificialIntelligence current;

    /**
     * Creates the AI.
     * @param defaultAI is the AI that is used until another one is set.
     */
    public SwitchingAI(ArtificialIntelligence defaultAI) {
        this.defaultAI = defaultAI;
        current = defaultAI;
    }

    /**
     * Forwards all further calls to another AI.
     * @param ai is the AI to use.
     */
    public void use(ArtificialIntelligence ai) {
        current = ai;
    }

    /**
     * Forwards all further calls to the AI given in the constructor again.
     */
    public void useDefault() {
        current = defaultAI;
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return current.getCurrentMove();
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        return current.calculateBestMoveFor(tiles, player, grid, stack);
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        return current.chooseTileToDrop(tiles);
    }

    @Override
    public Optional<WagonTarget> chooseWagonTarget(Player player, Grid grid, List<WagonTarget> targets) {
        return current.chooseWagonTarget(player, grid, targets);
    }

    @Override
    public Tile chooseGoldTile(Player player, Grid grid, List<Tile> candidates) {
        return current.chooseGoldTile(player, grid, candidates);
    }

    @Override
    public Optional<Tower.Action> chooseTowerAction(Player player, Grid grid) {
        return current.chooseTowerAction(player, grid);
    }

    @Override
    public Optional<Tower.Capture> chooseCapture(Player player, Grid grid, List<Tower.Capture> options) {
        return current.chooseCapture(player, grid, options);
    }

    @Override
    public Optional<Tower.Ransom> chooseBuyBack(Player player, Round round) {
        return current.chooseBuyBack(player, round);
    }
}
