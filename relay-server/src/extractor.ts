import type { RelayConfig } from "./config.js";
import type { CallUrgency, ExtractedCallDetails, TranscriptMessage } from "./types.js";

const VALID_URGENCIES = new Set<CallUrgency>(["URGENT", "HIGH", "NORMAL", "LOW", "SPAM"]);

function normalizeUrgency(raw: unknown): CallUrgency {
  if (typeof raw === "string") {
    const upper = raw.trim().toUpperCase() as CallUrgency;
    if (VALID_URGENCIES.has(upper)) return upper;
  }
  return "NORMAL";
}

/**
 * Calls the Gemini REST API to extract structured caller details from the live two-way
 * transcript and determine when `awaitingDecision` should become true.
 */
export async function extractCallDetails(
  config: RelayConfig,
  phoneNumber: string,
  transcript: TranscriptMessage[]
): Promise<ExtractedCallDetails | null> {
  if (!config.geminiApiKey || transcript.length === 0) return null;

  const hasCallerSpeech = transcript.some((m) => m.role === "caller" && m.text.trim().length > 0);
  if (!hasCallerSpeech) return null;

  const formattedTranscript = transcript
    .map((m) => `${m.role === "assistant" ? "Assistant" : "Caller"}: ${m.text}`)
    .join("\n");

  const prompt = [
    "Analyze this live phone screening transcript and respond ONLY with a JSON object.",
    `Caller phone number: ${phoneNumber}`,
    "Extract these fields:",
    '- "callerName": string (caller name, or "Unknown Caller" if not stated)',
    '- "organization": string (company/hospital/office if stated, else "")',
    '- "reason": string (concise 1-sentence reason for calling in English)',
    '- "urgency": one of "URGENT", "HIGH", "NORMAL", "LOW", "SPAM"',
    '- "aiSummary": string (1-2 sentence owner briefing in English explaining who is calling and why)',
    '- "awaitingDecision": boolean (true once the caller has explained enough for the owner to decide CONNECT or BLOCK, false if still unclear)',
    "",
    "Transcript:",
    formattedTranscript,
  ].join("\n");

  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    config.geminiExtractModel
  )}:generateContent?key=${encodeURIComponent(config.geminiApiKey)}`;

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try {
    const response = await fetch(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      signal: controller.signal,
      body: JSON.stringify({
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: {
          temperature: 0.1,
          responseMimeType: "application/json",
        },
      }),
    });

    if (!response.ok) {
      console.warn(`[extractor] Gemini HTTP ${response.status}`);
      return null;
    }

    const data = (await response.json()) as {
      candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
    };
    const rawText = data.candidates?.[0]?.content?.parts?.[0]?.text ?? "";
    if (!rawText) return null;

    const parsed = JSON.parse(rawText) as Record<string, unknown>;
    return {
      callerName:
        typeof parsed.callerName === "string" && parsed.callerName.trim()
          ? parsed.callerName.trim().slice(0, 120)
          : "Unknown Caller",
      organization:
        typeof parsed.organization === "string" ? parsed.organization.trim().slice(0, 120) : "",
      reason:
        typeof parsed.reason === "string" && parsed.reason.trim()
          ? parsed.reason.trim().slice(0, 300)
          : "Caller reason pending",
      urgency: normalizeUrgency(parsed.urgency),
      aiSummary:
        typeof parsed.aiSummary === "string" ? parsed.aiSummary.trim().slice(0, 500) : "",
      awaitingDecision: parsed.awaitingDecision === true,
    };
  } catch (err) {
    console.warn("[extractor] Failed to extract call details:", (err as Error).message);
    return null;
  } finally {
    clearTimeout(timeout);
  }
}
