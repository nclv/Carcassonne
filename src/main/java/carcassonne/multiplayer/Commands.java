package carcassonne.multiplayer;

/**
 * The first token of every line of the protocol. Events go from the host to a remote seat, requests from the remote
 * seat to the host.
 */
final class Commands {
    /** The version of the protocol. A host and a client only play together if they have the same one. */
    static final int PROTOCOL_VERSION = 1;

    // introduction:
    static final String HELLO = "hello";
    static final String WELCOME = "welcome";
    static final String REJECT = "reject";
    static final String REJECT_VERSION = "version";
    static final String REJECT_DENIED = "denied";

    // events:
    static final String RESET_GRID = "resetGrid";
    static final String REBUILD_GRID = "rebuildGrid";
    static final String SHOW_TILE = "showTile";
    static final String HIGHLIGHT_FREE_SPOT = "highlightFreeSpot";
    static final String HIGHLIGHT_PLACEMENT = "highlightPlacement";
    static final String RESET_PLACEMENT_HIGHLIGHTS = "resetPlacementHighlights";
    static final String SHOW_MEEPLE = "showMeeple";
    static final String REMOVE_MEEPLE = "removeMeeple";
    static final String SHOW_GOLD = "showGold";
    static final String SHOW_TOWER = "showTower";
    static final String SHOW_CAPTURE = "showCapture";
    static final String SHOW_RANSOM = "showRansom";
    static final String SHOW_PRISONER = "showPrisoner";
    static final String SHOW_MEEPLE_PREVIEW = "showMeeplePreview";
    static final String RESET_MEEPLE_PREVIEW = "resetMeeplePreview";
    static final String SET_ACTIVE_PLAYER = "setActivePlayer";
    static final String REBUILD_SCOREBOARD = "rebuildScoreboard";
    static final String UPDATE_SCORE = "updateScore";
    static final String UPDATE_STACK_SIZE = "updateStackSize";
    static final String DISABLE_SCOREBOARD = "disableScoreboard";
    static final String SHOW_TILE_SELECTION = "showTileSelection";
    static final String UPDATE_TILE_SELECTION = "updateTileSelection";
    static final String HIDE_TILE_SELECTION = "hideTileSelection";
    static final String SHOW_MEEPLE_SELECTION = "showMeepleSelection";
    static final String HIDE_MEEPLE_SELECTION = "hideMeepleSelection";
    static final String SHOW_GAME_OVER = "showGameOver";
    static final String CLOSE_GAME_OVER = "closeGameOver";
    static final String SHOW_MESSAGE = "showMessage";

    // several events in one line, which brings a player who returns to a running game up to date in a few lines
    static final String BATCH = "batch";

    // requests:
    static final String PLACE_TILE = "placeTile";
    static final String SELECT_TILE = "selectTile";
    static final String ROTATE_TILE = "rotateTile";
    static final String PLACE_MEEPLE = "placeMeeple";
    static final String PLACE_TOWER = "placeTower";
    static final String BUY_BACK = "buyBack";
    static final String CHOOSE_CAPTURE = "chooseCapture";
    static final String SKIP = "skip";

    // chat: a request from a seat, and the event that the host sends to every seat
    static final String CHAT = "chat";
    static final String CHAT_MESSAGE = "chatMessage";

    private Commands() {
        // private constructor ensures non-instantiability!
    }
}
