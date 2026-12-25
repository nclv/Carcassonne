package carcassonne.view.main;

import static carcassonne.view.main.ZoomMode.FAST;
import static carcassonne.view.main.ZoomMode.SMOOTH;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Toolkit;
import java.util.Objects;

import javax.swing.ActionMap;
import javax.swing.ImageIcon;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.WindowConstants;

import carcassonne.control.ControllerFacade;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TowerFoundation;
import carcassonne.view.GlobalKeyBindingManager;
import carcassonne.view.NotifiableView;
import carcassonne.view.PaintShop;
import carcassonne.view.menubar.MainMenuBar;
import carcassonne.view.menubar.MultiplayerActions;
import carcassonne.view.menubar.Scoreboard;
import carcassonne.view.util.LookAndFeelUtil;
import carcassonne.view.util.ZoomConfig;

/**
 * The main user interface, showing the grid and the menu bar.
 * @author Timur Saglam
 */
public class MainView extends JFrame implements NotifiableView {
    private static final long serialVersionUID = 5684446992452298030L; // generated UID

    // UI CONSTANTS:
    private static final Dimension MINIMAL_WINDOW_SIZE = new Dimension(640, 480);
    public static final double DEFAULT_SIZE_RATIO = 0.7;

    // FIELDS:
    private final ControllerFacade controller;
    private final MultiplayerActions multiplayer;
    private GlobalKeyBindingManager keyBindings;
    private Player currentPlayer;
    private int gridHeight;
    private int gridWidth;
    private MeepleLayer meepleLayer;
    private TileLayer tileLayer;
    private MainMenuBar menu;
    private LayeredScrollPane scrollPane;
    private ChatPanel chatPanel;
    private int zoomLevel;

    /**
     * Constructor of the main view. creates the view, menu bar, and scoreboard.
     * @param controller sets the connection to the game controller.
     * @param multiplayer tells what the multiplayer menu does, and whether this is the window of a remote player.
     */
    public MainView(ControllerFacade controller, MultiplayerActions multiplayer) {
        this.controller = controller;
        this.multiplayer = multiplayer;
        gridWidth = controller.getSettings().getGridWidth();
        gridHeight = controller.getSettings().getGridHeight();
        zoomLevel = ZoomConfig.DEFAULT_LEVEL.pixels();
        buildFrame();
    }

    /**
     * Adds the global key bindings to this UI.
     * @param keyBindings are the global key bindings.
     */
    public void addKeyBindings(GlobalKeyBindingManager keyBindings) {
        this.keyBindings = keyBindings;
        InputMap inputMap = scrollPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actionMap = scrollPane.getActionMap();
        keyBindings.addKeyBindingsToMaps(inputMap, actionMap);
    }

    /**
     * Resets the tile grid and the meeple grid to return to the initial state.
     */
    public void resetGrid() {
        meepleLayer.resetLayer();
        tileLayer.resetLayer();
        validate(); // might not be required all the time but is fast so it does not matter
    }

    /**
     * Rebuilds the grid to adapt it to a changed grid size. Therefore, the grid size is updated before rebuilding.
     */
    public void rebuildGrid() {
        gridWidth = controller.getSettings().getGridWidth();
        gridHeight = controller.getSettings().getGridHeight();
        scrollPane.removeLayers(meepleLayer, tileLayer);
        tileLayer = new TileLayer(controller, gridHeight, gridWidth, zoomLevel);
        meepleLayer = new MeepleLayer(controller, gridWidth, gridHeight, zoomLevel);
        scrollPane.addLayers(meepleLayer, tileLayer);
        scrollPane.validateAndCenter();
    }

    /**
     * Removes meeple on a tile on the grid.
     */
    public void removeMeeple(int x, int y) {
        checkCoordinates(x, y);
        meepleLayer.resetPanel(x, y);
    }

