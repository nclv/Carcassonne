package carcassonne.control;

import java.nio.file.Path;

import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;

/**
 * Facade for the game controller. Allows user interfaces or potentially external services to make requests regarding
 * the game flow.
 * @author Timur Saglam
 */
public interface ControllerFacade {

    /**
     * Requests to abort the round.
     */
    void requestAbortGame();

    /**
     * Requests to place a standard meeple on the current selected tile.
     * @param position is the position on the tile where the meeple is to be placed.
     */
    default void requestMeeplePlacement(GridDirection position) {
        requestMeeplePlacement(position, MeepleKind.STANDARD);
    }

    /**
     * Requests to place a standard or the large meeple on the current selected tile.
     * @param position is the position on the tile where the meeple is to be placed.
     * @param large is true to place the large meeple instead of a standard meeple.
     */
    default void requestMeeplePlacement(GridDirection position, boolean large) {
        requestMeeplePlacement(position, large ? MeepleKind.LARGE : MeepleKind.STANDARD);
    }

    /**
     * Requests to place a meeple on the current selected tile.
     * @param position is the position on the tile where the meeple is to be placed.
     * @param kind is the kind of the meeple.
     */
    default void requestMeeplePlacement(GridDirection position, MeepleKind kind) {
        requestMeeplePlacement(position, kind, null);
    }

    /**
     * Requests to place a meeple with a builder or a pig on the current selected tile.
     * @param position is the position on the tile where the meeple is to be placed.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or the pig that goes next to the meeple, or null for none.
     */
    void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion);

    /**
     * Requests to build a floor on a tower or to put a meeple on it, instead of placing a meeple on the current tile. Only
     * The Tower has towers, so the default does nothing.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     * @param meeple is true to put a meeple on the tower, false to build a floor.
     */
    default void requestTowerAction(int x, int y, boolean meeple) {
        // nothing without The Tower
    }

    /**
     * Requests to buy back a meeple that another player captured, for the ransom, once per turn. Only The Tower has
     * prisoners, so the default does nothing.
     * @param jailer is the number of the player who holds the meeple.
     * @param kind is the kind of the meeple.
     */
    default void requestBuyBack(int jailer, MeepleKind kind) {
        // nothing without The Tower
    }

    /**
     * Requests to capture the meeple on a tile, while the player chooses the meeple that a new floor captures. A plain
     * click on the tile is {@link #requestTilePlacement}, which takes the meeple on a feature, this request can also take
     * the one on the tower. The default does nothing.
     * @param x is the x coordinate of the tile with the meeple.
     * @param y is the y coordinate of the tile.
     * @param onTower is true for the meeple on the tower of the tile, false for the one on a feature.
     */
    default void requestCaptureChoice(int x, int y, boolean onTower) {
        // nothing without The Tower
    }

    /**
     * Requests to start a new round.
     */
    void requestNewRound();

    /**
     * Requests to play a recorded game again. Reports an error to the user interface if the file is not a game record, and
     * a warning if a game is running.
     * @param file is the file with the game record.
     */
    void requestReplayGameRecord(Path file);

    /**
     * Requests to write the record of the current or the last game to a file. Informs the user interface if there is no
     * game yet.
     * @param file is the file to write.
     */
    void requestSaveGameRecord(Path file);

    /**
     * Requests to skip either the current tile placement or the current meeple placement.
     */
    void requestSkip();

    /**
     * Requests to place a tile on the grid.
     * @param x is the x coordinate of the grid spot to place the tile.
     * @param y is the y coordinate of the grid spot to place the tile.
     */
    void requestTilePlacement(int x, int y);

    /**
     * Requests to select one of the tiles offered by {@link GameUserInterface#showTileSelection}.
     * @param index is the index of the tile to select.
     */
    void requestTileSelection(int index);

    /**
     * Requests to rotate the selected tile.
     * @param direction is the direction to rotate in.
     */
    void requestTileRotation(RotationDirection direction);

    /**
     * Getter for the global game settings.
     * @return the settings.
     */
    GameSettings getSettings();

}