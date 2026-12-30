import WebSocket from "ws";
import { mulaw8kToPcm16kBase64, pcm24kToMulaw8kBase64 } from "./audio.js";
import { buildGreetingPrompt, type RelayConfig } from "./config.js";
import { extractCallDetails } from "./extractor.js";
import type { CallStore } from "./store.js";

interface TwilioMediaMessage {
  event: "connected" | "start" | "media" | "stop" | "mark";
  streamSid?: string;
  start?: {
    streamSid?: string;
    callSid?: string;
    customParameters?: Record<string, string>;
  };
  media?: {
    payload?: string;
  };
}

interface GeminiLiveMessage {
  setupComplete?: Record<string, unknown>;
  serverContent?: {
    interrupted?: boolean;
    turnComplete?: boolean;
    inputTranscription?: { text?: string };
    outputTranscription?: { text?: string };
    modelTurn?: {
      parts?: Array<{
        text?: string;
        inlineData?: { mimeType?: string; data?: string };
      }>;
    };
  };
}

function buildSystemInstruction(config: RelayConfig): string {
  const greeting = buildGreetingPrompt(config.defaultGreetingLanguage, config.ownerName);
  return [
    `You are Kanglei CallGuard, ${config.ownerName}'s polite, concise personal phone screening assistant.`,
    `Begin the call immediately by speaking this opening greeting clearly: "${greeting}"`,
    "Automatically detect whatever language the caller responds in (Manipuri/Meiteilon, Hindi, English, or any other language) and reply naturally in that same language.",
    "Your goal is to quickly learn: (1) who is calling, (2) their organization if any, and (3) the reason and urgency of the call.",
    "Keep every response short (1-2 sentences) so the call flows naturally. Once the caller's purpose is clear, thank them and ask them to hold while you alert the owner.",
    "Never pretend to be the owner and never ask for passwords, OTPs, or sensitive financial information.",
  ].join("\n");
}

/**
 * Attaches a bidirectional Twilio Voice Media Stream socket to a Gemini Live API session.
 */