    /**
     * Resets the meeple preview on one specific {@link Tile}.
     * @param spot is the grid spot where the tile is placed.
     */
    public void resetMeeplePreview(GridSpot spot) {
        checkParameters(spot);
        checkCoordinates(spot.getX(), spot.getY());
        meepleLayer.resetPanel(spot.getX(), spot.getY());
    }

    /**
     * Resets the state of the menu to allows restarting.
     */
    public void resetMenuState() {
        menu.enableStart(); // TODO (MEDIUM) [UI] Find better solution.
    }

    /**
     * Tells the menu that the host is setting up a game with remote players, in which the round must not be started from
     * the menu, or that this has ended.
     * @param pending is true while the setup is going on.
     */
    public void setHostingPending(boolean pending) {
        menu.setHostingPending(pending);
    }

    /**
     * Shows the chat of the game with remote players below the board.
     * @param sender receives the text that the user writes.
     */
    public void startChat(java.util.function.Consumer<String> sender) {
        chatPanel.connect(sender);
    }

    /**
     * Hides the chat.
     */
    public void endChat() {
        chatPanel.disconnect();
    }

    /**
     * Adds a message to the chat. Call it on the event dispatch thread.
     * @param sender is the number of the player of the seat, or the number of the host or of the game itself.
     * @param text is the text of the message.
     */
    public void showChat(int sender, String text) {
        chatPanel.append(sender, text);
    }

    /**
     * Tells the menu that the host has started the round, as the menu does when the round starts from there.
     */
    public void roundStartedByHost() {
        menu.roundStarted();
    }

    /**
     * Shows the UI and centers the scroll pane view.
     */
    public void showUI() {
        setVisible(true);
        scrollPane.validateAndCenter();
    }

    /**
     * Returns the controller with which this UI is communicating.
     * @return the controller instance.
     */
    public ControllerFacade getController() {
        return controller;
    }

    /**
     * Returns the global key bindings added to this UI, so that other windows can use them as well.
     * @return the global key bindings.
     */
    public GlobalKeyBindingManager getKeyBindings() {
        return keyBindings;
    }

    /**
     * Grants access to the scoreboard.
     * @return the scoreboard.
     */
    public Scoreboard getScoreboard() {
        return menu.getScoreboard(); // TODO (MEDIUM) [UI] Find better solution.
    }

    /**
     * Grants access to the current zoom level of the UI.
     * @return the zoom level.
     */
    public synchronized int getZoom() {
        return zoomLevel;
    }

    /**
     * Zooms in if the maximum zoom level has not been reached.
     * @param mode determines the zoom mode, which affects image quality and performance.
     */
    public synchronized void zoomIn(ZoomMode mode) {
        if (zoomLevel < ZoomConfig.MAX_LEVEL.pixels()) {
            zoomLevel += mode == FAST ? ZoomConfig.STEP_SMALL.pixels() : ZoomConfig.STEP.pixels();
            updateToChangedZoomLevel(mode);
            menu.getZoomSlider().setValueSneakily(zoomLevel); // ensures the slider is updated when using key bindings.
        }
    }

    /**
     * Zooms out if the minimum zoom level has not been reached.
     * @param mode determines the zoom mode, which affects image quality and performance.
     */
    public synchronized void zoomOut(ZoomMode mode) {
        if (zoomLevel > ZoomConfig.MIN_LEVEL.pixels()) {
            zoomLevel -= mode == FAST ? ZoomConfig.STEP_SMALL.pixels() : ZoomConfig.STEP.pixels();
            updateToChangedZoomLevel(mode);
            menu.getZoomSlider().setValueSneakily(zoomLevel); // ensures the slider is updated when using key bindings.
        }
    }

    /**
     * Updates the zoom level if it is in the valid range.
     * @param level is the zoom level.
     * @param mode determines the zoom mode, which affects image quality and performance.
     */
    public synchronized void setZoom(int level, ZoomMode mode) {
        if (level <= ZoomConfig.MAX_LEVEL.pixels() && level >= ZoomConfig.MIN_LEVEL.pixels()) {
            zoomLevel = level;
            updateToChangedZoomLevel(mode);
        }
    }

