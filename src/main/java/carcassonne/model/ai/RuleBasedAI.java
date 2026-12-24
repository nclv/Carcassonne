package carcassonne.model.ai;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.Grid;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

public class RuleBasedAI implements ArtificialIntelligence {
    private static final int UPPER_BOUND = 75; // tiles for max required field value
    private static final int LOWER_BOUND = 25; // tiles for min required field value
    private static final double OFFSET = 0.5;
    private static final double MEEPLE_VALUE_FACTOR = 0.5;
    private static final double LAST_MEEPLE_INCENTIVE = 2.5;
    private static final String EMPTY_COLLECTION = "Cannot choose random element from empty collection!";
    private static final double EPSILON = 0.01;
    private static final double ABBEY_THRESHOLD = 5; // default points a move with the abbey needs while there are other tiles
    private final GameSettings settings;
    private final Random random;
    private Optional<AbstractCarcassonneMove> currentMove;

    public RuleBasedAI(GameSettings settings) {
        this(settings, new Random());
    }

    /**
     * Creates the AI with a specific source of randomness, which makes its choices among equal moves reproducible.
     * @param settings are the game settings.
     * @param random is the random source for choosing among equally good moves.
     */
    public RuleBasedAI(GameSettings settings, Random random) {
        this.settings = settings;
        this.random = random;
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        currentMove = Optional.empty();
        Collection<AbstractCarcassonneMove> possibleMoves = new ArrayList<>();
        PatternPotential potential = potentialFor(player, grid, stack);
        for (Tile tile : tiles) {
            possibleMoves.addAll(grid.getPossibleMoves(tile, player, settings, potential));
        }
        // RULE 1: Only consider move with a positive value:
        List<AbstractCarcassonneMove> consideredMoves = possibleMoves.stream().filter(it -> it.getValue() >= 0).toList();
        // RULE 1b: Keep the abbey for a move that is worth it, but place it when nothing else is left:
        consideredMoves = filterAbbeyMoves(consideredMoves, tiles, stack);
        if (consideredMoves.isEmpty() && !tiles.isEmpty() && tiles.stream().allMatch(Tile::isAbbey)) {
            consideredMoves = List.copyOf(possibleMoves); // the abbey is placed even for a loss, the game ends if it is not placed
        }
        // RULE 2: Do not place last meeple on fields (except at the end):
        if (player.getFreeMeeples() == 1 && stack.getSize() > settings.getNumberOfPlayers()) {
            consideredMoves = consideredMoves.stream().filter(it -> !it.isFieldMove()).toList();
        }
        Difficulty difficulty = settings.getDifficulty(player.getNumber());
        // RULE 3: Avoid placing low value fields early in the game:
        consideredMoves = filterEarlyFieldMoves(consideredMoves, stack, player, difficulty);
        // RULE 4: Find best move based on score value and meeple value, easier difficulties pick among the top moves:
        if (!consideredMoves.isEmpty()) {
            currentMove = Optional.of(chooseAmongTopMoves(consideredMoves, stack, grid, difficulty.getNumberOfTopMoves()));
            AbstractCarcassonneMove move = currentMove.get();
            if (move.getMeepleKind() == MeepleKind.STANDARD) {
                move.setLargeMeeple(move.involvesMeeplePlacement() && player.hasLargeMeeple() && useLargeMeeple(move, player, stack));
            }
            move.setCompanion(chooseCompanion(move, player));
        }
        return currentMove;
    }

    /**
     * Decides whether the chosen move puts the builder or the pig next to its meeple. By default they always go along when
     * the player has them and they fit, because they are returned with the meeple and cost nothing. Subclasses can replace
     * it to try other rules.
     * @param move is the chosen move.
     * @param player is the player who moves.
     * @return the builder or the pig, or null for none.
     */
    protected MeepleKind chooseCompanion(AbstractCarcassonneMove move, Player player) {
        if (!move.involvesMeeplePlacement() || move.getMeepleKind() != MeepleKind.STANDARD && move.getMeepleKind() != MeepleKind.LARGE) {
            return null;
        }
        for (MeepleKind companion : new MeepleKind[] {MeepleKind.BUILDER, MeepleKind.PIG}) {
            if (move.allowsCompanion(companion)) {
                return companion;
            }
        }
        return null;
    }

