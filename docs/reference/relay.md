# The relay

The relay is a Cloudflare Worker with one Durable Object per room, in the `relay` folder of the repository. It forwards short text lines between the host of a game and its players, so that nobody needs an open port. It never sees the game: the lines are encrypted between the host and each player (see [How remote play works and how it is secured](../explanation/multiplayer-security.md)). The formats and limits it enforces are in [Multiplayer protocol](multiplayer-protocol.md). To deploy one, see [Deploy the relay](../how-to/deploy-the-relay.md).

## What it does

| Request | Who | Answer |
|---|---|---|
| `POST /rooms` | The host, once per game | A new room id and the token of its host, on two lines. A relay that has an access key makes rooms only for those who show it |
| `GET /ws/<room id>` (WebSocket) | The host with its token, a guest without | A connection to the room |
| `POST /codes` | The host, with its token | Registers the short invitation codes of its room |
| `GET /resolve/<code>` | A player | The room id of a short code, so a player only needs the code |

Everything else is `404`. The Worker checks the shape of every request and that a room id was made by this relay before it touches a Durable Object, so requests that are not valid cost nothing.

## Files

| File | What it is |
|---|---|
| `src/index.js` | The Worker. Routes the requests above, decides the role of a WebSocket connection from the `Authorization` header, and hands it to the room. Also contains the `Room` Durable Object, which keeps the state of each connection in the WebSocket attachment so that the room can hibernate while connections stay open |
| `src/room-core.js` | The rules of one room, without any Cloudflare API, so that plain Node can test them: who may join, ids of guests, forwarding, message checks, rate limit |
| `src/room-id.js` | Makes and verifies room ids (HMAC-SHA256 of `room:` and 16 random bytes) and host tokens (HMAC-SHA256 of `host:` and the room id), both with the secret of the relay. The vector in `test/room-id.test.js` is the same as in `RoomIdTest.java` |
| `src/codes.js`, `src/directory.js` | The short codes: three lowercase words with hyphens, valid for 2 hours, at most 8 per room, unique. `Directory` is one Durable Object for the whole relay that keeps them |
| `src/access-key.js` | Compares the `Authorization` bearer with the optional access key: HMAC-verifies it under a random key, so the comparison is constant-time for any length and no hand-written comparison exists |
| `test/` | Tests for the rules, the room ids and host tokens, the codes and the key comparison, run with `pnpm run test` (Node's test runner, no dependencies) |
| `wrangler.jsonc` | The configuration, see below |
| `package.json`, `pnpm-workspace.yaml`, `.npmrc`, `pnpm-lock.yaml` | The only dependency is `wrangler` 4.170.0 at an exact version, installed with pnpm, see below |
| `.dev.vars` (not committed) | `RELAY_SECRET=...` for a relay on the local machine |

## Secrets

| Secret | Needed | What it does |
|---|---|---|
| `RELAY_SECRET` | Yes | Signs room ids and host tokens. A deploy without it is refused (Wrangler checks the names in `secrets.required` before it deploys), and `POST /rooms` answers `500` if it is missing anyway. Anyone who holds it can make room ids and host tokens. It never leaves the relay and no player ever sees it |
| `ACCESS_KEY` | No | If it is set, `POST /rooms` needs `Authorization: Bearer <key>`, so only people who know the key can host. Players do not need it |

In a deployed relay a secret is stored with `wrangler secret put`; locally the secrets are in `relay/.dev.vars`, which is git-ignored. Because `secrets.required` is set, Wrangler loads only the declared names from `.dev.vars`, so `ACCESS_KEY` is not read there: the access key mode can only be tried on a deployed relay. Without an access key anybody who knows the address of the relay can make a room, and rooms are the only thing that costs resources: see the limits below.

## Configuration

`wrangler.jsonc` sets:

| Setting | Value | Why |
|---|---|---|
| `compatibility_date` | a fixed date | The runtime behaves the same whatever Cloudflare releases later |
| `workers_dev` | `true` | The relay is reached on its `workers.dev` address |
| `preview_urls` | `false` | Preview and version URLs would be extra public addresses of the same code |
| `upload_source_maps` | `false` | Nothing needs them |
| `secrets.required` | `RELAY_SECRET` | A deploy without the secret fails instead of giving a relay that answers every request with an error |
| `durable_objects`, `exports` | `Room` and `Directory`, SQLite storage | The free plan only has SQLite-backed Durable Objects |
| `ratelimits` | `ROOM_LIMIT` 40 and `LOOKUP_LIMIT` 30 per 60 seconds | Per client address and Cloudflare location, approximate: they keep a script from making rooms or guessing codes quickly. A game needs a handful of calls |
| `observability` | off | Room ids are in the request paths; logs would keep them next to the addresses of the players |

## Installing the tooling

The tooling is installed with pnpm so that nothing runs at install time: the lockfile is committed, exact versions are pinned, and install scripts never run.

```shell
cd relay
pnpm install --frozen-lockfile --ignore-scripts
pnpm run test
```

`pnpm-workspace.yaml` sets:

| Setting | Value | Effect |
|---|---|---|
| `minimumReleaseAge` | 30240 (minutes, 21 days) | Nothing newer than 21 days is installed |
| `trustPolicy` | `no-downgrade` (ignored for versions older than 30 days) | A version with weaker publishing evidence than an earlier one is refused |
| `blockExoticSubdeps` | `true` | Only the direct dependency may come from outside the registry |
| `strictDepBuilds` | `true`, with an empty `allowBuilds` | A dependency with an install script fails the install instead of running it |
| `overrides` | `ws: 8.23.1` | The WebSocket library that Wrangler's local server uses before 8.23.0 can be made to use unbounded memory (GHSA-37g9-w4hg-h9qr) |

`pnpm audit` lists known vulnerabilities in the dependency tree; run it before deploying.

## Limits that the relay enforces

Per connection: messages of 1 to 11,000 printable ASCII characters, a burst of 60 messages and then 30 per second. Per room: one host and four guests. Per relay and client address: the two rate limits above. Everything else is in [Multiplayer protocol](multiplayer-protocol.md#layer-3-the-relay).

The game sends the header `User-Agent: Carcassonne-multiplayer/1` with every request. The Cloudflare documentation says that requests to a `workers.dev` address with some default library agents are refused before the Worker runs (error 1010), and a descriptive agent is its recommendation.

## Testing it

- `pnpm run test` runs the rules in plain Node.
- `RelayEndToEndTest` and `RelaySecurityTest` in the Java tests play against a running relay. They are skipped unless `CARCASSONNE_RELAY_HOST` (for example `localhost:8787`) is set. If the relay has an access key, `CARCASSONNE_RELAY_KEY` must hold it. Together they cover a game through the relay, a game with a short code and the typed words, a guest before the host, a second host, a wrong or forged token, changed room ids and paths, requests that are not an upgrade, the routes for codes, the limit of four guests and the limits on messages.
- `LiveWindowsTest` plays through the real windows of a host and a player against a running relay: invitation, refusal, approval with the three words, chat, folding and resizing the chat, leaving and coming back with the long code. It needs a screen and drives the whole application, so run it alone (`-Dtest=LiveWindowsTest`). It runs when `CARCASSONNE_RELAY_HOST` is set. `CARCASSONNE_SHOT_DIR` saves a PNG of every step, and `CARCASSONNE_SHOT_LANGUAGE` (`en` or `fr`) and `CARCASSONNE_SHOT_SCALE` choose the language and the text size. It restores the relay, name, language and text size settings and the clipboard afterwards.