    /**
     * Updates the view to a changed zoom level. Centers the view.
     * @param mode determines the zoom mode, which affects image quality and performance.
     */
    public void updateToChangedZoomLevel(ZoomMode mode) {
        if (currentPlayer != null) { // only update highlights when there is an active round
            if (mode == SMOOTH) {
                tileLayer.refreshHighlight(PaintShop.getColoredHighlight(currentPlayer, zoomLevel, false));
            } else {
                tileLayer.disableColoredHighlight();
            }
        } else {
            tileLayer.resetPlacementHighlights();
        }
        tileLayer.changeZoomLevel(zoomLevel, mode == FAST);
        meepleLayer.synchronizeLayerSizes(gridWidth, gridHeight, zoomLevel); // IMPORTANT: Ensures that the meeples are on the tiles.
        meepleLayer.changeZoomLevel(zoomLevel);
        scrollPane.validateAndCenter();
        scrollPane.repaintLayers(); // IMPORTANT: Prevents meeples from disappearing.
    }

    /**
     * Notifies the main view about a (new) current player. This allows the UI to adapt color schemes to the player.
     * @param currentPlayer is the current {@link Player}.
     */
    public void setCurrentPlayer(Player currentPlayer) {
        if (this.currentPlayer == null) {
            scrollPane.validateAndCenter(); // ensures centered view on game start for heterogeneous multi-monitor setups
        }
        this.currentPlayer = currentPlayer;
        ImageIcon newHighlight = PaintShop.getColoredHighlight(currentPlayer, zoomLevel, false);
        tileLayer.refreshHighlight(newHighlight);
    }

    /**
     * Returns the player whose turn it is.
     * @return the active player, or null before the first turn.
     */
    public Player getCurrentPlayer() {
        return currentPlayer;
    }

    /**
     * Highlights a position on the grid to indicate that the tile is a possible placement spot.
     * @param x is the x coordinate.
     * @param y is the y coordinate.
     */
    public void setSelectionHighlight(int x, int y) {
        checkCoordinates(x, y);
        tileLayer.highlightTile(x, y);
    }

    /**
     * Highlights a position on the grid to indicate that an AI player recently placed the tile.
     * @param x is the x coordinate.
     * @param y is the y coordinate.
     */
    public void setPlacementHighlight(int x, int y) {
        checkCoordinates(x, y);
        tileLayer.highlightTile(x, y, currentPlayer);
        scrollPane.repaintLayers();
    }

    /**
     * Removes the highlight for the last tile placement of a specific (computer-controlled) player.
     * @param player the player for which to remove the highlight.
     */
    public void resetPlacementHighlight(Player player) {
        tileLayer.resetPlacementHighlightFor(player);
        scrollPane.repaintLayers();
    }

    /**
     * Draws meeple on a tile on the grid.
     * @param tile is the tile where the meeple gets drawn.
     * @param position is the position on the tile where the meeple gets drawn.
     * @param owner is the player that owns the meeple.
     */
    public void setMeeple(Tile tile, GridDirection position, Player owner) {
        checkParameters(tile, position, owner);
        int x = tile.getGridSpot().getX();
        int y = tile.getGridSpot().getY();
        checkCoordinates(x, y);
        Meeple meeple = tile.getMeeple();
        meepleLayer.placeMeeple(x, y, tile.getTerrain(position), position, owner, meeple != null ? meeple.getKind() : MeepleKind.STANDARD,
                meeple != null && meeple.getCompanion() != null ? meeple.getCompanion().getKind() : null);
        scrollPane.repaintLayers(); // This is required!
    }

    /**
     * Draws the gold ingots of a tile on the grid.
     * @param tile is the tile with the ingots.
     * @param ingots is the number of ingots, 0 to show none.
     */
    public void setGold(Tile tile, int ingots) {
        checkParameters(tile);
        int x = tile.getGridSpot().getX();
        int y = tile.getGridSpot().getY();
        checkCoordinates(x, y);
        meepleLayer.setGold(x, y, ingots);
        scrollPane.repaintLayers();
    }

