# Runeboard GIPHY proxy

The public APK must not contain the GIPHY API key. This Cloudflare Worker keeps the key
on the server and forwards the app's trending and search requests to GIPHY.

The Worker only answers `GET` on `/gifs/trending`, `/gifs/search`, `/stickers/trending`
and `/stickers/search`. It forces `rating=pg`, caps `limit` at 24 and `q` at 50
characters, and rejects browser requests that carry an `Origin` header. The app never
sends the key; only the Worker's URL is in the APK.

## Deploy once (free Cloudflare account)

1. Create a Cloudflare account, then install Wrangler and log in:

   ```
   npm install -g wrangler
   wrangler login
   ```

2. From this `proxy/` folder, store the GIPHY key as an encrypted secret and deploy:

   ```
   wrangler secret put GIPHY_API_KEY
   wrangler deploy
   ```

   Wrangler prints the Worker URL, for example
   `https://runeboard-giphy.<your-subdomain>.workers.dev`.

3. Put that URL in `local.properties` (gitignored) and remove `GIPHY_API_KEY` from it:

   ```
   GIPHY_PROXY_URL=https://runeboard-giphy.<your-subdomain>.workers.dev
   ```

4. For GitHub Actions, add the repository secret `GIPHY_PROXY_URL` with the same URL
   and delete the old `GIPHY_API_KEY` secret. Run a new build.

When `GIPHY_PROXY_URL` is set, the key is not compiled into the APK. The old
`GIPHY_API_KEY` build option stays for local development without a proxy only.

## Test

```
curl "https://runeboard-giphy.<your-subdomain>.workers.dev/gifs/trending?limit=2&rating=pg&lang=tr"
```

A working proxy returns GIPHY JSON with `"status":200`.

## If the key was already in a shared APK

Rotate the key in the GIPHY dashboard, then update the Worker secret with
`wrangler secret put GIPHY_API_KEY` and deploy again.