export function attachTwilioGeminiBridge(
  twilioWs: WebSocket,
  config: RelayConfig,
  store: CallStore
): void {
  let streamSid = "";
  let callSid = "";
  let callerPhone = "Unknown Caller";
  let geminiWs: WebSocket | null = null;
  let geminiReady = false;
  let closed = false;
  let extracting = false;
  let pendingExtraction = false;

  const triggerExtraction = async (): Promise<void> => {
    if (!callSid || closed) return;
    if (extracting) {
      pendingExtraction = true;
      return;
    }
    extracting = true;
    try {
      const current = store.get(callSid);
      if (!current) return;
      const extracted = await extractCallDetails(config, callerPhone, current.transcript);
      if (extracted) {
        store.applyExtraction(callSid, extracted);
      }
    } finally {
      extracting = false;
      if (pendingExtraction && !closed) {
        pendingExtraction = false;
        void triggerExtraction();
      }
    }
  };

  const cleanup = (): void => {
    if (closed) return;
    closed = true;
    if (callSid) {
      store.updateDuration(callSid);
      void triggerExtraction();
    }
    if (geminiWs && (geminiWs.readyState === WebSocket.OPEN || geminiWs.readyState === WebSocket.CONNECTING)) {
      geminiWs.close();
    }
    geminiWs = null;
  };

  const openGeminiSession = (): void => {
    if (!config.geminiApiKey) {
      console.error("[bridge] GEMINI_API_KEY is not configured; cannot start Gemini Live session.");
      return;
    }

    const url =
      `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent` +
      `?key=${encodeURIComponent(config.geminiApiKey)}`;

    geminiWs = new WebSocket(url);

    geminiWs.on("open", () => {
      const setupPayload = {
        setup: {
          model: config.geminiLiveModel,
          generation_config: {
            response_modalities: ["AUDIO"],
            speech_config: {
              voice_config: {
                prebuilt_voice_config: {
                  voice_name: config.geminiLiveVoice,
                },
              },
            },
          },
          input_audio_transcription: {},
          output_audio_transcription: {},
          system_instruction: {
            parts: [{ text: buildSystemInstruction(config) }],
          },
        },
      };
      geminiWs?.send(JSON.stringify(setupPayload));
    });

    geminiWs.on("message", (raw) => {
      let message: GeminiLiveMessage;
      try {
        message = JSON.parse(raw.toString()) as GeminiLiveMessage;
      } catch {
        return;
      }

      if (message.setupComplete && !geminiReady) {
        geminiReady = true;
        // Prompt Gemini to speak the greeting immediately upon call pickup
        geminiWs?.send(
          JSON.stringify({
            client_content: {
              turns: [
                {
                  role: "user",
                  parts: [
                    {
                      text: "The incoming call is now connected. Greet the caller immediately and ask who is calling and why.",
                    },
                  ],
                },
              ],
              turn_complete: true,
            },
          })
        );
        return;
      }

      const content = message.serverContent;
      if (!content) return;

      // Support caller barge-in by clearing queued Twilio audio
      if (content.interrupted && streamSid && twilioWs.readyState === WebSocket.OPEN) {
        twilioWs.send(JSON.stringify({ event: "clear", streamSid }));
      }

      if (content.inputTranscription?.text && callSid) {
        store.appendTranscript(callSid, "caller", content.inputTranscription.text);
      }
      if (content.outputTranscription?.text && callSid) {
        store.appendTranscript(callSid, "assistant", content.outputTranscription.text);
      }

      const parts = content.modelTurn?.parts ?? [];
      for (const part of parts) {
        const audioData = part.inlineData?.data;
        if (audioData && streamSid && twilioWs.readyState === WebSocket.OPEN) {
          const mulawPayload = pcm24kToMulaw8kBase64(audioData);
          if (mulawPayload) {
            twilioWs.send(
              JSON.stringify({
                event: "media",
                streamSid,
                media: { payload: mulawPayload },
              })
            );
          }
        }
      }

      if (content.turnComplete && callSid) {
        void triggerExtraction();
      }
    });

    geminiWs.on("error", (err) => {
      console.error("[bridge] Gemini Live WebSocket error:", err.message);
    });

    geminiWs.on("close", () => {
      geminiReady = false;
    });
  };

  twilioWs.on("message", (raw) => {
    let msg: TwilioMediaMessage;
    try {
      msg = JSON.parse(raw.toString()) as TwilioMediaMessage;
    } catch {
      return;
    }

    if (msg.event === "start") {
      streamSid = msg.start?.streamSid || msg.streamSid || "";
      const params = msg.start?.customParameters ?? {};
      callSid = params.CallSid || msg.start?.callSid || `call_${Date.now()}`;
      callerPhone = params.From || "Unknown Caller";
      store.getOrCreate(callSid, callerPhone);
      console.log(`[bridge] Call started stream=${streamSid} callSid=${callSid}`);
      openGeminiSession();
      return;
    }

    if (msg.event === "media" && msg.media?.payload && geminiReady && geminiWs?.readyState === WebSocket.OPEN) {
      const pcm16kBase64 = mulaw8kToPcm16kBase64(msg.media.payload);
      if (pcm16kBase64) {
        geminiWs.send(
          JSON.stringify({
            realtime_input: {
              media_chunks: [
                {
                  mime_type: "audio/pcm;rate=16000",
                  data: pcm16kBase64,
                },
              ],
            },
          })
        );
      }
      return;
    }

    if (msg.event === "stop") {
      console.log(`[bridge] Call stream stopped callSid=${callSid}`);
      cleanup();
    }
  });

  twilioWs.on("close", cleanup);
  twilioWs.on("error", (err) => {
    console.error("[bridge] Twilio Media Stream WebSocket error:", err.message);
    cleanup();
  });
}
