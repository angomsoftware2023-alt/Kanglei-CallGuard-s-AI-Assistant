import type { CallOutcome, CallRecord, ExtractedCallDetails, TranscriptMessage } from "./types.js";

const MAX_CALLS = 200;

export class CallStore {
  private readonly calls = new Map<string, CallRecord>();

  getOrCreate(callSid: string, phoneNumber: string): CallRecord {
    const existing = this.calls.get(callSid);
    if (existing) {
      if (phoneNumber && existing.phoneNumber === "Unknown Caller") {
        existing.phoneNumber = phoneNumber;
      }
      return existing;
    }

    const record: CallRecord = {
      callSid,
      phoneNumber: phoneNumber || "Unknown Caller",
      callerName: "Unknown Caller",
      organization: "",
      reason: "Screening in progress...",
      urgency: "NORMAL",
      outcome: "SCREENED",
      aiSummary: "",
      durationSeconds: 0,
      timestampMs: Date.now(),
      awaitingDecision: false,
      transcript: [],
    };
    this.calls.set(callSid, record);
    this.evictIfNeeded();
    return record;
  }

  get(callSid: string): CallRecord | undefined {
    return this.calls.get(callSid);
  }

  listRecent(): CallRecord[] {
    return Array.from(this.calls.values()).sort((a, b) => b.timestampMs - a.timestampMs);
  }

  appendTranscript(callSid: string, role: "caller" | "assistant", text: string): TranscriptMessage | null {
    const cleaned = text.trim();
    if (!cleaned) return null;
    const record = this.calls.get(callSid);
    if (!record) return null;

    const last = record.transcript[record.transcript.length - 1];
    // Merge incremental transcription chunks from the same speaker if they arrive closely
    if (last && last.role === role && Date.now() - last.timestampMs < 2500 && !/[.!?।]$/.test(last.text)) {
      last.text = `${last.text} ${cleaned}`.replace(/\s+/g, " ").trim();
      last.timestampMs = Date.now();
      return last;
    }

    const entry: TranscriptMessage = {
      role,
      text: cleaned,
      timestampMs: Date.now(),
    };
    record.transcript.push(entry);
    record.durationSeconds = Math.max(0, Math.round((Date.now() - record.timestampMs) / 1000));
    return entry;
  }

  applyExtraction(callSid: string, details: ExtractedCallDetails): void {
    const record = this.calls.get(callSid);
    if (!record) return;
    if (details.callerName) record.callerName = details.callerName;
    record.organization = details.organization;
    if (details.reason) record.reason = details.reason;
    record.urgency = details.urgency;
    if (details.aiSummary) record.aiSummary = details.aiSummary;
    if (record.outcome === "SCREENED" && details.awaitingDecision) {
      record.awaitingDecision = true;
    }
  }

  markOutcome(callSid: string, outcome: CallOutcome): CallRecord | undefined {
    const record = this.calls.get(callSid);
    if (!record) return undefined;
    record.outcome = outcome;
    record.awaitingDecision = false;
    record.durationSeconds = Math.max(0, Math.round((Date.now() - record.timestampMs) / 1000));
    return record;
  }

  updateDuration(callSid: string): void {
    const record = this.calls.get(callSid);
    if (!record) return;
    record.durationSeconds = Math.max(0, Math.round((Date.now() - record.timestampMs) / 1000));
  }

  private evictIfNeeded(): void {
    while (this.calls.size > MAX_CALLS) {
      const oldestKey = this.calls.keys().next().value;
      if (!oldestKey) break;
      this.calls.delete(oldestKey);
    }
  }
}
