import crypto from "node:crypto";
import type { NextFunction, Request, Response } from "express";
import twilio from "twilio";
import type { RelayConfig } from "./config.js";

export function isValidBearerToken(authHeader: string | undefined, expectedToken: string): boolean {
  if (!expectedToken) return false;
  if (!authHeader || !authHeader.startsWith("Bearer ")) return false;
  const provided = authHeader.slice("Bearer ".length).trim();
  const a = Buffer.from(provided, "utf8");
  const b = Buffer.from(expectedToken, "utf8");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

export function requireBearerAuth(config: RelayConfig) {
  return (req: Request, res: Response, next: NextFunction): void => {
    if (!config.relayAuthToken) {
      res.status(503).json({ error: "RELAY_AUTH_TOKEN is not configured on the server." });
      return;
    }
    if (!isValidBearerToken(req.header("authorization"), config.relayAuthToken)) {
      res.status(401).json({ error: "Unauthorized" });
      return;
    }
    next();
  };
}

export function resolvePublicHost(req: Request, config: RelayConfig): string {
  if (config.publicBaseUrl) {
    try {
      return new URL(config.publicBaseUrl).host;
    } catch {
      // fall through to request headers
    }
  }
  const forwardedHost = req.header("x-forwarded-host")?.split(",")[0]?.trim();
  return forwardedHost || req.header("host") || "localhost";
}

export function verifyTwilioWebhook(req: Request, config: RelayConfig): boolean {
  if (!config.validateTwilioSignature) return true;
  if (!config.twilioAuthToken) return false;

  const signature = req.header("x-twilio-signature");
  if (!signature) return false;

  const protocol =
    req.header("x-forwarded-proto")?.split(",")[0]?.trim() || req.protocol || "https";
  const host = resolvePublicHost(req, config);
  const fullUrl = config.publicBaseUrl
    ? `${config.publicBaseUrl}${req.originalUrl}`
    : `${protocol}://${host}${req.originalUrl}`;

  const params = (req.body && typeof req.body === "object" ? req.body : {}) as Record<string, string>;
  return twilio.validateRequest(config.twilioAuthToken, signature, fullUrl, params);
}
