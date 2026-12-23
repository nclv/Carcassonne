import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { CODE_LIFETIME_MS, CODE_PATTERN, CodeBook, MAX_CODES_PER_ROOM } from "../src/codes.js";

const ROOM = "A".repeat(64);
const OTHER_ROOM = "B".repeat(64);

// the part of a Durable Object storage that the code book uses
function memoryStore() {
  const map = new Map();
  return {
    get: async (key) => map.get(key),
    put: async (key, value) => void map.set(key, value),
    delete: async (key) => void map.delete(key),
    list: async ({ prefix }) => new Map([...map].filter(([key]) => key.startsWith(prefix))),
    size: () => map.size,
  };
}

describe("code shape", () => {
  it("is three lowercase words with hyphens", () => {
    for (const good of ["amber-fox-river", "abc-def-ghi", "abcdefghi-abcdefghi-abcdefghi"]) {
      assert.match(good, CODE_PATTERN);
    }
    for (const bad of ["", "amber-fox", "amber-fox-river-x", "Amber-fox-river", "am-fox-river", "amber-fox-riverbanks", "amber fox river", "amber-fox-riv3r", "amber--river", "../x"]) {
      assert.doesNotMatch(bad, CODE_PATTERN, bad);
    }
  });
});

describe("CodeBook", () => {
  it("leads a code to the room it was registered for", async () => {
    const book = new CodeBook(memoryStore());
    assert.deepEqual(await book.register(ROOM, ["amber-fox-river", "plum-owl-lake"]), { ok: true });
    assert.equal(await book.resolve("amber-fox-river"), ROOM);
    assert.equal(await book.resolve("plum-owl-lake"), ROOM);
    assert.equal(await book.resolve("plum-owl-pond"), null);
  });

  it("does not let a room take a code that another room uses, but lets a room register its own again", async () => {
    const book = new CodeBook(memoryStore());
    await book.register(ROOM, ["amber-fox-river"]);
    assert.deepEqual(await book.register(OTHER_ROOM, ["amber-fox-river"]), { ok: false, reason: "taken" });
    assert.deepEqual(await book.register(OTHER_ROOM, ["plum-owl-lake", "amber-fox-river"]), { ok: false, reason: "taken" });
    assert.equal(await book.resolve("plum-owl-lake"), null, "a refused registration registers nothing");
    assert.deepEqual(await book.register(ROOM, ["amber-fox-river"]), { ok: true });
  });

  it("refuses codes and rooms that do not have the right shape", async () => {
    const book = new CodeBook(memoryStore());
    for (const codes of [[], ["amber-fox"], ["amber-fox-river", "amber-fox-river"], "amber-fox-river", [42], new Array(MAX_CODES_PER_ROOM + 1).fill(0).map((_, i) => `aaa-bbb-${"c".repeat(3)}${String.fromCharCode(97 + i)}`)]) {
      assert.deepEqual(await book.register(ROOM, codes), { ok: false, reason: "invalid" }, JSON.stringify(codes));
    }
    assert.deepEqual(await book.register("short", ["amber-fox-river"]), { ok: false, reason: "invalid" });
    assert.equal(await book.resolve(undefined), null);
    assert.equal(await book.resolve("../etc"), null);
  });

  it("forgets codes after their lifetime, and a taken code can be used again then", async () => {
    let now = 1_000;
    const store = memoryStore();
    const book = new CodeBook(store, () => now);
    await book.register(ROOM, ["amber-fox-river"]);
    now += CODE_LIFETIME_MS - 1;
    assert.equal(await book.resolve("amber-fox-river"), ROOM);
    now += 1;
    assert.equal(await book.resolve("amber-fox-river"), null);
    assert.deepEqual(await book.register(OTHER_ROOM, ["amber-fox-river"]), { ok: true });
    assert.equal(await book.sweep(), 1);
    now += CODE_LIFETIME_MS;
    assert.equal(await book.sweep(), 0);
    assert.equal(store.size(), 0);
  });
});
