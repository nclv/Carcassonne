# How remote play works and how it is secured

This page explains the design of the multiplayer mode: who talks to whom, what each party can see and do, and why the cryptography is built the way it is. The exact formats are in [Multiplayer protocol](../reference/multiplayer-protocol.md), the Worker is described in [The relay](../reference/relay.md), and every primitive is listed in [Cryptography inventory](../reference/cryptography-inventory.md).

## What it is

One player **hosts** a game. The host's computer runs the whole game and decides everything. Other players **join** one seat each from their own computer and see the game as a stream of events; they send their moves to the host and the host accepts them only in their turn. Nobody needs to open a port or know an IP address: all computers connect out to a small **relay** that forwards short text lines between them.

```mermaid
flowchart LR
    H["Host<br/>game, rules, scores"] -- "wss (TLS)" --> R["Relay<br/>Cloudflare Worker + Durable Object"]
    P1["Player 1"] -- "wss (TLS)" --> R
    P2["Player 2"] -- "wss (TLS)" --> R
    H <-. "Noise session per player<br/>encrypted and authenticated end to end" .-> P1
    H <-. "Noise session per player" .-> P2
```

The relay is deliberately dumb. It makes room ids and host tokens, checks that a room id was made by itself, lets one host and up to four guests into a room, remembers the short invitation codes, checks that lines are short printable ASCII, rate limits them, and forwards them. It never parses the game and cannot read it, because the lines are encrypted between the host and each player.

## Who can do what

| Party | Can | Cannot |
|---|---|---|
| Someone on the network | See that a computer talks to Cloudflare, when, and how much | Read or change anything: the connection is TLS (`wss`), and inside it the game is encrypted again |
| The relay operator or Cloudflare | See room ids, connection times, sizes of messages, IP addresses; drop, delay or cut connections; replay a recorded line | Read the game, change a line without the receiver noticing, make a message that decrypts, or take a seat that was joined with a long code. A replayed first message gives a connection that cannot send anything valid. A seat joined with a short code is protected by the three words, see below |
| A stranger who knows a room id | Try to connect as a guest; fill the four guest slots so that real players are turned away | Get past the handshake: every guest needs the 256-bit key of an open seat, or the approval of the host |
| A stranger who knows a short invitation code | Find the room and ask to join. The host sees a window with the name that was typed | Get in: the host lets in only a player whose three words match the words that the host types, and someone between the player and the host gets matching words only with a lot of computing, see below |
| A stranger who knows only the address of the relay | Make a room and host a game of their own, unless the relay has an access key | Host in a room that the relay made for somebody else: a host token only works for its room |
| A player with the key of seat 2 | Play seat 2, in their turn only | Play another seat, act out of turn, or see the tiles in another player's hand: those events go only to their owner |
| The host | Everything in the game: the host is the referee | Be prevented from cheating. Remote play trusts the host for the game state; a client still checks every line it receives and closes the connection on anything invalid |

What the guarantees rest on: a join code contains a random 256-bit key that only the host and that one player know. Give a code to one person, through a private channel. Anyone who has a code can play that seat. Before the game starts, a code works for one connection and is used up when that connection ends; in a running game it stays valid so that the player can come back, and a connection that shows it replaces the current connection of that seat, so the long code stays a secret for the whole game. A short invitation code is different on purpose: it is easy to say aloud and is not a secret, and what protects the seat is that the host types the three words the player reads out, see below.

## Why Noise

Two sides that share a secret and want an encrypted, authenticated channel with forward secrecy are the use case of the Noise Protocol Framework. The game uses `Noise_NNpsk0_25519_ChaChaPoly_SHA256`:

- **NN**: neither side has a long-term key pair. Each side makes a fresh X25519 key for each session, so a leak of the join code later does not open sessions that were recorded earlier (forward secrecy against a classical attacker).
- **psk0**: the 256-bit key of the seat is mixed into every key before anything else is sent. Without it, the first message does not authenticate, and nobody can complete the handshake, not even the relay or someone who knows the room id. This is what stops impersonation of the player and of the host.
- **ChaChaPoly**: ChaCha20-Poly1305 with a counter as the nonce and a separate key for each direction, so a message cannot be repeated, reordered, dropped or sent back to its sender without the receiver noticing.
- **SHA256**: the hash and HKDF of the handshake. The usual BLAKE2 variants are not in the JDK.

The prologue of the handshake contains the layer's version, the room id and the seat number, so a handshake made for another room or seat does not authenticate.

### Why the handshake is implemented in the game, and its tests

The usual advice is to take a cryptographic protocol from an audited library instead of writing it. No maintained, audited Noise library exists for Java, and the alternatives are worse for this project: Tink has no handshake (so the handshake would be a custom design on top of it) and needs a native provider for its post-quantum hybrid; libsodium needs native libraries and has no pre-shared-key handshake either. The game therefore contains its own implementation of the Noise specification, written as a literal transcription (about 600 lines with comments, in `carcassonne.multiplayer.crypto`) on the primitives of the JDK, and it is held to these conditions:

