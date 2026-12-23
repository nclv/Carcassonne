package carcassonne.control;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;

import carcassonne.model.Player;

/**
 * A user interface for tests that remembers the events it received. The lists can be read from another thread while
 * events arrive.
 */
final class RecordingUserInterface {
    final List<String> calls = new CopyOnWriteArrayList<>();
    final List<Integer> tileSelectionOwners = new CopyOnWriteArrayList<>();
    final List<Integer> meepleSelectionOwners = new CopyOnWriteArrayList<>();
    final Set<List<Integer>> freeSpots = new CopyOnWriteArraySet<>();
    final List<String> messages = new CopyOnWriteArrayList<>();
    volatile int tilesShown;
    final GameUserInterface userInterface;

    RecordingUserInterface() {
        userInterface = (GameUserInterface) Proxy.newProxyInstance(GameUserInterface.class.getClassLoader(), new Class<?>[] {GameUserInterface.class},
                (_, method, arguments) -> {
                    calls.add(method.getName());
                    switch (method.getName()) {
                        case "showTile" -> tilesShown++;
                        case "highlightFreeSpot" -> freeSpots.add(List.of((Integer) arguments[0], (Integer) arguments[1]));
                        case "showTileSelection" -> tileSelectionOwners.add(((Player) arguments[0]).getNumber());
                        case "showMeepleSelection" -> meepleSelectionOwners.add(((Player) arguments[1]).getNumber());
                        case "showMessage" -> messages.add((String) arguments[1]);
                        default -> {
                            // only the calls are interesting
                        }
                    }
                    return null; // all interface methods return void
                });
    }

    long count(String call) {
        return calls.stream().filter(call::equals).count();
    }
}
