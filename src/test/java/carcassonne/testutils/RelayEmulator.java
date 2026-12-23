package carcassonne.testutils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;

/**
 * The part of the relay that a host and its players can see, for tests without a network: it has the connection of the
 * host and one connection per guest, and forwards between them with the ids of the relay protocol ({@code + id},
 * {@code - id}, {@code c id line}, {@code x id}). It does not check anything.
 */
public final class RelayEmulator {
    private static final int MAX_GUESTS = 4;

    private final MemoryLink relaySide;
    private final Map<Integer, MemoryLink> guestSides = new HashMap<>();

    /**
     * Creates the relay.
     * @param relaySide is the end of the connection of the host that belongs to the relay.
     */
    public RelayEmulator(MemoryLink relaySide) {
        this.relaySide = relaySide;
        relaySide.listen(new LinkListener() {
            @Override
            public void onLine(String line) {
                String[] parts = line.split(" ", 3);
                MemoryLink guest = guestSide(Integer.parseInt(parts[1]));
                if (guest == null) {
                    return;
                }
                if ("c".equals(parts[0])) {
                    guest.send(parts[2]);
                } else if ("x".equals(parts[0])) {
                    guest.close();
                }
            }

            @Override
            public void onClose() {
                List<MemoryLink> all;
                synchronized (RelayEmulator.this) {
                    all = new ArrayList<>(guestSides.values());
                }
                all.forEach(MemoryLink::close);
            }
        });
    }

    /**
     * Lets a guest connect: the host is told, and the guest gets its end of the connection.
     * @return the connection of the guest, which it uses like one to the real relay.
     */
    public Link guest() {
        MemoryLink[] pair = MemoryLink.pair();
        int id;
        synchronized (this) {
            id = 1;
            while (guestSides.containsKey(id) && id <= MAX_GUESTS) {
                id++;
            }
            guestSides.put(id, pair[0]);
        }
        int guestId = id;
        pair[0].listen(new LinkListener() {
            @Override
            public void onLine(String line) {
                relaySide.send("c " + guestId + " " + line);
            }

            @Override
            public void onClose() {
                synchronized (RelayEmulator.this) {
                    guestSides.remove(guestId, pair[0]);
                }
                relaySide.send("- " + guestId);
            }
        });
        relaySide.send("+ " + id);
        return pair[1];
    }

    /**
     * Cuts the connection to the host, as a lost network does.
     */
    public void dropHost() {
        relaySide.close();
    }

    private synchronized MemoryLink guestSide(int id) {
        return guestSides.get(id);
    }
}
