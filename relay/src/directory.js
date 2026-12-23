import { DurableObject } from "cloudflare:workers";
import { CODE_LIFETIME_MS, CodeBook } from "./codes.js";

// The directory of the short codes: one Durable Object for the whole relay. Joining is rare (a few lookups per game), so one
// object is enough, and it keeps the codes unique. Codes are forgotten after their lifetime.
export class Directory extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.book = new CodeBook(ctx.storage);
  }

  async register(roomId, codes) {
    const result = await this.book.register(roomId, codes);
    if (result.ok && (await this.ctx.storage.getAlarm()) === null) {
      await this.ctx.storage.setAlarm(Date.now() + CODE_LIFETIME_MS);
    }
    return result;
  }

  async resolve(code) {
    return this.book.resolve(code);
  }

  async alarm() {
    if ((await this.book.sweep()) > 0) {
      await this.ctx.storage.setAlarm(Date.now() + CODE_LIFETIME_MS);
    }
  }
}
