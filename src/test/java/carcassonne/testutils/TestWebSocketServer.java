package carcassonne.testutils;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A small WebSocket server (RFC 6455) for tests, which accepts one connection on the local machine. It records the
 * request, the text messages and the close, and sends what the test tells it to send.
 */
public final class TestWebSocketServer implements AutoCloseable {
    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final int TEXT = 1;
    private static final int BINARY = 2;
    private static final int CLOSE = 8;
    private static final int PING = 9;
    private static final int PONG = 10;

    private final ServerSocket server;
    private final Thread thread;
    private final List<String> received = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, String> headers = Collections.synchronizedMap(new HashMap<>());
    private volatile String path;
    private volatile Socket socket;
    private volatile boolean clientClosed;
    private volatile boolean open;

    private TestWebSocketServer() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        thread = new Thread(this::serve, "test-websocket-server");
        thread.setDaemon(true);
    }

    /**
     * Starts the server.
     * @return the server, which listens already.
     * @throws IOException if it cannot listen.
     */
    public static TestWebSocketServer start() throws IOException {
        TestWebSocketServer instance = new TestWebSocketServer();
        instance.thread.start();
        return instance;
    }

    /**
     * Gives the port.
     * @return the port the server listens on.
     */
    public int port() {
        return server.getLocalPort();
    }

    /**
     * Gives the path of the request that opened the connection.
     * @return the path, or null before a client connected.
     */
    public String path() {
        return path;
    }

    /**
     * Gives a header of the request, with its name in lower case.
     * @param name is the name of the header.
     * @return the value, or null if the request had no such header.
     */
    public String header(String name) {
        return headers.get(name.toLowerCase());
    }

    /**
     * Gives the text messages received so far.
     * @return a copy of the messages.
     */
    public List<String> received() {
        synchronized (received) {
            return new ArrayList<>(received);
        }
    }

    /**
     * Tells whether the client has sent a close message.
     * @return true if it did.
     */
    public boolean clientClosed() {
        return clientClosed;
    }

    /**
     * Tells whether a client is connected.
     * @return true if the handshake is done.
     */
    public boolean isOpen() {
        return open;
    }

    /**
     * Sends a text message.
     * @param text is the message.
     * @throws IOException if the connection is gone.
     */
    public void sendText(String text) throws IOException {
        write(TEXT | 0x80, text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Sends a text message in several frames.
     * @param parts are the parts of the message.
     * @throws IOException if the connection is gone.
     */
    public void sendFragmented(String... parts) throws IOException {
        for (int i = 0; i < parts.length; i++) {
            int opcode = i == 0 ? TEXT : 0;
            int fin = i == parts.length - 1 ? 0x80 : 0;
            write(opcode | fin, parts[i].getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Sends a binary message.
     * @param data is the message.
     * @throws IOException if the connection is gone.
     */
    public void sendBinary(byte[] data) throws IOException {
        write(BINARY | 0x80, data);
    }

    /**
     * Sends a close message.
     * @throws IOException if the connection is gone.
     */
    public void sendClose() throws IOException {
        write(CLOSE | 0x80, new byte[] {0x03, (byte) 0xE8});
    }

    /**
     * Cuts the connection without a close message.
     * @throws IOException if closing fails.
     */
    public void cut() throws IOException {
        Socket current = socket;
        if (current != null) {
            current.close();
        }
    }

    @Override
    public void close() throws IOException {
        server.close();
        cut();
    }

    private synchronized void write(int firstByte, byte[] payload) throws IOException {
        OutputStream out = socket.getOutputStream();
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        frame.write(firstByte);
        if (payload.length < 126) {
            frame.write(payload.length);
        } else if (payload.length < 65_536) {
            frame.write(126);
            frame.write(payload.length >> 8);
            frame.write(payload.length);
        } else {
            frame.write(127);
            for (int shift = 56; shift >= 0; shift -= 8) {
                frame.write((int) ((long) payload.length >> shift));
            }
        }
        frame.write(payload);
        out.write(frame.toByteArray());
        out.flush();
    }

    private void serve() {
        try (Socket client = server.accept()) {
            socket = client;
            InputStream in = client.getInputStream();
            handshake(in);
            open = true;
            read(new DataInputStream(in));
        } catch (IOException exception) {
            // the test ended the connection
        } finally {
            open = false;
        }
    }

    private void handshake(InputStream in) throws IOException {
        StringBuilder request = new StringBuilder();
        while (!request.toString().endsWith("\r\n\r\n")) {
            int next = in.read();
            if (next < 0) {
                throw new IOException("closed");
            }
            request.append((char) next);
        }
        String[] lines = request.toString().split("\r\n");
        path = lines[0].split(" ")[1];
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                headers.put(lines[i].substring(0, colon).toLowerCase(), lines[i].substring(colon + 1).trim());
            }
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest((headers.get("sec-websocket-key") + GUID).getBytes(StandardCharsets.US_ASCII));
            String response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                    + Base64.getEncoder().encodeToString(digest) + "\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(response.getBytes(StandardCharsets.US_ASCII));
            out.flush();
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IOException(exception);
        }
    }

    private void read(DataInputStream in) throws IOException {
        StringBuilder message = new StringBuilder();
        while (true) {
            int first = in.readUnsignedByte();
            int second = in.readUnsignedByte();
            long length = second & 0x7f;
            if (length == 126) {
                length = in.readUnsignedShort();
            } else if (length == 127) {
                length = in.readLong();
            }
            byte[] mask = new byte[4];
            in.readFully(mask);
            byte[] payload = new byte[(int) length];
            in.readFully(payload);
            for (int i = 0; i < payload.length; i++) {
                payload[i] ^= mask[i % 4];
            }
            int opcode = first & 0x0f;
            if (opcode == CLOSE) {
                clientClosed = true;
                write(CLOSE | 0x80, payload);
                return;
            } else if (opcode == PING) {
                write(PONG | 0x80, payload);
            } else if (opcode == TEXT || opcode == 0) {
                message.append(new String(payload, StandardCharsets.UTF_8));
                if ((first & 0x80) != 0) {
                    received.add(message.toString());
                    message.setLength(0);
                }
            }
        }
    }
}
