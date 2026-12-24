package carcassonne.model.terrain;

import java.util.List;
import java.util.Locale;

import carcassonne.util.Messages;

/**
 * Enumeration for the terrain type. Is used to specify the terrain of a tile on its different positions.
 * @author Timur Saglam
 */
public enum TerrainType {
    CASTLE,
    ROAD,
    MONASTERY,
    FIELDS,
    RIVER,
    OTHER;

    /**
     * Generates a list of the basic terrain types, which is every terrain except {@link TerrainType#OTHER}.
     * @return a list of CASTLE, ROAD, MONASTERY, FIELDS.
     */
    public static List<TerrainType> basicTerrain() {
        return List.of(CASTLE, ROAD, MONASTERY, FIELDS);
    }

    /**
     * Returns the name of the terrain in the language of the user.
     * @return the readable name, such as "Castle".
     */
    public String toReadableString() {
        return Messages.get("terrain." + name().toLowerCase(Locale.ROOT));
    }
}