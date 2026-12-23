// The rules of one room, without any Cloudflare API, so they can be tested with plain Node.
//
// A room has one host and up to four guests. The Worker decides the role of a connection before it reaches the room
// (the host proves it knows the access key, a guest does not), so no secret travels in the lines. A connection is either
// admitted or refused with an HTTP status; once admitted, the relay only forwards lines:
//   guest -> relay: <line>            host gets:  "c <id> <line>"
//   host -> relay:  "c <id> <line>"   guest <id> gets: <line>
//   host -> relay:  "x <id>"          closes guest <id>
//   relay -> host:  "+ <id>"          a guest joined,  "- <id>" a guest left
// The relay never looks into the lines, it only checks that they are short printable ASCII, which is what the game
// protocol sends. A room ends when its host leaves.

// The longest line of the game protocol is 8192 characters; encrypted it is 10946 characters, and 4 more with "c <id> ".
export const MAX_FRAME = 11_000;
export const MAX_GUESTS = 4;
export const BURST = 60;
export const PER_SECOND = 30;

const PRINTABLE = /^[\x20-\x7e]*$/;
const FROM_HOST = /^c ([1-9]) (.+)$/;
const CLOSE_GUEST = /^x ([1-9])$/;

export const HOST = "host";
export const GUEST = "guest";

/**
 * A socket as the rules see it: `send(text)`, `close(code, reason)`, `open`, and two fields that must survive between
 * messages: `state` (the role) and `rate` (the message budget).
 */
export class RoomCore {
  #now;

  /** @param now gives the time in milliseconds. */
  constructor({ now = Date.now } = {}) {
    this.#now = now;
  }

  /**
   * Decides whether a connection with this role may join. Returns `{ refusal: { status, reason } }`, or `{ state }`, which
   * the caller stores on the new socket before calling `joined`.
   */
  admit(role, sockets) {
    const host = sockets.find((it) => it.open && it.state?.role === HOST);
    if (role === HOST) {
      return host ? { refusal: { status: 409, reason: "taken" } } : { state: { role: HOST } };
    }
    if (role !== GUEST) {
      return { refusal: { status: 400, reason: "invalid-role" } };
    }
    if (!host) {
      return { refusal: { status: 404, reason: "no-host" } };
    }
    const used = new Set(sockets.filter((it) => it.open && it.state?.role === GUEST).map((it) => it.state.id));
    let id = 1;
    while (used.has(id)) {
      id++;
    }
    return id > MAX_GUESTS ? { refusal: { status: 503, reason: "full" } } : { state: { role: GUEST, id } };
  }

  /** Call once the admitted socket has its state: the host hears about a new guest. */
  joined(socket, sockets) {
    if (socket.state?.role === GUEST) {
      this.#hostOf(sockets, socket)?.send(`+ ${socket.state.id}`);
    }
  }

  /** Call for every message. `sockets` are all the connections of the room. */
  message(socket, data, sockets) {
    if (typeof data !== "string") {
      return this.#drop(socket, 1003, "Only text is accepted.");
    }
    if (data.length > MAX_FRAME) {
      return this.#drop(socket, 1009, "The message is too large.");
    }
    if (data.length === 0 || !PRINTABLE.test(data)) {
      return this.#drop(socket, 1008, "Invalid message.");
    }
    if (!this.#allow(socket)) {
      return this.#drop(socket, 1008, "Too many messages.");
    }
    switch (socket.state?.role) {
      case GUEST:
        return this.#fromGuest(socket, data, sockets);
      case HOST:
        return this.#fromHost(socket, data, sockets);
      default:
        return this.#drop(socket, 1008, "Unknown connection.");
    }
  }

  /** Call when a connection has ended. */
  close(socket, sockets) {
    const role = socket.state?.role;
    if (role === HOST) {
      for (const other of sockets) {
        if (other !== socket && other.open) {
          other.close(1001, "The host left.");
        }
      }
    } else if (role === GUEST) {
      this.#hostOf(sockets, socket)?.send(`- ${socket.state.id}`);
    }
  }

  #fromGuest(socket, data, sockets) {
    const host = this.#hostOf(sockets, socket);
    if (!host) {
      return this.#drop(socket, 1001, "The host left.");
    }
    host.send(`c ${socket.state.id} ${data}`);
  }

  #fromHost(socket, data, sockets) {
    let match = FROM_HOST.exec(data);
    if (match) {
      this.#guest(sockets, Number(match[1]))?.send(match[2]);
      return;
    }
    match = CLOSE_GUEST.exec(data);
    if (match) {
      this.#guest(sockets, Number(match[1]))?.close(1000, "Closed by the host.");
      return;
    }
    this.#drop(socket, 1008, "Invalid message.");
  }

  #hostOf(sockets, except) {
    return sockets.find((it) => it !== except && it.open && it.state?.role === HOST);
  }

  #guest(sockets, id) {
    return sockets.find((it) => it.open && it.state?.role === GUEST && it.state.id === id);
  }

  #drop(socket, code, reason) {
    socket.close(code, reason);
  }

  // a token bucket for the messages of one connection
  #allow(socket) {
    const now = this.#now();
    const rate = socket.rate ?? { tokens: BURST, last: now };
    rate.tokens = Math.min(BURST, rate.tokens + ((now - rate.last) / 1000) * PER_SECOND);
    rate.last = now;
    socket.rate = rate;
    if (rate.tokens < 1) {
      return false;
    }
    rate.tokens -= 1;
    return true;
  }
}