    /**
     * Decides whether the meeple of a chosen move is the large meeple, which counts as two standard meeples but is not
     * available again until its feature is scored. By default it goes on fields only, because no scoring returns a field
     * meeple before the end and the double strength wins the majority there (benchmark: 66% wins against the AI that never
     * uses it). Subclasses can replace it to try other rules.
     * @param move is the chosen move, which places a meeple.
     * @param player is the player who moves and still has the large meeple.
     * @param stack is the tile stack.
     * @return true to place the large meeple.
     */
    protected boolean useLargeMeeple(AbstractCarcassonneMove move, Player player, TileStack stack) {
        return move.getMeepleType() == TerrainType.FIELDS;
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        return chooseRandom(tiles); // TODO (HIGH) [AI] find a meaningful heuristic
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return currentMove;
    }

    /**
     * Creates the estimate of the points that unfinished patterns still score, which is added to the value of a move. By
     * default there is none. Subclasses can replace it to try other rules.
     * @param player is the player who moves.
     * @param grid is the grid on which the moves are made.
     * @param stack is the tile stack.
     * @return the estimate.
     */
    protected PatternPotential potentialFor(Player player, Grid grid, TileStack stack) {
        return PatternPotential.NONE;
    }

    /**
     * Creates the comparator that ranks moves of equal combined value. The better move is the greater one. Subclasses can
     * replace it to try other rules.
     * @param grid is the grid on which the moves are made.
     * @return the comparator.
     */
    protected Comparator<AbstractCarcassonneMove> tieBreaker(Grid grid) {
        return new RuleBasedComparator(grid.getFoundation(), settings.getDistanceMeasure());
    }

    private AbstractCarcassonneMove chooseAmongBestMoves(List<AbstractCarcassonneMove> listOfMoves, Grid grid) {
        Comparator<AbstractCarcassonneMove> comparator = tieBreaker(grid);
        AbstractCarcassonneMove maximum = Collections.max(listOfMoves, comparator);
        List<AbstractCarcassonneMove> bestMoves = listOfMoves.stream().filter(it -> comparator.compare(it, maximum) == 0).toList();
        return chooseRandom(bestMoves);
    }

    /**
     * Ranks the moves like the best move choice, by combined value first and then by the rule-based comparator, and picks
     * one of the top moves at random.
     */
    private AbstractCarcassonneMove chooseAmongTopMoves(List<AbstractCarcassonneMove> moves, TileStack stack, Grid grid, int numberOfTopMoves) {
        List<AbstractCarcassonneMove> remainingMoves = new ArrayList<>(moves);
        List<AbstractCarcassonneMove> topMoves = new ArrayList<>();
        while (topMoves.size() < numberOfTopMoves && !remainingMoves.isEmpty()) {
            double maximumValue = remainingMoves.stream().mapToDouble(it -> combinedValue(it, stack)).max().getAsDouble();
            List<AbstractCarcassonneMove> bestMoves = remainingMoves.stream().filter(it -> combinedValue(it, stack) == maximumValue).toList();
            AbstractCarcassonneMove bestMove = chooseAmongBestMoves(bestMoves, grid);
            topMoves.add(bestMove);
            remainingMoves.removeIf(it -> it == bestMove); // moves with the same value are equal, so remove this exact move!
        }
        return chooseRandom(topMoves);
    }

    private <T> T chooseRandom(Collection<T> elements) {
        Optional<T> randomElement = elements.stream().skip(random.nextInt(elements.size())).findFirst();
        return randomElement.orElseThrow(() -> new IllegalArgumentException(EMPTY_COLLECTION));
    }

