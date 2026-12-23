package carcassonne.multiplayer.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests the Noise handshake against the official test vector and against the attacks the design must stop.
 */
class NoiseHandshakeTest {
    private static final HexFormat HEX = HexFormat.of();
    private static final byte[] PROLOGUE = "carcassonne/1 room seat 1".getBytes(StandardCharsets.US_ASCII);

    private static byte[] psk(int fill) {
        byte[] psk = new byte[NoiseHandshake.PSK_BYTES];
        Arrays.fill(psk, (byte) fill);
        return psk;
    }

    private record Pair(NoiseHandshake initiator, NoiseHandshake responder) {
    }

    private static Pair pair() throws NoiseException {
        return new Pair(NoiseHandshake.initiator(psk(7), PROLOGUE), NoiseHandshake.responder(psk(7), PROLOGUE));
    }

    private static Pair[] complete() throws NoiseException {
        Pair pair = pair();
        byte[] first = pair.initiator().writeMessage(new byte[0]);
        pair.responder().readMessage(first);
        byte[] second = pair.responder().writeMessage(new byte[0]);
        pair.initiator().readMessage(second);
        return new Pair[] {pair};
    }

    @Test
    @DisplayName("It reproduces the official test vector for Noise_NNpsk0_25519_ChaChaPoly_SHA256, handshake and transport")
    void testOfficialVector() throws IOException, NoiseException {
        Properties vector = new Properties();
        try (InputStream stream = NoiseHandshakeTest.class.getResourceAsStream("noise-nnpsk0-vector.properties")) {
            vector.load(new java.io.InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        assertEquals(NoiseHandshake.PROTOCOL_NAME, vector.getProperty("protocol_name"));
        NoiseHandshake initiator = NoiseHandshake.withEphemeral(true, HEX.parseHex(vector.getProperty("init_psks")),
                HEX.parseHex(vector.getProperty("init_prologue")), HEX.parseHex(vector.getProperty("init_ephemeral")));
        NoiseHandshake responder = NoiseHandshake.withEphemeral(false, HEX.parseHex(vector.getProperty("resp_psks")),
                HEX.parseHex(vector.getProperty("resp_prologue")), HEX.parseHex(vector.getProperty("resp_ephemeral")));

        byte[] first = initiator.writeMessage(payload(vector, 0));
        assertEquals(ciphertext(vector, 0), HEX.formatHex(first));
        assertArrayEquals(payload(vector, 0), responder.readMessage(first));

        byte[] second = responder.writeMessage(payload(vector, 1));
        assertEquals(ciphertext(vector, 1), HEX.formatHex(second));
        assertArrayEquals(payload(vector, 1), initiator.readMessage(second));

        assertTrue(initiator.isComplete() && responder.isComplete());
        assertEquals(vector.getProperty("handshake_hash"), HEX.formatHex(initiator.transport().handshakeHash()));
        assertEquals(vector.getProperty("handshake_hash"), HEX.formatHex(responder.transport().handshakeHash()));

        int count = Integer.parseInt(vector.getProperty("messages"));
        assertTrue(count > 2);
        for (int i = 2; i < count; i++) {
            boolean fromInitiator = i % 2 == 0;
            NoiseTransport sender = (fromInitiator ? initiator : responder).transport();
            NoiseTransport receiver = (fromInitiator ? responder : initiator).transport();
            byte[] encrypted = sender.encrypt(payload(vector, i));
            assertEquals(ciphertext(vector, i), HEX.formatHex(encrypted), "message " + i);
            assertArrayEquals(payload(vector, i), receiver.decrypt(encrypted));
        }
    }

    private static byte[] payload(Properties vector, int index) {
        return HEX.parseHex(vector.getProperty("message." + index + ".payload"));
    }

    private static String ciphertext(Properties vector, int index) {
        return vector.getProperty("message." + index + ".ciphertext");
    }

    @Test
    @DisplayName("Two sides with the same key and prologue agree, in both directions, with payloads in the handshake")
    void testRoundTrip() throws NoiseException {
        Pair pair = pair();
        byte[] hello = "hello".getBytes(StandardCharsets.US_ASCII);
        byte[] answer = "answer".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(hello, pair.responder().readMessage(pair.initiator().writeMessage(hello)));
        assertArrayEquals(answer, pair.initiator().readMessage(pair.responder().writeMessage(answer)));
        assertArrayEquals(pair.initiator().transport().handshakeHash(), pair.responder().transport().handshakeHash());
        NoiseTransport client = pair.initiator().transport();
        NoiseTransport host = pair.responder().transport();
        for (int i = 0; i < 200; i++) {
            byte[] toHost = ("to host " + i).getBytes(StandardCharsets.US_ASCII);
            byte[] toClient = ("to client " + i).getBytes(StandardCharsets.US_ASCII);
            assertArrayEquals(toHost, host.decrypt(client.encrypt(toHost)));
            assertArrayEquals(toClient, client.decrypt(host.encrypt(toClient)));
        }
    }

    @Test
    @DisplayName("Every session has its own keys: the same messages encrypt differently")
    void testFreshKeys() throws NoiseException {
        NoiseTransport first = complete()[0].initiator().transport();
        NoiseTransport second = complete()[0].initiator().transport();
        assertTrue(!Arrays.equals(first.handshakeHash(), second.handshakeHash()));
        assertTrue(!Arrays.equals(first.encrypt(new byte[] {1}), second.encrypt(new byte[] {1})));
    }

    @Test
    @DisplayName("A wrong pre-shared key fails at the first message")
    void testWrongKey() throws NoiseException {
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        NoiseHandshake responder = NoiseHandshake.responder(psk(8), PROLOGUE);
        byte[] first = initiator.writeMessage(new byte[0]);
        assertThrows(NoiseException.class, () -> responder.readMessage(first));
        assertThrows(IllegalStateException.class, () -> responder.writeMessage(new byte[0]));
    }

    @Test
    @DisplayName("A different prologue, for example another room or seat, fails at the first message")
    void testWrongPrologue() throws NoiseException {
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        NoiseHandshake responder = NoiseHandshake.responder(psk(7), "carcassonne/1 room seat 2".getBytes(StandardCharsets.US_ASCII));
        byte[] first = initiator.writeMessage(new byte[0]);
        assertThrows(NoiseException.class, () -> responder.readMessage(first));
    }

    @Test
    @DisplayName("Changing any bit of either handshake message makes it fail")
    void testTamperedHandshake() throws NoiseException {
        byte[] reference = pair().initiator().writeMessage(new byte[0]);
        for (int i = 0; i < reference.length; i++) {
            Pair pair = pair();
            byte[] first = pair.initiator().writeMessage(new byte[0]);
            first[i] ^= 1;
            assertThrows(NoiseException.class, () -> pair.responder().readMessage(first), "first message, byte " + i);
        }
        byte[] referenceSecond = answerLength();
        for (int i = 0; i < referenceSecond.length; i++) {
            Pair pair = pair();
            pair.responder().readMessage(pair.initiator().writeMessage(new byte[0]));
            byte[] second = pair.responder().writeMessage(new byte[0]);
            second[i] ^= 1;
            assertThrows(NoiseException.class, () -> pair.initiator().readMessage(second), "second message, byte " + i);
        }
    }

    private static byte[] answerLength() throws NoiseException {
        Pair pair = pair();
        pair.responder().readMessage(pair.initiator().writeMessage(new byte[0]));
        return pair.responder().writeMessage(new byte[0]);
    }

    @Test
    @DisplayName("Messages that are too short or too long are refused")
    void testSizes() throws NoiseException {
        for (int length : new int[] {0, 1, 47, NoiseHandshake.MAX_MESSAGE + 1}) {
            NoiseHandshake responder = NoiseHandshake.responder(psk(7), PROLOGUE);
            assertThrows(NoiseException.class, () -> responder.readMessage(new byte[length]), "length " + length);
        }
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        assertThrows(NoiseException.class, () -> initiator.writeMessage(new byte[NoiseHandshake.MAX_MESSAGE]));
    }

    @Test
    @DisplayName("A public key of small order is refused, so the shared secret cannot be forced to a known value")
    void testSmallOrderKey() throws NoiseException {
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        initiator.writeMessage(new byte[0]);
        assertThrows(NoiseException.class, () -> initiator.readMessage(new byte[48]));
    }

    @Test
    @DisplayName("A replayed first message gives the replayer no session with the original peer")
    void testReplayedFirstMessage() throws NoiseException {
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        byte[] first = initiator.writeMessage(new byte[0]);
        NoiseHandshake realResponder = NoiseHandshake.responder(psk(7), PROLOGUE);
        realResponder.readMessage(first);
        initiator.readMessage(realResponder.writeMessage(new byte[0]));
        NoiseTransport client = initiator.transport();
        byte[] secret = client.encrypt("secret".getBytes(StandardCharsets.US_ASCII));

        NoiseHandshake otherResponder = NoiseHandshake.responder(psk(7), PROLOGUE);
        otherResponder.readMessage(first);
        otherResponder.writeMessage(new byte[0]);
        assertThrows(NoiseException.class, () -> otherResponder.transport().decrypt(secret));
        assertTrue(!Arrays.equals(realResponder.transport().handshakeHash(), otherResponder.transport().handshakeHash()));
    }

    @Test
    @DisplayName("Transport messages do not decrypt when repeated, reordered, dropped or sent back")
    void testTransportAttacks() throws NoiseException {
        Pair pair = complete()[0];
        NoiseTransport client = pair.initiator().transport();
        NoiseTransport host = pair.responder().transport();
        byte[] one = client.encrypt(new byte[] {1});
        byte[] two = client.encrypt(new byte[] {2});
        byte[] three = client.encrypt(new byte[] {3});
        assertThrows(NoiseException.class, () -> host.decrypt(two));
        assertArrayEquals(new byte[] {1}, host.decrypt(one));
        assertThrows(NoiseException.class, () -> host.decrypt(one));
        assertThrows(NoiseException.class, () -> host.decrypt(three));
        assertArrayEquals(new byte[] {2}, host.decrypt(two));
        assertThrows(NoiseException.class, () -> client.decrypt(client.encrypt(new byte[] {9})));
    }

    @Test
    @DisplayName("Any changed byte of a transport message is detected")
    void testTamperedTransport() throws NoiseException {
        for (int i = 0; i < 17; i++) {
            Pair pair = complete()[0];
            byte[] message = pair.initiator().transport().encrypt(new byte[] {42});
            message[i % message.length] ^= 1;
            assertThrows(NoiseException.class, () -> pair.responder().transport().decrypt(message));
        }
    }

    @Test
    @DisplayName("The size limits of a transport message hold")
    void testTransportLimits() throws NoiseException {
        Pair pair = complete()[0];
        NoiseTransport client = pair.initiator().transport();
        NoiseTransport host = pair.responder().transport();
        byte[] largest = new byte[NoiseHandshake.MAX_MESSAGE - 16];
        assertEquals(largest.length, host.decrypt(client.encrypt(largest)).length);
        assertThrows(NoiseException.class, () -> client.encrypt(new byte[NoiseHandshake.MAX_MESSAGE - 15]));
        assertThrows(NoiseException.class, () -> host.decrypt(new byte[15]));
        assertThrows(NoiseException.class, () -> host.decrypt(new byte[NoiseHandshake.MAX_MESSAGE + 1]));
    }

    @Test
    @DisplayName("The handshake refuses use out of order, after a failure and after completion")
    void testMisuse() throws NoiseException {
        NoiseHandshake initiator = NoiseHandshake.initiator(psk(7), PROLOGUE);
        assertThrows(IllegalStateException.class, () -> initiator.readMessage(new byte[48]));
        assertThrows(IllegalStateException.class, initiator::transport);
        byte[] first = initiator.writeMessage(new byte[0]);
        assertThrows(IllegalStateException.class, () -> initiator.writeMessage(new byte[0]));
        NoiseHandshake responder = NoiseHandshake.responder(psk(7), PROLOGUE);
        assertThrows(IllegalStateException.class, () -> responder.writeMessage(new byte[0]));
        responder.readMessage(first);
        assertThrows(IllegalStateException.class, () -> responder.readMessage(first));
        initiator.readMessage(responder.writeMessage(new byte[0]));
        assertThrows(IllegalStateException.class, () -> initiator.readMessage(new byte[48]));
        assertThrows(IllegalStateException.class, () -> responder.writeMessage(new byte[0]));
    }

    @Test
    @DisplayName("A pre-shared key of the wrong size is refused")
    void testKeySize() {
        assertThrows(IllegalArgumentException.class, () -> NoiseHandshake.initiator(new byte[31], PROLOGUE));
        assertThrows(IllegalArgumentException.class, () -> NoiseHandshake.responder(new byte[33], PROLOGUE));
    }

    @Test
    @DisplayName("A closed transport refuses everything and never passes data through")
    void testClosedTransport() throws NoiseException {
        Pair pair = complete()[0];
        NoiseTransport client = pair.initiator().transport();
        NoiseTransport host = pair.responder().transport();
        byte[] message = client.encrypt(new byte[] {1, 2, 3});
        host.close();
        client.close();
        assertThrows(NoiseException.class, () -> host.decrypt(message));
        assertThrows(NoiseException.class, () -> client.encrypt(new byte[] {1}));
        assertThrows(NoiseException.class, () -> client.decrypt(message));
    }
}