- It must reproduce the official test vector of the protocol, message by message (`NoiseHandshakeTest`).
- The primitives it uses must pass the test vectors of RFC 7748 and the Wycheproof suites for X25519 and ChaCha20-Poly1305 (`X25519Test`, `WycheproofTest`: 518 and 325 vectors).
- It must reject every attack listed in this page's table, with tests for tampering, repetition, reordering, dropping, reflection, replay, wrong key, wrong room, wrong seat, small-order public keys, oversized input and use after failure.

No independent cryptographic review has been done.

## Invitation codes and the three words

A long join code is safe but not something to say aloud. So an invitation also has a short code of three words, such as `amber-fox-river`, which a person can say, remember and type. The short code is not a secret and protects nothing by itself: it only tells the relay which room to connect to. The protection is a second step. The player's computer and the host's computer each compute three words from the hash of their own handshake and the player reads theirs to the host, who types what was heard. The button that lets the player in works only when the typed words are the same. If somebody sits between the two computers (the relay, or someone who controls it), there are two separate handshakes with different hashes, so the words differ unless the attacker does a lot of work, see below. The host never sees the player's words, because a button to click would be pressed without comparing.

Three words carry 30 bits, and that is the limit of this check. Someone between the two computers (the relay, or whoever controls it) runs two separate handshakes and has to make the words of both match. It can choose its own random key freely, but only after it has seen the key of the other side, so it has to try random keys until the words fit: about a billion tries (2^30), within the 10 seconds that each side waits for the handshake. That is out of reach of an opportunistic attacker and not of one with a lot of hardware, and every attempt shows a request window to the host, so a repeated attack is noticed. More words would raise the cost a thousandfold for each word. The security of the long code does not depend on this, and the long code stays available for a player who cannot call the host, or for a game where the relay is not trusted.

Why not a password-authenticated key exchange (PAKE) with the short code as the password? SRP and OPAQUE are designed for a client that logs in to a server that stores a verifier of the password: here nobody stores anything and the two sides are equals, so they do not fit. A balanced PAKE such as CPace or SPAKE2 fits equals, and it would limit an active attacker to one guess of the code per attempt. It does not fit this design yet for two reasons: the relay has to know the short code to find the room, so the code would not be secret from the relay, which is the party that the check is meant to hold off; and it needs a mature implementation, which the JDK does not have. A PAKE would need a second, secret part of the code that the relay never sees, and is a possible later step. Comparing words, which the player reads out through a second channel, is the established way to authenticate a key exchange between two people who can talk (the idea behind the safety numbers of secure messengers), and it needs no new primitive: the words come from the hash of the handshake that already exists. It has the usual weakness of any such check: it only helps if the host really types what the player says. If the players cannot talk to each other, use the long code.

## Text from other computers

Names, chat lines and messages come from another computer, so the game treats them as untrusted:

- Swing shows a label, button, tool tip or message that starts with an html tag as a web page, which could load an image from any address. Text from another computer never has angle brackets, so it cannot start with that tag.
- Error messages that quote the other side go through the same cleaning, and they are one line.
- The host decides who the sender of a chat line is. Names and chat lines lose control characters, invisible characters and characters that change the text direction. A name has at most 24 characters and a chat line 200.
- Chat is shown as plain text in a text area, not as a web page.

## Leaving and coming back

When a remote player leaves a running game, the game does not stop: a computer player plays the seat, and the chat says so. The player can return with the same long code (a seat's key stays valid in a running game). The host sends the situation of the game in a few lines, the computer hands the seat back at the start of the next turn, and the chat says that the player is back. A new connection with the key of a seat that still seems to have a connection replaces the old one, because the old one may be dead without the host having noticed. A game with only computer players holds the game logic busy, so a player who returns then has to wait for the end of the game.

## Post-quantum

X25519 is not post-quantum safe. A hybrid post-quantum key exchange matters for data that must stay confidential for many years; the moves of a board game do not. What the design does give: the 256-bit key of the seat is mixed into the session keys (the approach WireGuard uses), so recorded traffic stays confidential even against a future quantum computer as long as the join code stayed secret. If the code leaks later and X25519 is broken, a recording could be read. The version in the prologue makes it possible to replace the handshake by a standardized hybrid one when a maintained implementation exists. Combining the outputs of two algorithms by hand is a design of its own, so the game does not do it.

## Limits of the design

- **Joining after the start.** New seats can only be joined before the first round starts. A seat that was left can be returned to, see above.
- **A player who leaves** gives the seat to a computer player until the player returns. Before the start, the seat gets a new code.
- **Metadata** is visible to the relay and Cloudflare, see the table. Messages are not padded.
- **Denial of service** by someone who knows the room id (filling guest slots) or by Cloudflare is possible. The relay limits message size and rate per connection, limits room creation and code lookups per client address, and refuses what is invalid before waking a room; that does not stop a determined attacker. Without an access key anybody who knows the address of the relay can make rooms, and a relay on the free plan has daily limits of its own.
- **The relay secret** signs room ids and host tokens. It stays on the relay: players and hosts never see it, and a host cannot leak it. If it changes, all rooms stop working. The optional access key only decides who may make a room.
- **Short codes** live 2 hours on the relay (players join before the game starts), and the relay does not know the word list: it only checks the shape and that a code is unique.
- **Libraries** are the JDK for the client and Wrangler (installed with pnpm, install scripts disabled, a 21-day cooldown and a trust policy) for deploying the relay.