    /**
     * Filters field moves if their value is too low. The required value decreases with a shrinking tile stack.
     */
    private List<AbstractCarcassonneMove> filterEarlyFieldMoves(Collection<AbstractCarcassonneMove> moves, TileStack stack, Player player,
            Difficulty difficulty) {
        double tiles = Math.clamp(stack.getSize(), LOWER_BOUND, UPPER_BOUND);
        double variableRequiredValue = requiredFieldValue(difficulty) * (tiles / (UPPER_BOUND - LOWER_BOUND) - OFFSET);
        double requiredValue = player.getUnretrievableMeeples() + variableRequiredValue;
        return moves.stream().filter(move -> !move.isFieldMove() || move.getFieldValue() > requiredValue).toList();
    }

    /**
     * Returns the value a field move needs early in the game, before the stack shrinks. Subclasses can replace it to try
     * other rules.
     * @param difficulty is the difficulty of the player.
     * @return the required field value of the difficulty.
     */
    protected double requiredFieldValue(Difficulty difficulty) {
        return difficulty.getRequiredFieldValue();
    }

    /**
     * The abbey can only be placed once and helps most when it completes a lot, so moves with it need a minimum value while
     * the player has other tiles and the game is not about to end.
     */
    private List<AbstractCarcassonneMove> filterAbbeyMoves(List<AbstractCarcassonneMove> moves, Collection<Tile> tiles, TileStack stack) {
        boolean abbeyOnly = tiles.stream().allMatch(Tile::isAbbey);
        if (abbeyOnly || stack.getSize() <= settings.getNumberOfPlayers()) {
            return moves;
        }
        return moves.stream().filter(it -> !it.getOriginalTile().isAbbey() || it.getValue() >= abbeyThreshold()).toList();
    }

    /**
     * Returns the value a move with the abbey needs to be considered while the player has other tiles and the game is not
     * about to end. Subclasses can replace it to try other rules.
     * @return the minimum value of the move.
     */
    protected double abbeyThreshold() {
        return ABBEY_THRESHOLD;
    }

    private double combinedValue(AbstractCarcassonneMove move, TileStack stack) {
        double meepleValue = variableMeepleValue(move, stack);
        double value = move.getValue() + (move instanceof ZeroSumMove zeroSumMove ? zeroSumMove.getPotential() : 0);
        if (move.getValue() > 0 && value + meepleValue <= 0 && move.getActingPlayer().getFreeMeeples() > 1) {
            return EPSILON; // meeple value should only lead to wasted moves if there is only one meeple left
        }
        return value + meepleValue;
    }

    /**
     * Calculates the value of the spend and retrieved meeples. Depends on the fill level of the tile stack.
     */
    private double variableMeepleValue(AbstractCarcassonneMove move, TileStack stack) {
        int meepleDifference = move.getGainedMeeples();
        int freeMeeples = move.getActingPlayer().getFreeMeeples();
        if (endIsNear(stack, move.getActingPlayer()) && meepleDifference < 0) {
            return 0;
        }
        double value = 0;
        if (freeMeeples == 0 && meepleDifference > 0 || freeMeeples == 1 && meepleDifference < 0) {
            value += LAST_MEEPLE_INCENTIVE;
        }
        for (int i = 0; i < Math.abs(meepleDifference); i++) {
            value += (GameSettings.MAXIMAL_MEEPLES - freeMeeples) * MEEPLE_VALUE_FACTOR;
        }
        return value * Math.signum((double) meepleDifference);
    }

    /**
     * The end is near if a player has equal or fewer moves left than meeples.
     */
    private boolean endIsNear(TileStack stack, Player player) {
        return stack.getSize() / (double) settings.getNumberOfPlayers() <= player.getFreeMeeples();
    }

}
