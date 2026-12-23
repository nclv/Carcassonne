import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { isAccessKey } from "../src/access-key.js";

describe("isAccessKey", () => {
  it("accepts only the access key itself", async () => {
    assert.equal(await isAccessKey("secret-access-key", "secret-access-key"), true);
    assert.equal(await isAccessKey("secret-access-kex", "secret-access-key"), false);
    assert.equal(await isAccessKey("secret-access-ke", "secret-access-key"), false);
    assert.equal(await isAccessKey("secret-access-key!", "secret-access-key"), false);
    assert.equal(await isAccessKey("", "secret-access-key"), false);
  });

  it("refuses anything that is not a string", async () => {
    assert.equal(await isAccessKey(undefined, "secret-access-key"), false);
    assert.equal(await isAccessKey(null, null), false);
    assert.equal(await isAccessKey("a", undefined), false);
  });
});
