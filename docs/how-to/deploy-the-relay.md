# Deploy the relay

How to run your own relay on Cloudflare, or on your own computer for a test. What the relay is and does is in [The relay](../reference/relay.md).

## What you need

- Node.js 22.12 or newer and [pnpm](https://pnpm.io).
- For a deployment, a Cloudflare account. The free plan is enough for a few friends: Durable Objects on it must use SQLite storage, which the configuration does. Check the current limits of the plan on the Cloudflare pages, because they change.

## Install the tooling

```shell
cd relay
pnpm install --frozen-lockfile --ignore-scripts
pnpm run test
```

The second command runs the tests of the relay's rules in Node and needs no account.

## Try it on your computer

1. Create `relay/.dev.vars` (it is git-ignored) with one line, `RELAY_SECRET=` followed by a long random text. One way to make it: `node -e "console.log(require('crypto').randomBytes(32).toString('base64url'))"`.
2. Start the relay: `pnpm exec wrangler dev --local --port 8787`.
3. In the game, use `localhost:8787` as the relay address. The game uses `ws` instead of `wss` for `localhost` only.
4. To run the Java tests against it, set `CARCASSONNE_RELAY_HOST` to `localhost:8787` and run `RelayEndToEndTest` and `RelaySecurityTest`. `LiveWindowsTest` goes through the real windows of two players against the same relay, see [The relay](../reference/relay.md#testing-it).

## Deploy to Cloudflare

1. Log in: `pnpm exec wrangler login`. A browser window asks you to allow Wrangler. If you prefer, create an API token that is limited to editing Workers on one account and give it to Wrangler as `CLOUDFLARE_API_TOKEN` instead.
2. Check the configuration without deploying anything: `pnpm exec wrangler deploy --dry-run`. It lists the bindings it would create (two Durable Objects and two rate limits).
3. Store the secret: `pnpm exec wrangler secret put RELAY_SECRET`. Wrangler asks for the value (type or paste a long random text; it is not shown). Nobody else needs to know it, and the game never asks for it. The Worker does not exist yet, so Wrangler asks whether to create it with that name: answer yes. The configuration requires the secret, so a deploy without it fails.
4. Make sure the account has a `workers.dev` subdomain. A new account has none, and the deploy then stops with `You need a workers.dev subdomain in order to proceed` (code 10063). Open **Workers & Pages** in the Cloudflare dashboard once: that creates the subdomain, and **Your subdomain** on that page can change it.
5. Deploy: `pnpm run deploy`. Wrangler lists the bindings, creates the two Durable Object classes on the first deploy, and prints the address of the relay: `https://carcassonne-relay.<your subdomain>.workers.dev`. Give that address to the players, without `https://` in the game. Wrangler also warns that preview URLs are disabled; that is intended, see [The relay](../reference/relay.md#configuration).
6. Optional: to let only some people host, store a second secret with `pnpm exec wrangler secret put ACCESS_KEY` and give the key to those people. They enter it in the host window. Players never need it.
7. Check it: run `RelayEndToEndTest` and `RelaySecurityTest` against the deployed relay with `CARCASSONNE_RELAY_HOST` set to its address (without `https://`), and `CARCASSONNE_RELAY_KEY` set to the access key if you made one.

To change the secret, run step 3 again. All games that are open stop working, because room ids and host tokens are signed with it.

## If the login fails with a certificate error

Some networks inspect encrypted traffic with their own certificate, and Node does not trust it, so `wrangler login` fails with `SELF_SIGNED_CERT_IN_CHAIN`. Tell Node to use the certificates of the system, for the session in which you run Wrangler:

```powershell
$env:NODE_USE_SYSTEM_CA = '1'
pnpm exec wrangler login
```

On Linux and macOS, `NODE_USE_SYSTEM_CA=1 pnpm exec wrangler login` does the same. If that is not enough, export the certificate of the network as a PEM file and set `NODE_EXTRA_CA_CERTS` to its path. Do not turn off the check with `NODE_TLS_REJECT_UNAUTHORIZED=0`: that removes the protection of every connection of that process. If you ever need to remove the login, `pnpm exec wrangler logout` does.

## After the deploy

- Run `pnpm audit` before each deploy; the install rules in `pnpm-workspace.yaml` are described in [The relay](../reference/relay.md#installing-the-tooling).
- Cloudflare shows the usage of the Worker in its dashboard. A game uses a few requests and one Durable Object. Watch the usage the first days.
- To remove everything, delete the Worker in the dashboard, or run `pnpm exec wrangler delete`.
