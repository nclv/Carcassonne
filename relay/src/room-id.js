// Room ids: 16 random bytes (the nonce) followed by the 32 bytes of HMAC-SHA256("room:" + nonce) with the secret of the
// relay, written as 64 characters of base64url. Only the relay can make a valid room id, so the Worker can refuse
// everybody else before it wakes a Durable Object, which costs money and can be abused. The token of the host of a room is
// the HMAC of "host:" and the room id, 43 characters, and the relay gives it to whoever created the room.

const NONCE_BYTES = 16;
const TAG_BYTES = 32;
const ID_PATTERN = /^[A-Za-z0-9_-]{64}$/;
const TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/;
const encoder = new TextEncoder();

export function toBase64Url(bytes) {
  let binary = "";
  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
}

export function fromBase64Url(text) {
  const padded = text.replaceAll("-", "+").replaceAll("_", "/") + "=".repeat((4 - (text.length % 4)) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, (character) => character.charCodeAt(0));
}

async function hmacKey(secret, usage) {
  return crypto.subtle.importKey("raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, [usage]);
}

function message(nonce) {
  return new Uint8Array([...encoder.encode("room:"), ...nonce]);
}

/** Makes a new room id, which only the holder of the secret can do. */
export async function createRoomId(secret) {
  const nonce = crypto.getRandomValues(new Uint8Array(NONCE_BYTES));
  const tag = new Uint8Array(await crypto.subtle.sign("HMAC", await hmacKey(secret, "sign"), message(nonce)));
  return toBase64Url([...nonce, ...tag]);
}

/** Checks that a room id was made with the secret. */
export async function verifyRoomId(roomId, secret) {
  if (typeof roomId !== "string" || !ID_PATTERN.test(roomId)) {
    return false;
  }
  const bytes = fromBase64Url(roomId);
  if (bytes.length !== NONCE_BYTES + TAG_BYTES) {
    return false;
  }
  return crypto.subtle.verify("HMAC", await hmacKey(secret, "verify"), bytes.slice(NONCE_BYTES), message(bytes.slice(0, NONCE_BYTES)));
}

/** Makes the token that lets the creator of a room be its host. */
export async function createHostToken(roomId, secret) {
  return toBase64Url(new Uint8Array(await crypto.subtle.sign("HMAC", await hmacKey(secret, "sign"), encoder.encode(`host:${roomId}`))));
}

/** Checks, without leaking where it differs, that a token is the host token of a room. */
export async function verifyHostToken(token, roomId, secret) {
  if (typeof token !== "string" || !TOKEN_PATTERN.test(token) || typeof roomId !== "string" || !ID_PATTERN.test(roomId)) {
    return false;
  }
  return crypto.subtle.verify("HMAC", await hmacKey(secret, "verify"), fromBase64Url(token), encoder.encode(`host:${roomId}`));
}
