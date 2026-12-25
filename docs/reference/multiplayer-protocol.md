# Multiplayer protocol

The formats of the three layers that a line of the game goes through, and the limits of each. For the reasons behind them see [How remote play works and how it is secured](../explanation/multiplayer-security.md). Sources: `carcassonne.multiplayer` (game lines), `carcassonne.multiplayer.crypto` and `carcassonne.multiplayer.relay` (encryption, join code, relay), `relay/src` (the Worker).

```mermaid
flowchart TB
    G["Game lines: hello, welcome, showTile, placeTile ... (text, at most 8192 characters)"]
    S["Encrypted lines: e &lt;base64url&gt; (Noise session between host and player)"]
    R["Relay lines: c &lt;id&gt; &lt;line&gt;, + id, - id, x id (host side only)"]
    W["WebSocket text messages over TLS"]
    G --> S --> R --> W
```

## Layer 1: game lines

A line is a command and its arguments, tokens separated by single spaces, without line breaks.

| Rule | Value |
|---|---|
| Characters of a token | letters, digits, `.`, `_`, `-` as they are; every other character as the percent-encoded bytes of its UTF-8 form; the empty text as `~` |
| Longest line | 8192 characters |
| Most tokens in a line | 64 |
| Longest token | 3072 characters of the escaped form |

Every decoder checks the length, the token count, the token length and the arguments, and reports an error as a `ProtocolException`; whoever receives an invalid line closes the connection.

**Introduction**, the first line of a player, inside the encrypted session:

| Line | From | Meaning |
|---|---|---|
| `hello <version> <token>` | player | The protocol version (now 1) and the join token, which is the key of the seat in base64url |
| `welcome <seat>` | host | Accepted; the number of the player of the seat |
| `reject version` | host | The versions differ; the connection is closed |
| `reject denied` | host | The token matches no open seat (it is wrong, or its seat was closed, or it was used before the game started), or the game has started and the token is not one of a seat; the connection is closed |

