// Compares a supplied access key with the real one without leaking where they differ or how long the real one is:
// HMAC verification is constant-time in the platform, and a fresh random key makes the compared values unguessable.

const encoder = new TextEncoder();

export async function isAccessKey(supplied, accessKey) {
  if (typeof supplied !== "string" || typeof accessKey !== "string") {
    return false;
  }
  const key = await crypto.subtle.generateKey({ name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
  const expected = await crypto.subtle.sign("HMAC", key, encoder.encode(accessKey));
  return crypto.subtle.verify("HMAC", key, expected, encoder.encode(supplied));
}
