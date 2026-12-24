package carcassonne.settings;

import carcassonne.util.Messages;

/**
 * Defines preset player colors.
 * @author Timur Saglam
 */
public enum PlayerColorPreset {
    BLUE(12, 84, 160),
    RED(151, 37, 39),
    GREEN(53, 108, 56),
    ORANGE(165, 85, 6),
    PURPLE(112, 48, 108),
    SKY(52, 124, 169),
    TEAL(21, 113, 113),
    OLIVE(130, 117, 37),
    BROWN(106, 66, 37),
    NAVY(33, 53, 102),
    ROSE(152, 66, 96),
    GRAPHITE(62, 67, 72);

    private final PlayerColor color;

    /**
     * Creates a player color preset.
     * @param red is the red component between 0 and 255.
     * @param green is the green component between 0 and 255.
     * @param blue is the blue component between 0 and 255.
     */
    PlayerColorPreset(int red, int green, int blue) {
        color = new PlayerColor(red, green, blue);
    }

    /**
     * Getter for the display name of the preset in the language of the user.
     * @return the display name.
     */
    public String getName() {
        return Messages.get("color." + name());
    }

    /**
     * Getter for the player color of the preset.
     * @return the player color.
     */
    public PlayerColor getColor() {
        return color;
    }
}
