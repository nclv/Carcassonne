package carcassonne.settings;

/**
 * Rules that can be switched on for a game and are not covered by an own setting.
 * @author Timur Saglam
 */
public enum RuleOption {
    /** The player who completes the biggest castle and road gets the king and the robber. */
    KING_AND_ROBBER,
    /** An unfinished road with an inn or castle with a cathedral scores nothing, as in the first and second edition. */
    LEGACY_INNS_AND_CATHEDRALS,
    /**
     * A tile that fits nowhere or is skipped goes under the stack and the turn passes, as before replay format 2. Only for
     * old replays.
     */
    LEGACY_TILE_DROPPING
}
