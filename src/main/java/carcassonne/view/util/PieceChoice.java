package carcassonne.view.util;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.terrain.TerrainType;

/**
 * The kind of meeple that a plain click on a placement spot places, which the player picks in the placement window.
 * Modifier clicks still place a specific kind. The choice is shared by the placement window and the board. It also
 * tells whether the builder or the pig goes next to the meeple.
 */
public final class PieceChoice {
    private static volatile MeepleKind selected = MeepleKind.STANDARD;
    private static volatile boolean withCompanion;

    private PieceChoice() {
        // static access only
    }

    /**
     * Returns the chosen kind.
     * @return the kind a plain click places.
     */
    public static MeepleKind get() {
        return selected;
    }

    /**
     * Chooses the kind a plain click places.
     * @param kind is the kind.
     */
    public static void set(MeepleKind kind) {
        selected = kind;
    }

    /**
     * Tells whether the builder or pig goes next to the meeple.
     * @return true if the player wants the companion.
     */
    public static boolean isWithCompanion() {
        return withCompanion;
    }

    /**
     * Chooses whether the builder or pig goes next to the meeple.
     * @param value is true for the companion.
     */
    public static void setWithCompanion(boolean value) {
        withCompanion = value;
    }

    /**
     * Returns the builder or pig that a click on a terrain places next to the meeple: the builder on roads and castles, the
     * pig on fields.
     * @param terrain is the terrain under the meeple.
     * @param player is the player who places the meeple.
     * @param kind is the kind of the meeple.
     * @return the companion, or null if the player does not want it, has none left or it does not fit.
     */
    public static MeepleKind companionFor(TerrainType terrain, Player player, MeepleKind kind) {
        if (!withCompanion || kind != MeepleKind.STANDARD && kind != MeepleKind.LARGE) {
            return null;
        }
        MeepleKind companion = terrain == TerrainType.FIELDS ? MeepleKind.PIG : MeepleKind.BUILDER;
        boolean fits = terrain == TerrainType.FIELDS || terrain == TerrainType.ROAD || terrain == TerrainType.CASTLE;
        return fits && player != null && player.hasSpecialMeeple(companion) ? companion : null;
    }
}
