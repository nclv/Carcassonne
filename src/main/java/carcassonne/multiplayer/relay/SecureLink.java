package carcassonne.multiplayer.relay;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import carcassonne.multiplayer.Limits;
import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.multiplayer.crypto.NoiseHandshake;
import carcassonne.multiplayer.crypto.NoiseTransport;

/**
 * A {@link Link} that encrypts and authenticates everything that goes through another one, so that whoever carries the
 * lines (the relay, Cloudflare, the network) can neither read nor change nor invent them. It first runs the Noise
 * handshake {@code Noise_NNpsk0_25519_ChaChaPoly_SHA256} with the secret key of the seat, then every line is one
 * encrypted message.
 * <p>
 * The lines on the carrying link are:
 * <ul>
 * <li>{@code n 1 <seat> <message>}: the first handshake message, from the player. The seat is public, it only tells the
 * host which key to use.</li>
 * <li>{@code n <message>}: the answer of the host.</li>
 * <li>{@code e <message>}: an encrypted line, in base64url.</li>
 * </ul>
 * Anything that is not valid, in any state, ends the connection without an answer, so a stranger learns nothing, not
 * even whether a seat exists. The prologue of the handshake contains the room and the seat, so a message made for
 * another room or seat does not work either.
 */
public final class SecureLink implements Link, LinkListener {
    /** Tells the host how the handshake of an accepted connection ends. */
    public interface Acceptance {
        /**
         * The handshake succeeded: the other side has the key of the seat. Called once, from the thread of the carrying link.
         * @param link is the encrypted connection, which has no listener yet.
         */
        void established(SecureLink link);

        /**
         * The connection ended before the handshake succeeded. Called once.
         */
        void failed();
    }

    /** Gives the keys of the seats that are open. */
    public interface Keys {
        /**
         * Looks up the key of a seat.
         * @param seat is the number of the player of the seat.
         * @return the 32 byte key, or null if the seat is not open.
         */
        byte[] keyFor(int seat);
    }

    /** The version of this layer, which is part of the prologue. */
    public static final int VERSION = 1;
    private static final String HELLO = "n";
    private static final String DATA = "e";
    private static final String VISITOR = "v";
    private static final int MAX_HANDSHAKE_LINE = 200;
    private static final int MAX_QUEUED = 64;
    // a line of the protocol, its tag, base64url without padding, and the two characters of the prefix
    static final int MAX_DATA_LINE = 2 + (Limits.MAX_LINE_LENGTH + 16 + 2) / 3 * 4;

    private final Link carrier;
    private final boolean initiator;
    private final Object sendLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean closeReported = new AtomicBoolean();
    private final List<String> queued = new ArrayList<>(); // guarded by sendLock
    private final List<String> early = new ArrayList<>(); // guarded by this
    private NoiseTransport transport; // guarded by sendLock for writing
    private volatile NoiseTransport ready;
    private volatile LinkListener listener;
    private volatile ScheduledFuture<?> deadline;
    private NoiseHandshake handshake; // only the thread of the carrier uses it
    private Keys keys;
    private String roomId;
    private Acceptance acceptance;
    private boolean visitor;
    private Consumer<SecureLink> secured;

    private SecureLink(Link carrier, boolean initiator) {
        this.carrier = carrier;
        this.initiator = initiator;
    }

    /**
     * Connects as the player: sends the first handshake message. Lines that are sent before the host has answered wait and
     * go out afterwards.
     * @param carrier is the connection to the host, for example through the relay.
     * @param code is the join code, which has the key.
     * @param timer closes the connection if the host does not answer in time.
     * @param timeout is how long the host has.
     * @return the encrypted connection.
     * @throws NoiseException if the handshake cannot start.
     */
    public static SecureLink connect(Link carrier, JoinCode code, ScheduledExecutorService timer, Duration timeout) throws NoiseException {
        SecureLink link = new SecureLink(carrier, true);
        byte[] key = code.key();
        link.handshake = NoiseHandshake.initiator(key, prologue(code.roomId(), code.seat()));
        Arrays.fill(key, (byte) 0);
        byte[] first = link.handshake.writeMessage(new byte[0]);
        link.start(timer, timeout);
        carrier.send(HELLO + " " + VERSION + " " + code.seat() + " " + encode(first));
        return link;
    }

