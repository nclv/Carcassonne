import assert from "node:assert/strict";
import { beforeEach, describe, it } from "node:test";
import { BURST, GUEST, HOST, MAX_FRAME, MAX_GUESTS, PER_SECOND, RoomCore } from "../src/room-core.js";

class FakeSocket {
  open = true;
  sent = [];
  closedWith = null;

  send(text) {
    this.sent.push(text);
  }

  close(code, reason) {
    this.open = false;
    this.closedWith = { code, reason };
  }
}

describe("RoomCore", () => {
  let now;
  let core;
  let sockets;

  // what the Durable Object does for a new connection
  const join = (role) => {
    const admission = core.admit(role, sockets);
    if (admission.refusal) {
      return admission;
    }
    const socket = new FakeSocket();
    socket.state = admission.state;
    core.joined(socket, sockets);
    sockets.push(socket);
    return socket;
  };
  const say = (socket, text) => core.message(socket, text, sockets);
  const hostSocket = () => join(HOST);
  const guestSocket = () => join(GUEST);
  // a connection that is in the room but has no known role, to test the message checks alone
  const bareSocket = () => {
    const socket = new FakeSocket();
    sockets.push(socket);
    return socket;
  };

  beforeEach(() => {
    now = 1_000_000;
    sockets = [];
    core = new RoomCore({ now: () => now });
  });

  it("admits the host", () => {
    const host = hostSocket();
    assert.deepEqual(host.state, { role: HOST });
    assert.equal(host.open, true);
  });

  it("allows only one host", () => {
    hostSocket();
    assert.deepEqual(join(HOST).refusal, { status: 409, reason: "taken" });
  });

  it("refuses a role it does not know", () => {
    for (const role of [null, undefined, "", "Host", "admin", "host guest"]) {
      assert.equal(core.admit(role, sockets).refusal?.status, 400, String(role));
    }
  });

  it("refuses a guest while there is no host", () => {
    assert.deepEqual(join(GUEST).refusal, { status: 404, reason: "no-host" });
  });

  it("numbers the guests and tells the host", () => {
    const host = hostSocket();
    const first = guestSocket();
    const second = guestSocket();
    assert.equal(first.state.id, 1);
    assert.equal(second.state.id, 2);
    assert.deepEqual(host.sent, ["+ 1", "+ 2"]);
  });

  it("refuses more guests than seats", () => {
    hostSocket();
    for (let i = 0; i < MAX_GUESTS; i++) {
      guestSocket();
    }
    assert.deepEqual(join(GUEST).refusal, { status: 503, reason: "full" });
  });

  it("forwards lines from a guest to the host with the id of the guest", () => {
    const host = hostSocket();
    const guest = guestSocket();
    say(guest, "hello 1 token");
    assert.deepEqual(host.sent, ["+ 1", "c 1 hello 1 token"]);
  });

  it("forwards lines from the host to the guest it names, and only to that one", () => {
    const host = hostSocket();
    const first = guestSocket();
    const second = guestSocket();
    say(host, "c 2 welcome 1");
    assert.deepEqual(first.sent, []);
    assert.deepEqual(second.sent, ["welcome 1"]);
  });

  it("ignores lines for a guest that is not there", () => {
    const host = hostSocket();
    say(host, "c 3 hello");
    assert.equal(host.open, true);
  });

  it("closes a guest when the host says so", () => {
    const host = hostSocket();
    const guest = guestSocket();
    say(host, "x 1");
    assert.equal(guest.open, false);
    assert.equal(host.open, true);
  });

  it("closes a host that sends something the relay does not know", () => {
    for (const text of ["hello", "c 0 x", "c 10 x", "c 1", "x", "x 1 2", "c  1 x"]) {
      sockets = [];
      const host = hostSocket();
      say(host, text);
      assert.equal(host.open, false, text);
    }
  });

  it("tells the host when a guest leaves and reuses the free id", () => {
    const host = hostSocket();
    const first = guestSocket();
    guestSocket();
    first.open = false;
    core.close(first, sockets);
    assert.deepEqual(host.sent.slice(-1), ["- 1"]);
    const third = guestSocket();
    assert.equal(third.state.id, 1);
    assert.deepEqual(host.sent.slice(-1), ["+ 1"]);
  });

  it("ends the room when the host leaves", () => {
    const host = hostSocket();
    const guest = guestSocket();
    const stranger = bareSocket();
    host.open = false;
    core.close(host, sockets);
    assert.equal(guest.open, false);
    assert.equal(stranger.open, false);
    assert.equal(guest.closedWith.code, 1001);
  });

  it("does not forward from a guest after the host is gone", () => {
    const host = hostSocket();
    const guest = guestSocket();
    host.open = false;
    say(guest, "late");
    assert.equal(guest.open, false);
  });

  it("closes connections that send something other than short printable text", () => {
    const cases = [
      [Buffer.from("binary"), 1003],
      ["x".repeat(MAX_FRAME + 1), 1009],
      ["", 1008],
      ["line\nbreak", 1008],
      ["tab\t", 1008],
      ["caf\u00e9", 1008],
      ["nul\u0000", 1008],
    ];
    for (const [data, code] of cases) {
      const socket = hostSocket();
      say(socket, data);
      assert.equal(socket.open, false, String(data).slice(0, 20));
      assert.equal(socket.closedWith.code, code);
      sockets = [];
    }
  });

  it("accepts the longest message", () => {
    const host = hostSocket();
    const guest = guestSocket();
    say(guest, "x".repeat(MAX_FRAME - 4));
    assert.equal(guest.open, true);
    assert.equal(host.sent.at(-1).length, MAX_FRAME - 4 + 4);
  });

  it("closes a connection that sends too much and lets it send again later", () => {
    const host = hostSocket();
    const guest = guestSocket();
    for (let i = 0; i < BURST; i++) {
      say(guest, "skip");
    }
    assert.equal(guest.open, true);
    say(guest, "skip");
    assert.equal(guest.open, false);
    assert.equal(guest.closedWith.reason, "Too many messages.");
    assert.equal(host.open, true);

    const other = guestSocket();
    for (let i = 0; i < BURST; i++) {
      say(other, "skip");
    }
    now += 2_000;
    for (let i = 0; i < PER_SECOND; i++) {
      say(other, "skip");
    }
    assert.equal(other.open, true, "after two seconds the budget has grown again");
  });

  it("closes a connection without a role", () => {
    const socket = bareSocket();
    say(socket, "hello");
    assert.equal(socket.open, false);
  });
});
