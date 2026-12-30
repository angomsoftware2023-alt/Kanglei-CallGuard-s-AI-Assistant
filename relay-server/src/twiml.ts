export function escapeXml(raw: string): string {
  return raw
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&apos;");
}

export function buildMediaStreamTwiml(params: {
  wssUrl: string;
  callSid: string;
  from: string;
}): string {
  const safeUrl = escapeXml(params.wssUrl);
  const safeCallSid = escapeXml(params.callSid);
  const safeFrom = escapeXml(params.from);

  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    "<Response>",
    "  <Connect>",
    `    <Stream url="${safeUrl}">`,
    `      <Parameter name="CallSid" value="${safeCallSid}" />`,
    `      <Parameter name="From" value="${safeFrom}" />`,
    "    </Stream>",
    "  </Connect>",
    "</Response>",
  ].join("\n");
}

export function buildConnectOwnerTwiml(ownerPhoneNumber: string): string {
  const safeNumber = escapeXml(ownerPhoneNumber);
  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    "<Response>",
    '  <Say language="en-IN">Connecting your call now. Please hold.</Say>',
    `  <Dial>${safeNumber}</Dial>`,
    "</Response>",
  ].join("\n");
}

export function buildBlockCallbackTwiml(text: string, voiceLang: string): string {
  const safeText = escapeXml(text);
  const safeLang = escapeXml(voiceLang);
  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    "<Response>",
    `  <Say language="${safeLang}">${safeText}</Say>`,
    "  <Hangup />",
    "</Response>",
  ].join("\n");
}
