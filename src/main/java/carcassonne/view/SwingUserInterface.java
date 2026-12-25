package carcassonne.view;

import java.awt.EventQueue;
import java.util.List;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.tile.Tile;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.menubar.Scoreboard;
import carcassonne.view.secondary.MeepleView;
import carcassonne.view.secondary.TileView;
import carcassonne.view.tertiary.GameStatisticsView;
import carcassonne.view.util.GameMessage;

/**
 * Swing implementation of the {@link GameUserInterface}. Moves every call from the game logic thread to the event
 * dispatch thread and tracks the scheduled calls, so that {@link #awaitPresentation()} can wait for them.
 * @author Timur Saglam
 */
public class SwingUserInterface implements GameUserInterface {
    private static final String GAME_OVER_KEY = "game.over";
    private final MainView mainView;
    private final MeepleView meepleView;
    private final Scoreboard scoreboard;
    private final TileView tileView;
    private GameStatisticsView gameStatistics;
    private volatile boolean gameOver;
    private int jobCounter;

    /**
     * Creates the Swing user interface from its three main views.
     * @param mainView is the main view showing the grid and the menu bar.
     * @param tileView is the view used for previewing and rotating tiles.
     * @param meepleView is the view used to place meeples.
     */
    public SwingUserInterface(MainView mainView, TileView tileView, MeepleView meepleView) {
        if (mainView == null || tileView == null || meepleView == null) {
            throw new IllegalArgumentException("The user interface can only contain non-null views!");
        }
        this.mainView = mainView;
        this.tileView = tileView;
        this.meepleView = meepleView;
        scoreboard = mainView.getScoreboard();
    }

    @Override
    public void resetGrid() {
        gameOver = false;
        schedule(mainView::resetGrid);
    }

    @Override
    public void rebuildGrid() {
        schedule(mainView::rebuildGrid);
    }

    @Override
    public void showTile(Tile tile, int x, int y) {
        schedule(() -> mainView.setTile(tile, x, y));
    }

    @Override
    public void highlightFreeSpot(int x, int y) {
        schedule(() -> mainView.setSelectionHighlight(x, y));
    }

    @Override
    public void highlightPlacement(int x, int y) {
        schedule(() -> mainView.setPlacementHighlight(x, y));
    }

    @Override
    public void resetPlacementHighlights(Player player) {
        schedule(() -> mainView.resetPlacementHighlight(player));
    }

    @Override
    public void showMeeple(Tile tile, GridDirection position, Player owner) {
        schedule(() -> mainView.setMeeple(tile, position, owner));
    }

    @Override
    public void removeMeeple(int x, int y) {
        schedule(() -> mainView.removeMeeple(x, y));
    }

    @Override
    public void showGold(Tile tile, int ingots) {
        schedule(() -> mainView.setGold(tile, ingots));
    }

    @Override
    public void showTower(Tile tile) {
        schedule(() -> mainView.setTower(tile));
    }

    @Override
    public void showCapture(Tile tile, boolean onTower, Player jailer) {
        int x = tile.getGridSpot().getX();
        int y = tile.getGridSpot().getY();
        schedule(() -> {
            if (onTower) {
                mainView.setTower(tile);
            } else {
                mainView.removeMeeple(x, y);
            }
        });
    }

    @Override
    public void showRansom(Player payer, Player jailer, MeepleKind kind) {
        // the scoreboard shows the points and the prisoners
    }

    @Override
    public void showPrisoner(Player jailer, Prisoner prisoner) {
        // the scoreboard shows the prisoners
    }

    @Override
    public void showMeeplePreview(Tile tile, Player player) {
        schedule(() -> mainView.setMeeplePreview(tile, player));
    }

    @Override
    public void resetMeeplePreview(GridSpot spot) {
        schedule(() -> mainView.resetMeeplePreview(spot));
    }

    @Override
    public void setActivePlayer(Player player) {
        schedule(() -> {
            mainView.setCurrentPlayer(player);
            scoreboard.setActivePlayer(player);
        });
    }

    @Override
    public void rebuildScoreboard(int playerCount) {
        schedule(() -> scoreboard.rebuild(playerCount));
    }

    @Override
    public void updateScore(Player player) {
        schedule(() -> scoreboard.update(player));
    }

    @Override
    public void updateStackSize(int stackSize) {
        schedule(() -> scoreboard.updateStackSize(stackSize));
    }

    @Override
    public void disableScoreboard() {
        schedule(scoreboard::disable);
    }

    @Override
    public void showTileSelection(Player player, List<Tile> tiles, int selectedIndex) {
        schedule(() -> tileView.setTiles(player, tiles, selectedIndex));
    }

    @Override
    public void updateTileSelection(int selectedIndex) {
        schedule(() -> tileView.updateSelection(selectedIndex));
    }

    @Override
    public void hideTileSelection() {
        schedule(() -> tileView.setVisible(false));
    }

    @Override
    public void showMeepleSelection(Tile tile, Player player) {
        schedule(() -> meepleView.setTile(tile, player));
    }

    @Override
    public void hideMeepleSelection() {
        schedule(() -> meepleView.setVisible(false));
    }

    @Override
    public void showGameOver(Round round) {
        gameOver = true;
        schedule(mainView::resetMenuState);
        GameMessage.showMessage(Messages.format(GAME_OVER_KEY, round.winningPlayers()));
        schedule(() -> gameStatistics = new GameStatisticsView(mainView, round));
    }

    @Override
    public void closeGameOver() {
        schedule(() -> {
            if (gameStatistics != null) {
                gameStatistics.closeView();
            }
        });
    }

    @Override
    public void showMessage(MessageType type, String text) {
        switch (type) {
            case INFO -> GameMessage.showMessage(text);
            case WARNING -> GameMessage.showWarning(text);
            case ERROR -> GameMessage.showError(text);
        }
    }

    /**
     * Tells whether the game that was shown last has ended.
     * @return true after the game over was shown and until the next game starts.
     */
    public boolean isGameOver() {
        return gameOver;
    }

    /**
     * Blocks the calling thread until all previously scheduled calls have completed on the event dispatch thread.
     * @throws InterruptedException if the current thread is interrupted while waiting.
     */
    @Override
    public void awaitPresentation() throws InterruptedException {
        synchronized (this) {
            while (jobCounter > 0) {
                wait();
            }
        }
    }

    /**
     * Schedules and tracks a job on the event dispatch thread.
     */
    private void schedule(Runnable job) {
        synchronized (this) {
            jobCounter++;
        }
        EventQueue.invokeLater(() -> {
            try {
                job.run();
            } finally { // a failing job must not block the waiting thread forever
                synchronized (this) {
                    jobCounter--;
                    if (jobCounter == 0) {
                        notifyAll();
                    }
                }
            }
        });
    }
}
