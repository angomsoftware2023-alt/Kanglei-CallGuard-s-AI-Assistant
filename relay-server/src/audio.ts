/**
 * Zero-dependency G.711 mu-law (8 kHz) <-> linear PCM16 (16 kHz / 24 kHz) conversion
 * for bridging Twilio Voice Media Streams directly to the Gemini Live API.
 */

const MULAW_BIAS = 0x84;
const MULAW_CLIP = 32635;

const EXP_TABLE = [
  0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 3, 3,
  4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4,
  5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
  5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
  6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
  6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
  6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
  6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
  7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
];

export function decodeMulawSample(muLawByte: number): number {
  const byte = (~muLawByte) & 0xff;
  const sign = byte & 0x80;
  const exponent = (byte >> 4) & 0x07;
  const mantissa = byte & 0x0f;
  let sample = ((mantissa << 3) + MULAW_BIAS) << exponent;
  sample -= MULAW_BIAS;
  return sign !== 0 ? -sample : sample;
}

export function encodeMulawSample(pcmSample: number): number {
  let sample = Math.max(-32768, Math.min(32767, Math.round(pcmSample)));
  const sign = (sample >> 8) & 0x80;
  if (sign !== 0) sample = -sample;
  if (sample > MULAW_CLIP) sample = MULAW_CLIP;
  sample += MULAW_BIAS;
  const exponent = EXP_TABLE[(sample >> 7) & 0xff];
  const mantissa = (sample >> (exponent + 3)) & 0x0f;
  return (~(sign | (exponent << 4) | mantissa)) & 0xff;
}

/**
 * Converts Twilio 8 kHz mu-law bytes (base64) to Gemini Live 16 kHz PCM16 LE (base64).
 */
export function mulaw8kToPcm16kBase64(mulawBase64: string): string {
  const mulawBytes = Buffer.from(mulawBase64, "base64");
  const sampleCount8k = mulawBytes.length;
  if (sampleCount8k === 0) return "";

  const pcm8k = new Int16Array(sampleCount8k);
  for (let i = 0; i < sampleCount8k; i++) {
    pcm8k[i] = decodeMulawSample(mulawBytes[i]);
  }

  // Linear 2x upsampling from 8 kHz -> 16 kHz
  const outSamples = sampleCount8k * 2;
  const outBuffer = Buffer.allocUnsafe(outSamples * 2);
  for (let i = 0; i < sampleCount8k; i++) {
    const s0 = pcm8k[i];
    const s1 = i + 1 < sampleCount8k ? pcm8k[i + 1] : s0;
    const mid = (s0 + s1) >> 1;
    outBuffer.writeInt16LE(s0, i * 4);
    outBuffer.writeInt16LE(mid, i * 4 + 2);
  }
  return outBuffer.toString("base64");
}

/**
 * Converts Gemini Live 24 kHz PCM16 LE (base64) to Twilio 8 kHz mu-law (base64).
 * Uses a 3-sample box filter before 3:1 decimation to reduce aliasing on telephony audio.
 */
export function pcm24kToMulaw8kBase64(pcmBase64: string): string {
  const pcmBuffer = Buffer.from(pcmBase64, "base64");
  const sampleCount24k = Math.floor(pcmBuffer.length / 2);
  const outLength = Math.floor(sampleCount24k / 3);
  if (outLength <= 0) return "";

  const mulawOut = Buffer.allocUnsafe(outLength);
  for (let i = 0; i < outLength; i++) {
    const base = i * 3;
    const s0 = pcmBuffer.readInt16LE(base * 2);
    const s1 = pcmBuffer.readInt16LE((base + 1) * 2);
    const s2 = pcmBuffer.readInt16LE((base + 2) * 2);
    const avg = Math.round((s0 + s1 + s2) / 3);
    mulawOut[i] = encodeMulawSample(avg);
  }
  return mulawOut.toString("base64");
}