    /**
     * Connects as a visitor, who has an invitation code and no key: the handshake uses a key that everybody can compute, so
     * it keeps out whoever only listens, but not whoever sits between the player and the host. That is why the two compare
     * {@link #verificationWords()} before the host lets the visitor in.
     * @param carrier is the connection to the host, for example through the relay.
     * @param roomId is the id of the room.
     * @param timer closes the connection if the host does not answer in time.
     * @param timeout is how long the host has.
     * @param secured is called with the link, from the thread of the carrying link, when the handshake is done and the
     * words can be shown.
     * @return the encrypted connection.
     * @throws NoiseException if the handshake cannot start.
     */
    public static SecureLink connectVisitor(Link carrier, String roomId, ScheduledExecutorService timer, Duration timeout,
            Consumer<SecureLink> secured) throws NoiseException {
        SecureLink link = new SecureLink(carrier, true);
        link.secured = secured;
        byte[] key = visitorKey(roomId);
        link.handshake = NoiseHandshake.initiator(key, prologue(roomId, VISITOR));
        Arrays.fill(key, (byte) 0);
        byte[] first = link.handshake.writeMessage(new byte[0]);
        link.start(timer, timeout);
        carrier.send(HELLO + " " + VERSION + " " + VISITOR + " " + encode(first));
        return link;
    }

    /**
     * Takes over a connection from a player, as the host. It reports to {@code acceptance} when the player has proven that
     * it has the key of a seat, or has completed the handshake of a visitor, or when the connection ended without that.
     * @param carrier is the connection from the player.
     * @param keys gives the keys of the open seats.
     * @param roomId is the id of the room, which is part of the prologue.
     * @param timer closes the connection if the handshake takes too long.
     * @param timeout is how long the player has.
     * @param acceptance is told how it ends.
     */
    public static void accept(Link carrier, Keys keys, String roomId, ScheduledExecutorService timer, Duration timeout, Acceptance acceptance) {
        SecureLink link = new SecureLink(carrier, false);
        link.keys = keys;
        link.roomId = roomId;
        link.acceptance = acceptance;
        link.start(timer, timeout);
    }

    /**
     * Gives the prologue of the handshake, which both sides must compute the same.
     * @param roomId is the id of the room.
     * @param seat is the number of the player of the seat.
     * @return the bytes.
     */
    static byte[] prologue(String roomId, int seat) {
        return prologue(roomId, Integer.toString(seat));
    }

    private static byte[] prologue(String roomId, String seat) {
        return ("carcassonne/" + VERSION + " " + roomId + " " + seat).getBytes(StandardCharsets.US_ASCII);
    }

