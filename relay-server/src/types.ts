export type CallUrgency = "URGENT" | "HIGH" | "NORMAL" | "LOW" | "SPAM";

export type CallOutcome = "SCREENED" | "CONNECTED" | "BLOCKED";

export type GreetingLanguage = "MANIPURI" | "HINDI" | "ENGLISH";

export interface TranscriptMessage {
  role: "caller" | "assistant";
  text: string;
  timestampMs: number;
}

export interface CallRecord {
  callSid: string;
  phoneNumber: string;
  callerName: string;
  organization: string;
  reason: string;
  urgency: CallUrgency;
  outcome: CallOutcome;
  aiSummary: string;
  durationSeconds: number;
  timestampMs: number;
  awaitingDecision: boolean;
  transcript: TranscriptMessage[];
}

export interface ExtractedCallDetails {
  callerName: string;
  organization: string;
  reason: string;
  urgency: CallUrgency;
  aiSummary: string;
  awaitingDecision: boolean;
}
