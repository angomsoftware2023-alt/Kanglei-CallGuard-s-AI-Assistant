import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  decodeMulawSample,
  encodeMulawSample,
  mulaw8kToPcm16kBase64,
  pcm24kToMulaw8kBase64,
} from "./audio.js";
import { isValidBearerToken } from "./auth.js";
import { loadConfig } from "./config.js";
import { createRelayServer } from "./server.js";
import { CallStore } from "./store.js";
import {
  buildBlockCallbackTwiml,
  buildConnectOwnerTwiml,
  buildMediaStreamTwiml,
  escapeXml,
} from "./twiml.js";

describe("audio codec & resampling", () => {
  it("encodes and decodes mu-law samples accurately", () => {
    for (const sample of [-16000, -4000, -500, 0, 500, 4000, 16000]) {
      const encoded = encodeMulawSample(sample);
      const decoded = decodeMulawSample(encoded);
      const tolerance = Math.max(250, Math.abs(sample) * 0.08);
      assert.ok(
        Math.abs(decoded - sample) <= tolerance,
        `Expected ${decoded} near ${sample} (tol=${tolerance})`
      );
    }
  });

  it("upsamples 8 kHz mu-law to 16 kHz PCM16LE and downsamples 24 kHz PCM16LE to 8 kHz mu-law", () => {
    const sample8k = Buffer.alloc(160, 0xff); // 20 ms of silence at 8 kHz mu-law
    const pcm16k = Buffer.from(mulaw8kToPcm16kBase64(sample8k.toString("base64")), "base64");
    assert.equal(pcm16k.length, 640); // 320 samples * 2 bytes

    const pcm24k = Buffer.alloc(960, 0); // 20 ms at 24 kHz PCM16LE (480 samples)
    const mulaw8k = Buffer.from(pcm24kToMulaw8kBase64(pcm24k.toString("base64")), "base64");
    assert.equal(mulaw8k.length, 160);
  });
});

describe("TwiML escaping and builders", () => {
  it("escapes XML special characters in stream parameters and dial targets", () => {
    assert.equal(escapeXml('<test>&"1"'), "&lt;test&gt;&amp;&quot;1&quot;");
    const streamXml = buildMediaStreamTwiml({
      wssUrl: "wss://relay.example.com/media-stream",
      callSid: 'CA"123',
      from: "+91<9862>",
    });
    assert.ok(streamXml.includes('<Stream url="wss://relay.example.com/media-stream">'));
    assert.ok(streamXml.includes('value="CA&quot;123"'));
    assert.ok(streamXml.includes('value="+91&lt;9862&gt;"'));

    assert.ok(buildConnectOwnerTwiml("+919862044120").includes("<Dial>+919862044120</Dial>"));
    assert.ok(buildBlockCallbackTwiml("Bye & thanks", "en-IN").includes("Bye &amp; thanks"));
  });
});

describe("Bearer auth & REST API contract", () => {
  it("validates Bearer tokens using constant-time comparison", () => {
    assert.equal(isValidBearerToken("Bearer secret-123", "secret-123"), true);
    assert.equal(isValidBearerToken("Bearer wrong-123", "secret-123"), false);
    assert.equal(isValidBearerToken("Basic secret-123", "secret-123"), false);
    assert.equal(isValidBearerToken(undefined, "secret-123"), false);
    assert.equal(isValidBearerToken("Bearer ", ""), false);
  });

  it("enforces Bearer auth on /health, /api/calls, and /api/calls/:callSid/decision", async () => {
    const config = loadConfig({
      RELAY_AUTH_TOKEN: "unit-test-token",
      TWILIO_VALIDATE_SIGNATURE: "false",
      TWILIO_ACCOUNT_SID: "",
      TWILIO_AUTH_TOKEN: "",
      GEMINI_API_KEY: "",
      OWNER_PHONE_NUMBER: "+919862044120",
      DEFAULT_GREETING_LANGUAGE: "MANIPURI",
    });
    const store = new CallStore();
    const record = store.getOrCreate("CA_TEST_1", "+919862044120");
    store.appendTranscript(record.callSid, "assistant", "Khurumjari, how may I help?");
    store.appendTranscript(record.callSid, "caller", "Calling from RIMS Hospital.");

    const { server } = createRelayServer(config, store);
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
    const addr = server.address();
    assert.ok(addr && typeof addr === "object");
    const base = `http://127.0.0.1:${addr.port}`;

    try {
      const unauthHealth = await fetch(`${base}/health`);
      assert.equal(unauthHealth.status, 401);

      const authHealth = await fetch(`${base}/health`, {
        headers: { Authorization: "Bearer unit-test-token" },
      });
      assert.equal(authHealth.status, 200);
      assert.deepEqual(await authHealth.json(), { ok: true });

      const callsRes = await fetch(`${base}/api/calls`, {
        headers: { Authorization: "Bearer unit-test-token" },
      });
      assert.equal(callsRes.status, 200);
      const callsBody = (await callsRes.json()) as { calls: Array<{ callSid: string; transcript: unknown[] }> };
      assert.equal(callsBody.calls.length, 1);
      assert.equal(callsBody.calls[0].callSid, "CA_TEST_1");
      assert.equal(callsBody.calls[0].transcript.length, 2);

      const badDecision = await fetch(`${base}/api/calls/CA_TEST_1/decision`, {
        method: "POST",
        headers: {
          Authorization: "Bearer unit-test-token",
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ decision: "INVALID" }),
      });
      assert.equal(badDecision.status, 400);

      const incomingRes = await fetch(`${base}/twilio/incoming`, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: "CallSid=CA_IN_99&From=%2B919811055231",
      });
      assert.equal(incomingRes.status, 200);
      const twiml = await incomingRes.text();
      assert.ok(twiml.includes("<Connect>"));
      assert.ok(twiml.includes("/media-stream"));
      assert.ok(twiml.includes("CA_IN_99"));
    } finally {
      await new Promise<void>((resolve, reject) =>
        server.close((err) => (err ? reject(err) : resolve()))
      );
    }
  });
});
