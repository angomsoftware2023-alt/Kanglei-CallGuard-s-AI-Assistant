import "dotenv/config";
import type { GreetingLanguage } from "./types.js";

export interface RelayConfig {
  port: number;
  twilioAccountSid: string;
  twilioAuthToken: string;
  geminiApiKey: string;
  relayAuthToken: string;
  ownerPhoneNumber: string;
  ownerName: string;
  defaultGreetingLanguage: GreetingLanguage;
  geminiLiveModel: string;
  geminiLiveVoice: string;
  geminiExtractModel: string;
  publicBaseUrl: string;
  validateTwilioSignature: boolean;
}

function parseGreetingLanguage(raw: string | undefined): GreetingLanguage {
  const normalized = (raw ?? "MANIPURI").trim().toUpperCase();
  if (normalized === "HINDI") return "HINDI";
  if (normalized === "ENGLISH") return "ENGLISH";
  return "MANIPURI";
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): RelayConfig {
  const port = Number.parseInt(env.PORT ?? "8080", 10);
  const modelRaw = (env.GEMINI_LIVE_MODEL ?? "models/gemini-live-1").trim();
  const normalizedModel = modelRaw.startsWith("models/") ? modelRaw : `models/${modelRaw}`;

  return {
    port: Number.isFinite(port) && port > 0 && port <= 65535 ? port : 8080,
    twilioAccountSid: (env.TWILIO_ACCOUNT_SID ?? "").trim(),
    twilioAuthToken: (env.TWILIO_AUTH_TOKEN ?? "").trim(),
    geminiApiKey: (env.GEMINI_API_KEY ?? "").trim(),
    relayAuthToken: (env.RELAY_AUTH_TOKEN ?? "").trim(),
    ownerPhoneNumber: (env.OWNER_PHONE_NUMBER ?? "").trim(),
    ownerName: (env.OWNER_NAME ?? "Owner").trim() || "Owner",
    defaultGreetingLanguage: parseGreetingLanguage(env.DEFAULT_GREETING_LANGUAGE),
    geminiLiveModel: normalizedModel,
    geminiLiveVoice: (env.GEMINI_LIVE_VOICE ?? "Aoede").trim() || "Aoede",
    geminiExtractModel: (env.GEMINI_EXTRACT_MODEL ?? "gemini-2.5-flash").trim(),
    publicBaseUrl: (env.PUBLIC_BASE_URL ?? "").trim().replace(/\/+$/, ""),
    validateTwilioSignature: (env.TWILIO_VALIDATE_SIGNATURE ?? "true").trim().toLowerCase() !== "false",
  };
}

export function getMissingEnvWarnings(config: RelayConfig): string[] {
  const missing: string[] = [];
  if (!config.twilioAccountSid) missing.push("TWILIO_ACCOUNT_SID");
  if (!config.twilioAuthToken) missing.push("TWILIO_AUTH_TOKEN");
  if (!config.geminiApiKey) missing.push("GEMINI_API_KEY");
  if (!config.relayAuthToken) missing.push("RELAY_AUTH_TOKEN");
  if (!config.ownerPhoneNumber) missing.push("OWNER_PHONE_NUMBER");
  return missing;
}

export function buildGreetingPrompt(language: GreetingLanguage, ownerName: string): string {
  switch (language) {
    case "HINDI":
      return `नमस्ते, मैं ${ownerName} का पर्सनल असिस्टेंट हूँ। अभी वे व्यस्त हैं—मैं आपकी क्या मदद कर सकता हूँ? कृपया अपना नाम और कॉल करने का कारण बताएं। अगर यह ज़रूरी है, तो मैं तुरंत कॉल कनेक्ट कर दूँगा।`;
    case "ENGLISH":
      return `Hello, I am ${ownerName}'s personal assistant. They are busy right now—how may I help you? Please tell me who is calling and the reason for your call. If it is urgent, I will connect you right away.`;
    case "MANIPURI":
    default:
      return `Khurumjari, ei ${ownerName} gi personal assistant ni. Houjik mahak thabak chattuna lei—ei nahakki karamba mateng pangba yagani? Chanbiduna nahakki ming amasung kourakliba maram haibirak-u. Masigi wari asi urgent oirabadi, ei khudakta connect touge.`;
  }
}

export function buildCallbackReply(language: GreetingLanguage): { text: string; voiceLang: string } {
  switch (language) {
    case "HINDI":
      return {
        text: "कॉल करने के लिए धन्यवाद। अभी वे उपलब्ध नहीं हैं, कृपया थोड़ी देर बाद फिर कॉल करें। नमस्ते।",
        voiceLang: "hi-IN",
      };
    case "ENGLISH":
    case "MANIPURI":
    default:
      return {
        text: "Thank you for calling. They are unavailable right now, so please try calling back again later. Goodbye.",
        voiceLang: "en-IN",
      };
  }
}
