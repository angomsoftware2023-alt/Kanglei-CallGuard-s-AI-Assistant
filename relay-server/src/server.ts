import http from "node:http";
import path from "node:path";
import { pathToFileURL } from "node:url";
import express from "express";
import twilio from "twilio";
import { WebSocketServer } from "ws";
import { requireBearerAuth, resolvePublicHost, verifyTwilioWebhook } from "./auth.js";
import { buildCallbackReply, getMissingEnvWarnings, loadConfig, type RelayConfig } from "./config.js";
import { attachTwilioGeminiBridge } from "./geminiBridge.js";
import { CallStore } from "./store.js";
import {
  buildBlockCallbackTwiml,
  buildConnectOwnerTwiml,
  buildMediaStreamTwiml,
} from "./twiml.js";

const CALL_SID_PATTERN = /^[A-Za-z0-9_-]{2,80}$/;

export function createRelayServer(config: RelayConfig = loadConfig(), store: CallStore = new CallStore()) {
  const app = express();
  app.set("trust proxy", true);
  app.disable("x-powered-by");
  app.use(express.json({ limit: "256kb" }));
  app.use(express.urlencoded({ extended: false, limit: "64kb" }));

  const authGuard = requireBearerAuth(config);

  // Unauthenticated container liveness probe for Google Cloud Run / Render
  app.get("/healthz", (_req, res) => {
    res.json({ ok: true });
  });

  // Bearer-protected health check matching Kanglei CallGuard Android app
  app.get("/health", authGuard, (_req, res) => {
    res.json({ ok: true });
  });

  // Twilio Voice webhook: answer incoming forwarded calls with bidirectional Media Stream TwiML
  app.post("/twilio/incoming", (req, res) => {
    if (!verifyTwilioWebhook(req, config)) {
      res.status(403).type("text/plain").send("Invalid Twilio signature");
      return;
    }

    const body = (req.body ?? {}) as Record<string, unknown>;
    const callSid = typeof body.CallSid === "string" && body.CallSid.trim()
      ? body.CallSid.trim()
      : `call_${Date.now()}`;
    const from = typeof body.From === "string" && body.From.trim()
      ? body.From.trim()
      : "Unknown Caller";

    store.getOrCreate(callSid, from);

    const host = resolvePublicHost(req, config);
    const wssUrl = `wss://${host}/media-stream`;
    const twiml = buildMediaStreamTwiml({ wssUrl, callSid, from });

    res.status(200).type("text/xml").send(twiml);
  });

  // Bearer-protected call history & live transcript feed matching CloudRelayClient.kt
  app.get("/api/calls", authGuard, (_req, res) => {
    res.json({ calls: store.listRecent() });
  });

  // Bearer-protected Connect / Block decision endpoint
  app.post("/api/calls/:callSid/decision", authGuard, async (req, res) => {
    const rawSid = req.params.callSid;
    const callSid = typeof rawSid === "string" ? rawSid.trim() : "";
    if (!CALL_SID_PATTERN.test(callSid)) {
      res.status(400).json({ error: "Invalid callSid format." });
      return;
    }

    const rawDecision = (req.body as { decision?: unknown } | undefined)?.decision;
    const decision = typeof rawDecision === "string" ? rawDecision.trim().toUpperCase() : "";
    if (decision !== "CONNECT" && decision !== "BLOCK") {
      res.status(400).json({ error: 'decision must be "CONNECT" or "BLOCK".' });
      return;
    }

    if (!config.twilioAccountSid || !config.twilioAuthToken) {
      res.status(503).json({ error: "Twilio credentials are not configured on the server." });
      return;
    }

    if (decision === "CONNECT" && !config.ownerPhoneNumber) {
      res.status(503).json({ error: "OWNER_PHONE_NUMBER is not configured on the server." });
      return;
    }

    const twiml =
      decision === "CONNECT"
        ? buildConnectOwnerTwiml(config.ownerPhoneNumber)
        : (() => {
            const reply = buildCallbackReply(config.defaultGreetingLanguage);
            return buildBlockCallbackTwiml(reply.text, reply.voiceLang);
          })();

    try {
      const twilioClient = twilio(config.twilioAccountSid, config.twilioAuthToken);
      await twilioClient.calls(callSid).update({ twiml });

      if (decision === "BLOCK") {
        const reply = buildCallbackReply(config.defaultGreetingLanguage);
        store.appendTranscript(callSid, "assistant", reply.text);
        store.markOutcome(callSid, "BLOCKED");
      } else {
        store.markOutcome(callSid, "CONNECTED");
      }

      res.json({ ok: true, callSid, decision });
    } catch (err) {
      const message = err instanceof Error ? err.message : "Twilio call update failed";
      console.error(`[decision] Failed to update call ${callSid}:`, message);
      res.status(502).json({ error: "Failed to redirect active Twilio call.", detail: message });
    }
  });

  const server = http.createServer(app);
  const wss = new WebSocketServer({ server, path: "/media-stream" });

  wss.on("connection", (ws) => {
    attachTwilioGeminiBridge(ws, config, store);
  });

  return { app, server, wss, store };
}

const isDirectRun =
  process.argv[1] !== undefined &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;

if (isDirectRun) {
  const config = loadConfig();
  const missing = getMissingEnvWarnings(config);
  if (missing.length > 0) {
    console.warn(`[startup] Missing environment variables: ${missing.join(", ")}`);
  }

  const { server } = createRelayServer(config);
  server.listen(config.port, "0.0.0.0", () => {
    console.log(`[startup] Kanglei CallGuard relay listening on port ${config.port}`);
  });
}
