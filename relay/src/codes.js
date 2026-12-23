// The short codes of the invitations: three lowercase words with hyphens, for example "amber-fox-river". A code only lets a
// player find the room, it is not a secret that protects anything: the host still has to approve the player. The host makes
// the codes (the relay does not know the word list) and the relay only checks the shape and that nobody else uses a code.

export const CODE_PATTERN = /^[a-z]{3,9}-[a-z]{3,9}-[a-z]{3,9}$/;
// Players join before the game starts, so a code only has to outlast the time the host waits for them.
export const CODE_LIFETIME_MS = 2 * 60 * 60 * 1000;
export const MAX_CODES_PER_ROOM = 8;
const ROOM_PATTERN = /^[A-Za-z0-9_-]{64}$/;

/**
 * Remembers which room a code leads to. `store` has the async methods get(key), put(key, value), delete(key) and
 * list({ prefix }), which a Durable Object storage has too, so it can be tested with plain Node.
 */
export class CodeBook {
  #store;
  #now;

  constructor(store, now = Date.now) {
    this.#store = store;
    this.#now = now;
  }

  /** Registers codes for a room. Returns `{ ok: true }` or `{ ok: false, reason }`. A room gets only a few codes. */
  async register(roomId, codes) {
    if (!ROOM_PATTERN.test(roomId) || !Array.isArray(codes) || codes.length === 0 || codes.length > MAX_CODES_PER_ROOM) {
      return { ok: false, reason: "invalid" };
    }
    if (new Set(codes).size !== codes.length || !codes.every((code) => typeof code === "string" && CODE_PATTERN.test(code))) {
      return { ok: false, reason: "invalid" };
    }
    for (const code of codes) {
      const existing = await this.#store.get(`c:${code}`);
      if (existing && existing.expires > this.#now() && existing.roomId !== roomId) {
        return { ok: false, reason: "taken" };
      }
    }
    for (const code of codes) {
      await this.#store.put(`c:${code}`, { roomId, expires: this.#now() + CODE_LIFETIME_MS });
    }
    return { ok: true };
  }

  /** Gives the room of a code, or null if the code is unknown or too old. */
  async resolve(code) {
    if (typeof code !== "string" || !CODE_PATTERN.test(code)) {
      return null;
    }
    const entry = await this.#store.get(`c:${code}`);
    return entry && entry.expires > this.#now() ? entry.roomId : null;
  }

  /** Forgets the codes that are too old. Returns how many codes are left. */
  async sweep() {
    const entries = await this.#store.list({ prefix: "c:" });
    let left = 0;
    for (const [key, entry] of entries) {
      if (entry.expires <= this.#now()) {
        await this.#store.delete(key);
      } else {
        left++;
      }
    }
    return left;
  }
}