    /**
     * Draws the tower of a tile on the grid: its floors and the meeple that closes it.
     * @param tile is the tile with the tower.
     */
    public void setTower(Tile tile) {
        checkParameters(tile);
        int x = tile.getGridSpot().getX();
        int y = tile.getGridSpot().getY();
        checkCoordinates(x, y);
        Meeple closer = tile.getTowerMeeple();
        meepleLayer.setTower(x, y, tile.getTowerFloors(), TowerFoundation.of(tile.getType(), tile.getRotation()),
                closer == null ? null : closer.getOwner(), closer != null && closer.getKind() == MeepleKind.LARGE);
        scrollPane.repaintLayers();
    }

    /**
     * Enables the meeple preview on one specific {@link Tile}.
     * @param tile is the specific {@link Tile}.
     * @param currentPlayer determines the color of the preview.
     */
    public void setMeeplePreview(Tile tile, Player currentPlayer) {
        checkParameters(tile, currentPlayer);
        int x = tile.getGridSpot().getX();
        int y = tile.getGridSpot().getY();
        checkCoordinates(x, y);
        meepleLayer.enableMeeplePreview(x, y, tile, currentPlayer);
        scrollPane.repaintLayers(); // This is required! Removing this will paint black background.
    }

    /**
     * Draws the tile on a specific position on the view.
     * @param tile is the tile.
     * @param x is the x coordinate.
     * @param y is the y coordinate.
     */
    public void setTile(Tile tile, int x, int y) {
        checkParameters(tile);
        checkCoordinates(x, y);
        tileLayer.placeTile(tile, x, y);
    }

    /**
     * Refreshes the meeple labels to get the new colors.
     */
    @Override
    public void notifyChange() {
        if (currentPlayer != null) {
            setCurrentPlayer(currentPlayer);
            tileLayer.refreshPlacementHighlights();
        }
        meepleLayer.refreshLayer();
    }

    private void buildFrame() {
        tileLayer = new TileLayer(controller, gridHeight, gridWidth, zoomLevel);
        meepleLayer = new MeepleLayer(controller, gridWidth, gridHeight, zoomLevel);
        menu = new MainMenuBar(controller, this, multiplayer);
        setJMenuBar(menu);
        setDefaultCloseOperation(multiplayer.isRemotePlayer() ? WindowConstants.DISPOSE_ON_CLOSE : WindowConstants.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        scrollPane = LookAndFeelUtil.createModifiedScrollPane();
        scrollPane.addLayers(meepleLayer, tileLayer);
        scrollPane.addZoomListener(() -> zoomIn(FAST), () -> zoomOut(FAST));
        add(scrollPane, BorderLayout.CENTER);
        add(menu.getScoreboard().getComponent(), BorderLayout.NORTH);
        chatPanel = new ChatPanel(controller.getSettings());
        add(chatPanel, BorderLayout.SOUTH);
        setMinimumSize(MINIMAL_WINDOW_SIZE);
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        int width = (int) Math.max(screenSize.width * DEFAULT_SIZE_RATIO, MINIMAL_WINDOW_SIZE.getWidth());
        int height = (int) Math.max(screenSize.height * DEFAULT_SIZE_RATIO, MINIMAL_WINDOW_SIZE.getHeight());
        setExtendedState(getExtendedState() | Frame.MAXIMIZED_BOTH);
        setPreferredSize(new Dimension(width, height));
        addWindowListener(new WindowMaximizationAdapter(this)); // fix for Windows
        pack();
    }

    private void checkCoordinates(int x, int y) {
        if (x < 0 && x >= gridWidth || y < 0 && y >= gridHeight) {
            throw new IllegalArgumentException("Invalid label grid position (" + x + ", " + y + ")");
        }
    }

    private void checkParameters(Object... parameters) {
        for (Object parameter : parameters) {
            Objects.requireNonNull(parameter, "Parameters such as Tile, Meeple, and Player cannot be null!");
        }
    }
}