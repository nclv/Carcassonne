# Cryptography inventory

Every cryptographic primitive that remote play uses, where, and who provides it. The reasons are in [How remote play works and how it is secured](../explanation/multiplayer-security.md); the formats are in [Multiplayer protocol](multiplayer-protocol.md).

| What | Primitive | Where | Provided by |
|---|---|---|---|
| Connection to the relay | TLS (`wss`, `https`); plain `ws` and `http` only for `localhost` | Game and relay | JDK `HttpClient` and Cloudflare |
| Key agreement of a session | X25519 (RFC 7748) | Game, `carcassonne.multiplayer.crypto` | JDK |
| Encryption of every game line | ChaCha20-Poly1305 (RFC 8439), a counter as the nonce, one key per direction | Game | JDK |
| Handshake | `Noise_NNpsk0_25519_ChaChaPoly_SHA256`, written out in the game from the Noise specification | Game | The game, on the JDK primitives |
| Hash and key derivation of the handshake | SHA-256 and HMAC-SHA256 from the JDK; HKDF (Noise specification, section 4.3) written in the game on top of the JDK HMAC | Game | JDK and the game |
| Key of a seat, join code | 32 random bytes | Game | `SecureRandom` |
| Short invitation code | three words from a list of 1,024 (30 bits) | Game | `SecureRandom` |
| Key of a visitor before the host lets a player in | `SHA-256("carcassonne/visitor/1 " + room id)`. Public on purpose: it only keeps out someone who merely listens | Game | JDK |
| Verification words | `SHA-256("carcassonne/verification/1" + handshake hash)`, 30 bits as three words | Game | JDK |
| Room id | 16 random bytes and `HMAC-SHA256("room:" + bytes)` with the secret of the relay | Relay | Web Crypto in the Worker |
| Host token | `HMAC-SHA256("host:" + room id)` with the secret of the relay | Relay | Web Crypto in the Worker |
| Comparison of the optional access key | Both values are HMAC-SHA256 under a random key and the results are compared, so no comparison of secret text is hand-written | Relay | Web Crypto in the Worker |

Test vectors: the handshake against the official vector of the Noise protocol, X25519 against RFC 7748 and the Wycheproof suite, ChaCha20-Poly1305 against the Wycheproof suite, and the room id against a vector that `RoomIdTest.java` and `room-id.test.js` share.

The handshake is the game's own implementation of the Noise specification: see the explanation page for why, and for the post-quantum position.
