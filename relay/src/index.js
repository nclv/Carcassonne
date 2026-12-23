import { DurableObject } from "cloudflare:workers";
import { isAccessKey } from "./access-key.js";
import { RoomCore } from "./room-core.js";
import { createHostToken, createRoomId, verifyHostToken, verifyRoomId } from "./room-id.js";

export { Directory } from "./directory.js";

const OPEN = 1;
const ROOM_PATH = /^\/ws\/([A-Za-z0-9_-]{64})$/;
const RESOLVE_PATH = /^\/resolve\/([a-z-]{5,40})$/;
const BEARER = /^Bearer ([\x21-\x7e]{1,200})$/;
const MAX_BODY = 1024;

function reply(body, status = 200) {
  return new Response(body, { status, headers: { "content-type": "text/plain; charset=utf-8", "cache-control": "no-store" } });
}

function bearerOf(request) {
  const match = BEARER.exec(request.headers.get("Authorization") ?? "");
  return match ? match[1] : null;
}

// The limits are per client address and per Cloudflare location, and only approximate: they keep a script from making rooms
// or guessing codes quickly, a game needs a handful of calls.
async function allowed(limiter, request) {
  if (!limiter) {
    return true;
  }
  const { success } = await limiter.limit({ key: request.headers.get("CF-Connecting-IP") ?? "unknown" });
  return success;
}

// Anybody who knows the relay can make a room: the relay answers with a new room id and the token of its host. A relay that
// is set up with an access key makes rooms only for those who show it.
async function createRoom(request, env) {
  if (!env.RELAY_SECRET) {
    return reply("The relay is not set up", 500);
  }
  if (!(await allowed(env.ROOM_LIMIT, request))) {
    return reply("Too many requests", 429);
  }
  if (env.ACCESS_KEY) {
    const supplied = bearerOf(request);
    if (supplied === null || !(await isAccessKey(supplied, env.ACCESS_KEY))) {
      return reply("An access key is needed", 401);
    }
  }
  const roomId = await createRoomId(env.RELAY_SECRET);
  return reply(`${roomId}\n${await createHostToken(roomId, env.RELAY_SECRET)}\n`);
}

// The host of a room registers the short codes of its invitations: the first line is the room id, then one code per line.
async function registerCodes(request, env) {
  const raw = await request.text();
  const lines = raw.length > MAX_BODY ? [] : raw.trim().split("\n");
  const token = bearerOf(request);
  if (lines.length < 2 || !(await verifyRoomId(lines[0], env.RELAY_SECRET)) || !(await verifyHostToken(token, lines[0], env.RELAY_SECRET))) {
    return reply("Not found", 404);
  }
  const result = await env.DIRECTORY.getByName("main").register(lines[0], lines.slice(1));
  return result.ok ? reply("ok") : reply(result.reason, result.reason === "taken" ? 409 : 400);
}

async function resolveCode(request, env, code) {
  if (!(await allowed(env.LOOKUP_LIMIT, request))) {
    return reply("Too many requests", 429);
  }
  const roomId = await env.DIRECTORY.getByName("main").resolve(code);
  return roomId === null ? reply("Not found", 404) : reply(roomId);
}

// The Worker: only valid room ids reach a Durable Object, everything else is refused here, where it costs nothing.
// The host shows the token of its room in the Authorization header (never in the URL, which gets logged); a guest shows
// nothing.
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "POST" && url.pathname === "/rooms") {
      return createRoom(request, env);
    }
    if (request.method === "POST" && url.pathname === "/codes") {
      return registerCodes(request, env);
    }
    const lookup = RESOLVE_PATH.exec(url.pathname);
    if (request.method === "GET" && lookup) {
      return resolveCode(request, env, lookup[1]);
    }
    const match = ROOM_PATH.exec(url.pathname);
    if (request.method !== "GET" || !match) {
      return new Response("Not found", { status: 404 });
    }
    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("Expected a WebSocket", { status: 426 });
    }
    if (!(await verifyRoomId(match[1], env.RELAY_SECRET))) {
      return new Response("Not found", { status: 404 }); // the same answer as for any other path
    }
    const headers = new Headers(request.headers);
    const authorization = headers.get("Authorization");
    headers.delete("Authorization");
    headers.set("X-Role", "guest");
    if (authorization !== null) {
      const token = BEARER.exec(authorization);
      if (!token || !(await verifyHostToken(token[1], match[1], env.RELAY_SECRET))) {
        return new Response("Not found", { status: 404 });
      }
      headers.set("X-Role", "host");
    }
    return env.ROOM.getByName(match[1]).fetch(new Request(request, { headers }));
  },
};

// The Durable Object of one room. It lets the rules in room-core.js decide and keeps the state of every connection in the
// WebSocket attachment, so the room can hibernate while the connections stay open.
export class Room extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.core = new RoomCore();
  }

  async fetch(request) {
    const sockets = this.sockets();
    const admission = this.core.admit(request.headers.get("X-Role"), sockets);
    if (admission.refusal) {
      return new Response(admission.refusal.reason, { status: admission.refusal.status });
    }
    const { 0: client, 1: server } = new WebSocketPair();
    this.ctx.acceptWebSocket(server);
    const socket = view(server);
    socket.state = admission.state;
    this.core.joined(socket, sockets);
    save(socket);
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws, message) {
    const sockets = this.sockets();
    const socket = sockets.find((it) => it.ws === ws);
    this.core.message(socket, message, sockets);
    save(socket);
  }

  async webSocketClose(ws, code) {
    this.ended(ws);
    try {
      ws.close(code >= 1000 && code < 5000 && ![1004, 1005, 1006, 1015].includes(code) ? code : 1000);
    } catch {
      // already closed
    }
  }

  async webSocketError(ws) {
    this.ended(ws);
  }

  ended(ws) {
    const sockets = this.sockets();
    const socket = sockets.find((it) => it.ws === ws);
    if (socket) {
      socket.open = false;
      this.core.close(socket, sockets);
    }
  }

  sockets() {
    return this.ctx.getWebSockets().map(view);
  }
}

// What room-core.js sees of a WebSocket: the role and the message budget come from the attachment.
function view(ws) {
  const saved = ws.deserializeAttachment() ?? {};
  return {
    ws,
    state: saved.state,
    rate: saved.rate,
    open: ws.readyState === OPEN,
    send: (text) => ws.send(text),
    close: (code, reason) => ws.close(code, reason),
  };
}

function save(socket) {
  socket.ws.serializeAttachment({ state: socket.state, rate: socket.rate });
}
