import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { createHostToken, createRoomId, fromBase64Url, toBase64Url, verifyHostToken, verifyRoomId } from "../src/room-id.js";

const KEY = "secret-access-key";

describe("host tokens", () => {
  it("belong to one room and one secret", async () => {
    const id = await createRoomId(KEY);
    const other = await createRoomId(KEY);
    const token = await createHostToken(id, KEY);
    assert.match(token, /^[A-Za-z0-9_-]{43}$/);
    assert.equal(await verifyHostToken(token, id, KEY), true);
    assert.equal(await verifyHostToken(token, other, KEY), false, "another room");
    assert.equal(await verifyHostToken(token, id, KEY + "x"), false, "another secret");
  });

  it("are refused when they are changed or do not have the right shape", async () => {
    const id = await createRoomId(KEY);
    const token = await createHostToken(id, KEY);
    for (let i = 0; i < token.length; i += 6) {
      const changed = token.slice(0, i) + (token[i] === "A" ? "B" : "A") + token.slice(i + 1);
      assert.equal(await verifyHostToken(changed, id, KEY), false, `position ${i}`);
    }
    for (const bad of [undefined, null, 42, "", token + "A", token.slice(1), id, ` ${token.slice(1)}`]) {
      assert.equal(await verifyHostToken(bad, id, KEY), false, String(bad));
    }
    assert.equal(await verifyHostToken(token, "short", KEY), false);
  });

  it("are not the room id, which guests know", async () => {
    const id = await createRoomId(KEY);
    assert.notEqual(await createHostToken(id, KEY), id.slice(0, 43));
  });
});

describe("room ids", () => {
  it("are valid for the access key they were made with", async () => {
    const id = await createRoomId(KEY);
    assert.match(id, /^[A-Za-z0-9_-]{64}$/);
    assert.equal(await verifyRoomId(id, KEY), true);
  });

  it("are different every time", async () => {
    const ids = new Set(await Promise.all(Array.from({ length: 50 }, () => createRoomId(KEY))));
    assert.equal(ids.size, 50);
  });

  it("are not valid for another access key", async () => {
    assert.equal(await verifyRoomId(await createRoomId(KEY), KEY + "x"), false);
  });

  it("are not valid after any character changed", async () => {
    const id = await createRoomId(KEY);
    for (let i = 0; i < id.length; i += 7) {
      const changed = id.slice(0, i) + (id[i] === "A" ? "B" : "A") + id.slice(i + 1);
      assert.equal(await verifyRoomId(changed, KEY), false, `position ${i}`);
    }
  });

  it("are refused when they do not have the right shape", async () => {
    const id = await createRoomId(KEY);
    for (const bad of [undefined, null, 42, "", "short", id + "A", id.slice(1), id.replace(/./, "="), id.replace(/./, "+"), ` ${id.slice(1)}`]) {
      assert.equal(await verifyRoomId(bad, KEY), false, String(bad));
    }
  });

  it("make base64url that round trips", () => {
    const bytes = Uint8Array.from({ length: 48 }, (_, i) => (i * 37) % 256);
    assert.deepEqual(fromBase64Url(toBase64Url(bytes)), bytes);
    assert.doesNotMatch(toBase64Url(Uint8Array.from([251, 255, 254])), /[+/=]/);
  });

  it("are the HMAC-SHA256 of 'room:' and the nonce, which a Java client can compute too", async () => {
    const nonce = Uint8Array.from({ length: 16 }, (_, i) => i);
    const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(KEY), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    const tag = new Uint8Array(await crypto.subtle.sign("HMAC", key, new Uint8Array([...new TextEncoder().encode("room:"), ...nonce])));
    const id = toBase64Url([...nonce, ...tag]);
    assert.equal(await verifyRoomId(id, KEY), true);
    assert.equal(id.length, 64);
    assert.equal(id, "AAECAwQFBgcICQoLDA0OD5_yGMhUbn69aHIT5fIu8ZaYSxKU0hR2adkgQu82Fq-l", "the same vector as RoomIdTest.java");
  });
});