    // the key of the handshake of a visitor: nothing secret, it only ties the handshake to the room
    private static byte[] visitorKey(String roomId) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(("carcassonne/visitor/" + VERSION + " " + roomId).getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is part of every Java.", exception);
        }
    }

    /**
     * Tells whether the other side is a visitor: it has no key of a seat, and the host has to decide whether to let it in.
     * @return true for a visitor.
     */
    public boolean isVisitor() {
        return visitor;
    }

    /**
     * Gives the words that both sides compare to be sure that nobody sits between them. Only valid once the handshake is
     * done.
     * @return the words, separated by spaces.
     */
    public String verificationWords() {
        NoiseTransport current = ready;
        if (current == null) {
            throw new IllegalStateException("The handshake is not done.");
        }
        return Verification.words(current.handshakeHash());
    }

    private void start(ScheduledExecutorService timer, Duration timeout) {
        deadline = timer.schedule(() -> {
            if (ready == null) {
                closeLink();
            }
        }, timeout.toMillis(), TimeUnit.MILLISECONDS);
        carrier.listen(this);
    }

    @Override
    public void listen(LinkListener newListener) {
        List<String> waiting;
        synchronized (this) {
            listener = newListener;
            waiting = new ArrayList<>(early);
            early.clear();
        }
        waiting.forEach(newListener::onLine);
        if (closed.get()) {
            reportClose();
        }
    }

    @Override
    public void send(String line) {
        boolean failed = false;
        synchronized (sendLock) {
            if (closed.get()) {
                return;
            }
            byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > Limits.MAX_LINE_LENGTH) {
                failed = true;
            } else if (transport == null) {
                failed = queued.size() >= MAX_QUEUED || !initiator;
                if (!failed) {
                    queued.add(line);
                }
            } else {
                failed = !sendEncrypted(bytes);
            }
        }
        if (failed) {
            closeLink();
        }
    }

    @Override
    public void close() {
        closeLink();
    }

    @Override
    public void onLine(String line) {
        if (closed.get()) {
            return;
        }
        String text = null;
        try {
            if (ready != null) {
                text = decrypt(line);
            } else if (initiator) {
                finishAsInitiator(line);
            } else {
                answerAsResponder(line);
            }
        } catch (NoiseException | IllegalArgumentException | CharacterCodingException exception) {
            closeLink(); // no answer and no detail: a stranger learns nothing
            return;
        }
        if (text != null) {
            LinkListener target;
            boolean overflow = false;
            synchronized (this) {
                target = listener;
                if (target == null) {
                    overflow = early.size() >= MAX_QUEUED;
                    if (!overflow) {
                        early.add(text);
                    }
                }
            }
            if (overflow) {
                closeLink();
            } else if (target != null) {
                target.onLine(text);
            }
        }
    }

    @Override
    public void onClose() {
        closeLink();
    }

    private String decrypt(String line) throws NoiseException, CharacterCodingException {
        if (line.length() > MAX_DATA_LINE || !line.startsWith(DATA + " ")) {
            throw new IllegalArgumentException("Not an encrypted line.");
        }
        byte[] plain = ready.decrypt(decode(line.substring(2)));
        if (plain.length > Limits.MAX_LINE_LENGTH) {
            throw new IllegalArgumentException("The line is too long.");
        }
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(plain)).toString();
    }

    private void finishAsInitiator(String line) throws NoiseException {
        String[] parts = line.split(" ", -1);
        if (line.length() > MAX_HANDSHAKE_LINE || parts.length != 2 || !HELLO.equals(parts[0])) {
            throw new IllegalArgumentException("Not a handshake answer.");
        }
        handshake.readMessage(decode(parts[1]));
        synchronized (sendLock) {
            transport = handshake.transport();
            ready = transport;
            for (String waiting : queued) {
                if (!sendEncrypted(waiting.getBytes(StandardCharsets.UTF_8))) {
                    throw new NoiseException("A queued line could not be sent.");
                }
            }
            queued.clear();
        }
        cancelDeadline();
        if (secured != null) {
            secured.accept(this);
        }
    }

    private void answerAsResponder(String line) throws NoiseException {
        String[] parts = line.split(" ", -1);
        if (line.length() > MAX_HANDSHAKE_LINE || parts.length != 4 || !HELLO.equals(parts[0]) || !Integer.toString(VERSION).equals(parts[1])
                || !parts[2].matches("[0-9v]")) {
            throw new IllegalArgumentException("Not a handshake start.");
        }
        visitor = VISITOR.equals(parts[2]);
        byte[] key = visitor ? visitorKey(roomId) : keys.keyFor(Integer.parseInt(parts[2]));
        if (key == null) {
            throw new IllegalArgumentException("No such seat.");
        }
        try {
            handshake = NoiseHandshake.responder(key, prologue(roomId, parts[2]));
        } finally {
            Arrays.fill(key, (byte) 0);
        }
        handshake.readMessage(decode(parts[3]));
        byte[] answer = handshake.writeMessage(new byte[0]);
        synchronized (sendLock) {
            transport = handshake.transport();
            ready = transport; // before the answer goes out, a peer may reply at once
            carrier.send(HELLO + " " + encode(answer));
        }
        cancelDeadline();
        acceptance.established(this);
    }

    // must hold sendLock
    private boolean sendEncrypted(byte[] plain) {
        try {
            carrier.send(DATA + " " + encode(transport.encrypt(plain)));
            return true;
        } catch (NoiseException exception) {
            return false;
        }
    }

    private void closeLink() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        cancelDeadline();
        boolean established;
        synchronized (sendLock) {
            established = transport != null;
            if (transport != null) {
                transport.close();
            }
            queued.clear();
        }
        carrier.close();
        reportClose();
        if (!initiator && !established) {
            acceptance.failed();
        }
    }

    private void cancelDeadline() {
        ScheduledFuture<?> current = deadline;
        if (current != null) {
            current.cancel(false);
        }
    }

    private void reportClose() {
        LinkListener target = listener;
        if (target != null && closeReported.compareAndSet(false, true)) {
            target.onClose();
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] decode(String text) {
        byte[] bytes = Base64.getUrlDecoder().decode(text);
        if (!encode(bytes).equals(text)) {
            throw new IllegalArgumentException("The text is not canonical base64url.");
        }
        return bytes;
    }
}
