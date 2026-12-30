# Kanglei CallGuard — Cloud Voice Relay Backend

Node.js (TypeScript) server bridging **Twilio Voice Media Streams** (8 kHz mu-law) directly to the **Gemini Live API** (16 kHz / 24 kHz PCM) for crystal-clear two-way AI call screening and reliable transcript sync with the Kanglei CallGuard Android app.

## Endpoints
- `GET /healthz` — Unauthenticated container liveness probe for Cloud Run / Render.
- `GET /health` — Bearer-token protected health check (`{ "ok": true }`).
- `POST /twilio/incoming` — Twilio Voice webhook returning `<Connect><Stream url="wss://<host>/media-stream" /></Connect>`. Validates `X-Twilio-Signature` by default.
- `WSS /media-stream` — Bidirectional Twilio ↔ Gemini Live API audio bridge with live transcript capture, barge-in handling, and automatic caller-language detection.
- `GET /api/calls` — Bearer-token protected call history & transcript sync matching Kanglei CallGuard's `CloudRelayClient`.
- `POST /api/calls/:callSid/decision` — Bearer-token protected endpoint accepting `{ "decision": "CONNECT" | "BLOCK" }`:
  - `CONNECT` redirects the live Twilio call via `<Dial>` to `OWNER_PHONE_NUMBER`.
  - `BLOCK` speaks a polite callback message, hangs up, and sets `outcome: "BLOCKED"`.

## Required Environment Variables (Set Only in Cloud Hosting)
Never commit credentials to source control. Configure these in **Google Cloud Run**, **Render**, or your local `.env` (copied from `.env.example`):

| Variable | Description |
| --- | --- |
| `TWILIO_ACCOUNT_SID` | Twilio Account SID |
| `TWILIO_AUTH_TOKEN` | Twilio Auth Token (rotate if ever exposed) |
| `GEMINI_API_KEY` | Gemini API Key with Gemini Live access (rotate if ever exposed) |
| `RELAY_AUTH_TOKEN` | Secret Bearer token matching the Android app |
| `OWNER_PHONE_NUMBER` | Your real mobile number in **E.164 format** (e.g., `+91XXXXXXXXXX`, 10 digits after `+91`) |
| `OWNER_NAME` | Name spoken in the opening greeting (default `Owner`) |
| `DEFAULT_GREETING_LANGUAGE` | `MANIPURI` (default), `HINDI`, or `ENGLISH` |
| `GEMINI_LIVE_MODEL` | Optional override (default `models/gemini-live-1`) |
| `GEMINI_LIVE_VOICE` | Optional prebuilt Gemini Live voice (default `Aoede`) |
| `GEMINI_EXTRACT_MODEL` | Optional extraction model (default `gemini-2.5-flash`) |
| `PUBLIC_BASE_URL` | Optional public `https://...` URL (helps Twilio signature validation behind proxies) |
| `TWILIO_VALIDATE_SIGNATURE` | `true` (default, recommended) or `false` for local testing |

## Deploy to Render
1. Push the `relay-server/` folder (or repo) to GitHub.
2. Create a **New Web Service** (or Blueprint using `render.yaml`) pointing to `relay-server/`.
3. Fill in all `sync: false` environment variables in Render's dashboard.
4. Copy the live `https://...onrender.com` URL.

## Deploy to Google Cloud Run
```bash
cd relay-server
gcloud run deploy kanglei-callguard-relay \
  --source . \
  --region asia-south1 \
  --allow-unauthenticated \
  --set-env-vars "DEFAULT_GREETING_LANGUAGE=MANIPURI,OWNER_NAME=Owner" \
  --set-secrets "TWILIO_ACCOUNT_SID=...,TWILIO_AUTH_TOKEN=...,GEMINI_API_KEY=...,RELAY_AUTH_TOKEN=...,OWNER_PHONE_NUMBER=..."
```
*(In Twilio Console → Phone Numbers → your number → Voice Configuration → **A call comes in**, set Webhook URL to `https://<your-server>/twilio/incoming` with HTTP `POST`.)*

## Connect the Kanglei CallGuard Android App
Open **Settings → Cloud Voice Relay (HD Two-Way AI)**:
1. **Relay Base URL (HTTPS):** `https://<your-deployed-server-host>`
2. **Cloud Forwarding Number (Twilio / SIP):** Your Twilio voice number in E.164 format (e.g. `+1...`)
3. **Bearer Auth Token:** Same value as `RELAY_AUTH_TOKEN` on the server
4. Tap **Save**, then **Test** to verify `Connected (HTTP 200)`.
5. Tap a **Carrier Call Forwarding** GSM code (e.g., **When Unanswered `**61*`**) to activate forwarding in your phone's built-in dialer.