**Admission**, only for a player who joins with a short invitation code, inside the encrypted session and before the introduction (see [Invitation codes](#invitation-codes)):

| Line | From | Meaning |
|---|---|---|
| `visit 1 <code> <name>` | player | Asks to join with the code and a name. The name is at most 24 characters, without control characters, invisible characters or angle brackets |
| `approved <token>` | host | The host let the player in; the token is the key of the seat, and the normal introduction with `hello` follows on the same connection |
| `denied` | host | The host refused; the connection is closed |

**Chat**: a player sends `chat <text>`; the host decides who the sender is and sends `chatMessage <sender> <text> <name>` to every seat. The sender is a seat number, `-2` for the host or `-1` for the game (a player left or came back); a message of the game has no name. The name is the one the host knows for the seat (seat 0 for the host), so that everybody can show it before the game has sent the names. The host reads a token of at most 1,000 characters in its escaped form (so fewer for text with characters outside ASCII), removes control characters, invisible characters and characters that change the text direction, collapses spaces, and cuts the text to 200 characters. A player may send a burst of 5 messages and then 1 per second; more are dropped, and the player is not disconnected.

**Batch**: `batch <line> <line> ...` carries complete event lines, each as one token, so that a player who comes back to a running game is brought up to date in a few lines. At most 63 lines, 7,000 characters in total and 3,000 characters per token; a batch cannot contain a batch.

**Events**, from the host to the seat they belong to: `resetGrid`, `rebuildGrid`, `showTile`, `highlightFreeSpot`, `highlightPlacement`, `resetPlacementHighlights`, `showMeeple`, `removeMeeple`, `showMeeplePreview`, `resetMeeplePreview`, `setActivePlayer`, `rebuildScoreboard`, `updateScore`, `updateStackSize`, `disableScoreboard`, `showTileSelection`, `updateTileSelection`, `hideTileSelection`, `showMeepleSelection`, `hideMeepleSelection`, `showGameOver`, `closeGameOver`, `showMessage`, `showGold`, `showTower`, `showCapture`, `showRansom`, `showPrisoner`.

Events about the shared board go to every seat. The tile selection (the hand), the meeple selection and the meeple preview go only to the seat they belong to. A message goes to the seat whose turn it is. The events carry public data only (names, colours, scores, meeples), never the hands of other players.

**Requests**, from a player to the host: `placeTile <x> <y>`, `selectTile <index>`, `rotateTile <direction>`, `placeMeeple <direction> <kind> [<builder or pig>]`, `placeTower <x> <y> <meeple>` (a floor on the tower of the tile on `x y`, or with `true` a meeple on it, instead of placing a meeple), `buyBack <jailer> <kind>` (the active player buys back a meeple from the player with this number), `chooseCapture <x> <y> <onTower>` (while the player chooses the meeple that a floor captures: the meeple on the tower of the tile on `x y` if `onTower` is true; the meeple on a feature is chosen with `placeTile x y`), `skip`. The host accepts a request only in the turn of the seat that sent it. Starting, aborting, saving and replaying are not requests: only the host does these.

Two events carry optional trailing tokens: `showMeeple` adds the builder or pig that stands next to the meeple, and `updateScore` adds the goods tokens of the player (wine, grain and cloth, when the player has any goods, the king or the robber) followed by two truth values for the king and the robber (when the player holds one of them) and then the number of gold ingots the player has collected (when it is more than 0; the goods and the two truth values are sent then, too). `showGold x y n` tells that the tile on `x y` has `n` gold ingots now, 0 after a feature took them. The choice of the tile for the second ingot of a gold tile is the request `placeTile x y`, like the placement of a tile, while it is the turn of the seat.

The final scores in `showGameOver` have the points by feature of every seat (castle, road, monastery, fields) and, only if a player has points of goods, gold or ransom, one more number for each seat with these points, which can be negative.

The tower events: `updateScore` ends with the number of tower floors the player has left in a game with towers (the gold count is sent then, too, as the optional parts follow each other). `showTower x y floors [owner kind]` tells how many floors the tower of the tile on `x y` has and which meeple closes it, if one does. `showCapture x y onTower jailer` tells that the player `jailer` captured the meeple of the tile on `x y`, the one on its tower if `onTower` is true. The client does not get the result: its mirror applies the same rules (`Tower.capture`) to the same state, so it knows who holds the meeple and whether an exchange returned meeples, and the next `updateScore` lines are checked against that. `showRansom payer jailer kind` tells that `payer` bought back a meeple from `jailer`, and the mirror applies `Tower.buyBack`. `showPrisoner jailer owner kind` is sent only to a player who comes back to a running game, once for each prisoner, before the scores. The choice of the meeple to capture is the request `placeTile x y` with the tile of the meeple, or `skip`, while it is the turn of the seat.

**Limits on the host, per connection** (`Limits.DEFAULT`): at most 8 connections waiting for the introduction at once, 10 seconds to introduce, a burst of 30 lines and then 10 lines per second.

## Layer 2: the encrypted session

Handshake `Noise_NNpsk0_25519_ChaChaPoly_SHA256`; the pre-shared key is the 32 bytes of the seat's key; the prologue is the ASCII text `carcassonne/1 <roomId> <seat>`.

A player who joins with a short invitation code has no seat key yet. That player writes `v` instead of the seat number, the pre-shared key is `SHA-256("carcassonne/visitor/1 " + roomId)`, which everybody who knows the room id can compute, and the prologue ends with `v`. Such a handshake protects against someone who only listens; against someone who changes the messages, the words of the [verification](#invitation-codes) do.

| Line | From | Content |
|---|---|---|
| `n 1 <seat> <message>` | player | Version of this layer, seat number (public: it tells the host which key to use) and the first handshake message (48 bytes) in base64url without padding |
| `n <message>` | host | The second handshake message (48 bytes) |
| `e <message>` | both | One game line, UTF-8, as one Noise transport message (the line plus a 16 byte tag), base64url without padding |

Anything that does not match, in any state, closes the connection and gets no answer: not for an unknown seat, not for a wrong key, not for a wrong room. Base64 must be canonical (the receiver encodes what it decoded and compares). An encrypted line is at most 10,946 characters (a game line of 8192 characters plus the tag, in base64url, plus the 2 characters of the prefix). The host closes a connection that does not finish the handshake within 10 seconds and allows at most 4 handshakes at once (a limit of its own, besides the 8 connections of layer 1). Lines that the player sends before the host has answered wait in a queue of at most 64 and go out in order afterwards.

The two directions have different keys and a counter as the nonce; a failed decryption does not advance the counter, and the connection is closed on the first failure.

## Layer 3: the relay

**Connecting.** A WebSocket to `wss://<relay>/ws/<roomId>`, or `ws://localhost:<port>/ws/<roomId>` for a relay on the local machine.

- `<roomId>` is 64 characters of base64url: 16 random bytes followed by `HMAC-SHA256("room:" + those bytes)` with the secret of the relay as the key. Only the relay can make one, and it makes one for every `POST /rooms` (for those who show the access key, if the relay has one). The Worker verifies it before it touches a room.
- The answer to `POST /rooms` has two lines: the room id and the **host token**, `HMAC-SHA256("host:" + roomId)` with the same secret, in base64url. The token only works for that room.
- A **host** sends the header `Authorization: Bearer <host token>`. A **guest** sends no `Authorization` header.

| Situation | Answer |
|---|---|
| Not `GET`, or any path other than `/ws/<64 characters>` (the other routes are below) | `404` |
| No WebSocket upgrade | `426` |
| Room id that this relay did not make | `404` (the same as for any other path) |
| `Authorization` header present but not the token of this room | `404` |
| Host, and the room has a host already | `409` |
| Guest, and the room has no host | `404` |
| Guest, and the room has 4 guests | `503` |

**After the upgrade**, messages are text, 1 to 11,000 printable ASCII characters (0x20 to 0x7e). A connection that sends anything else is closed (1003 for binary, 1009 for a message that is too long, 1008 for invalid characters or for sending more than a burst of 60 messages and then 30 per second). When the host leaves, the room ends and every guest is closed.

**The host's connection carries the guests**, because the relay numbers the guests 1 to 4 in order of connection (the number has nothing to do with the seat):

| Line | Direction | Meaning |
|---|---|---|
| `+ <id>` | relay to host | Guest `id` connected |
| `- <id>` | relay to host | Guest `id` left |
| `c <id> <line>` | both | A line from or to guest `id` |
| `x <id>` | host to relay | Close guest `id` |

A guest's connection carries the lines directly, without these prefixes. The host rejects a line from the relay that does not follow this format and closes its connection to the relay.

**The other routes** (plain HTTPS; every answer is plain text and is not cached):

| Request | Answer |
|---|---|
| `POST /rooms`, no body | `200` with the room id and the host token on two lines; `401` if the relay has an access key and the request has no `Authorization: Bearer <access key>` with it; `429` if the client address made too many requests |
| `POST /codes`, header `Authorization: Bearer <host token>`, body: the room id, then one code per line (at most 8, 1,024 bytes in all) | `200`; `400` for a code of the wrong shape, a code twice in the request or more than 8 codes; `409` if another room has the code; `404` for a token that does not belong to the room, or a body that is too long |
| `GET /resolve/<code>` | `200` with the room id; `404` for an unknown or expired code; `429` for too many requests |
| Any other method or path | `404` |

A code is three lowercase words with hyphens (3 to 9 letters each), is kept for 2 hours, and is unique among the codes of all rooms. Players join before the game starts, so a code only has to last while the host waits for them; a player who comes back to a running game uses the long join code.

## Invitation codes

An invitation is a short code of three words, for example `amber-fox-river`, taken from a list of 1,024 words (30 bits). It is easy to say and type, and it is not a secret that protects anything: it only lets a player find the room (`GET /resolve/<code>`). What lets a player in is the host, after both compared three more words:

1. The player resolves the code and connects to the room as a guest with the visitor handshake (see layer 2), then sends `visit 1 <code> <name>`.
2. Both sides compute three words from the hash of their handshake: `SHA-256("carcassonne/verification/1" + handshake hash)`, 30 bits of it, as three words of 10 bits each from the same list. The words are the same if nobody changed the messages between them. Someone in the middle can only make them match by trying about a billion random keys within the 10 seconds that each side waits for the handshake, see [Invitation codes and the three words](../explanation/multiplayer-security.md#invitation-codes-and-the-three-words).
3. The player reads the words to the host, who types what was heard in a window. Only the same words enable the button that lets the player in; the host never sees the player's words, so that a button cannot be pressed without comparing.
4. On approval the host answers `approved <token>` with the key of the seat and the introduction follows. Otherwise the host answers `denied`, or the connection ends.

The host gives a visitor 30 seconds to send its request and 5 minutes to decide, and serves at most 4 visitors at once.

A host can also give a player the long join code below, which contains the key of the seat and needs no approval.

## The join code

`carcassonne1/<relay>/<roomId>/<seat>/<key>`

| Part | Rule |
|---|---|
| `<relay>` | A lower case host name with at least one dot, or `localhost` with an optional port. A relay that is reached by an IP address is refused, and only `localhost` may have a port and use `ws` instead of `wss` |
| `<roomId>` | 64 characters of base64url |
| `<seat>` | One digit, 0 to 4 (the number of the player, counting from 0) |
| `<key>` | 43 characters of canonical base64url: 32 random bytes from `SecureRandom` |

The whole code is at most 400 characters, and the parser reports an error without showing the key. The key is also the join token of the host session; there is one per seat. Before the game starts, a seat's key stops working once its player has left; in a running game it stays valid, so that the player can come back with the same code (see [How remote play works and how it is secured](../explanation/multiplayer-security.md#leaving-and-coming-back)).
