export type LinkRiskLevel = 'safe' | 'caution' | 'high_risk';

export type DetectedSpanKind = 'url' | 'phone';

export interface DetectedTextSpan {
  start: number;
  end: number;
  displayText: string;
  normalizedTarget: string;
  kind: DetectedSpanKind;
}

export interface LinkSafetyReport {
  rawUrl: string;
  normalizedUrl: string;
  host: string;
  riskLevel: LinkRiskLevel;
  reasons: string[];
  isBlockedScheme: boolean;
}

export interface MessageSafetyAssessment {
  riskLevel: LinkRiskLevel;
  reasons: string[];
  links: LinkSafetyReport[];
}

const URL_REGEX = /\b(?:https?:\/\/[^\s<>"'()[\]{}]+|www\.[^\s<>"'()[\]{}]+)/gi;
const PHONE_REGEX =
  /(?<![\dA-Za-z])(?:\+\d{1,3}[\s-]?)?(?:\(?\d{3,5}\)?(?:[\s-]?\d{3,6}){1,2})(?![\dA-Za-z])/g;
const TRAILING_PUNCT = new Set(['.', ',', ';', ':', '!', '?', ')', ']', '}', '"', "'"]);
const NON_PHONE_PREFIX =
  /(?:rs\.?|inr|usd|eur|gbp|₹|\$|€|£|a\/c|acct|account|ref|utr|order|txn|id|pnr|otp)[\s:#-]*$/i;
const IPV4_REGEX = /^(?:\d{1,3}\.){3}\d{1,3}$/;
const PERSONAL_MOBILE_REGEX = /^\+?\d{10,15}$/;

const URL_SHORTENERS = new Set([
  'bit.ly',
  'tinyurl.com',
  't.co',
  'goo.gl',
  'rb.gy',
  'cutt.ly',
  'is.gd',
  'ow.ly',
  'shorturl.at',
  'tiny.cc',
  'rebrand.ly',
  's.id',
  'bitly.com',
  'short.io',
  't.ly',
  'v.gd',
  'bl.ink',
  'lnkd.in',
]);

const SUSPICIOUS_TLDS = new Set([
  'xyz',
  'top',
  'click',
  'loan',
  'tk',
  'ml',
  'ga',
  'cf',
  'gq',
  'buzz',
  'work',
  'zip',
  'mov',
  'icu',
  'vip',
  'cfd',
  'sbs',
  'quest',
]);

const DANGEROUS_EXTENSIONS = ['.apk', '.exe', '.scr', '.bat', '.msi', '.jar'];

const OFFICIAL_BRAND_DOMAINS: Record<string, { label: string; domains: string[] }> = {
  hdfc: {
    label: 'HDFC Bank',
    domains: ['hdfcbank.com', 'hdfcbank.net', 'hdfc.com', 'hdfclife.com', 'hdfcsec.com'],
  },
  icici: {
    label: 'ICICI Bank',
    domains: ['icicibank.com', 'icicidirect.com', 'icicilombard.com', 'iciciprulife.com'],
  },
  sbi: {
    label: 'SBI',
    domains: ['sbi.co.in', 'onlinesbi.sbi', 'sbicard.com', 'sbigeneral.in'],
  },
  axis: { label: 'Axis Bank', domains: ['axisbank.com', 'axisbank.co.in', 'axisdirect.in'] },
  kotak: { label: 'Kotak Bank', domains: ['kotak.com', 'kotaksecurities.com'] },
  paytm: { label: 'Paytm', domains: ['paytm.com', 'paytm.in', 'paytmbank.com'] },
  phonepe: { label: 'PhonePe', domains: ['phonepe.com'] },
  amazon: { label: 'Amazon', domains: ['amazon.in', 'amazon.com', 'amzn.in', 'amzn.to'] },
  flipkart: { label: 'Flipkart', domains: ['flipkart.com', 'fkrt.it'] },
  bluedart: { label: 'Blue Dart', domains: ['bluedart.com'] },
  indiapost: { label: 'India Post', domains: ['indiapost.gov.in'] },
  airtel: { label: 'Airtel', domains: ['airtel.in', 'airtel.com'] },
  jio: { label: 'Jio', domains: ['jio.com'] },
  irctc: { label: 'IRCTC', domains: ['irctc.co.in'] },
  incometax: { label: 'Income Tax', domains: ['incometax.gov.in', 'incometaxindia.gov.in'] },
  uidai: { label: 'UIDAI', domains: ['uidai.gov.in'] },
  aadhaar: { label: 'Aadhaar', domains: ['uidai.gov.in'] },
  epfo: { label: 'EPFO', domains: ['epfindia.gov.in'] },
  paypal: { label: 'PayPal', domains: ['paypal.com'] },
  chase: { label: 'Chase', domains: ['chase.com'] },
  citibank: { label: 'Citibank', domains: ['citi.com', 'citibank.com', 'online.citibank.co.in'] },
};

const URGENT_SMISHING_PATTERNS: Array<{ regex: RegExp; reason: string }> = [
  {
    regex: /\bkyc\b.{0,32}\b(expir|pend|suspend|block|updat|verif|incomplet)/i,
    reason: 'Uses urgent KYC verification language common in phishing',
  },
  {
    regex: /\b(account|a\/c|card|sim|netbanking|upi)\b.{0,28}\b(block|suspend|deactivat|frozen|terminat|closed)/i,
    reason: 'Threatens account or card suspension to create urgency',
  },
  {
    regex: /\belectricity\b.{0,35}\b(disconnect|power\s*cut|cut\s*off|tonight)/i,
    reason: 'Matches electricity disconnection scam pattern',
  },
  {
    regex: /\b(pan|aadhaar|aadhar)\b.{0,28}\b(block|suspend|link|update|verify|expire)/i,
    reason: 'Requests urgent PAN/Aadhaar verification',
  },
  {
    regex: /\b(won|winner|lottery|jackpot|lucky\s+draw|cash\s+prize)\b/i,
    reason: 'Claims an unexpected prize or lottery win',
  },
  {
    regex: /\b(customs|parcel|shipment)\b.{0,32}\b(held|fee|duty|address\s+incomplet|redeliver)/i,
    reason: 'Matches fake delivery fee or parcel-hold scam pattern',
  },
  {
    regex: /\b(challan|traffic\s+fine)\b.{0,32}\b(pay|pending|court|link|apk)/i,
    reason: 'Matches fake traffic challan payment scam pattern',
  },
  {
    regex: /\b(install|download)\b.{0,24}\b(apk|app\s+from\s+link|support\s+app)/i,
    reason: 'Asks to install an unverified app outside the official store',
  },
];

const RISK_ORDER: Record<LinkRiskLevel, number> = {
  safe: 0,
  caution: 1,
  high_risk: 2,
};

export function normalizeSafeWebUrl(rawUrl: string): string | null {
  const trimmed = rawUrl.trim();
  if (!trimmed) return null;
  const lower = trimmed.toLowerCase();
  if (lower.startsWith('http://') || lower.startsWith('https://')) {
    return trimmed;
  }
  if (lower.startsWith('www.')) {
    return `https://${trimmed}`;
  }
  return null;
}

export function extractInteractiveSpans(text: string): DetectedTextSpan[] {
  if (!text.trim()) return [];
  const spans: DetectedTextSpan[] = [];

  URL_REGEX.lastIndex = 0;
  let match: RegExpExecArray | null;
  while ((match = URL_REGEX.exec(text)) !== null) {
    const start = match.index;
    // Skip email addresses like user@www.example.com
    if (start > 0 && /[@\w]/.test(text[start - 1])) continue;
    let end = start + match[0].length;
    while (end > start && TRAILING_PUNCT.has(text[end - 1])) {
      end--;
    }
    if (end <= start) continue;
    const raw = text.slice(start, end);
    const normalized = normalizeSafeWebUrl(raw);
    if (!normalized) continue;
    spans.push({
      start,
      end,
      displayText: raw,
      normalizedTarget: normalized,
      kind: 'url',
    });
  }

  PHONE_REGEX.lastIndex = 0;
  while ((match = PHONE_REGEX.exec(text)) !== null) {
    const start = match.index;
    const end = start + match[0].length;
    if (spans.some((s) => start < s.end && end > s.start)) continue;

    const raw = match[0].trim();
    const digitsOnly = raw.replace(/\D/g, '');
    if (digitsOnly.length < 10 || digitsOnly.length > 15) continue;

    const prefix = text.slice(Math.max(0, start - 16), start);
    if (NON_PHONE_PREFIX.test(prefix)) continue;
    if (start >= 2 && text[start - 1] === '.' && /\d/.test(text[start - 2])) continue;
    if (end + 1 < text.length && text[end] === '.' && /\d/.test(text[end + 1])) continue;

    const telTarget = raw.startsWith('+') ? `+${digitsOnly}` : digitsOnly;
    spans.push({
      start,
      end,
      displayText: raw,
      normalizedTarget: telTarget,
      kind: 'phone',
    });
  }

  return spans.sort((a, b) => a.start - b.start);
}

function detectSmishingLures(body: string): string[] {
  if (!body.trim()) return [];
  const out: string[] = [];
  for (const item of URGENT_SMISHING_PATTERNS) {
    if (item.regex.test(body)) out.push(item.reason);
  }
  return out;
}

export function analyzeUrl(
  rawUrl: string,
  messageBody = '',
  senderAddress = ''
): LinkSafetyReport {
  const normalized = normalizeSafeWebUrl(rawUrl);
  if (!normalized) {
    return {
      rawUrl,
      normalizedUrl: '',
      host: '',
      riskLevel: 'high_risk',
      reasons: ['Blocked unsupported or unsafe link scheme'],
      isBlockedScheme: true,
    };
  }

  let parsed: URL | null = null;
  try {
    parsed = new URL(normalized);
  } catch {
    parsed = null;
  }

  if (!parsed || (parsed.protocol !== 'http:' && parsed.protocol !== 'https:')) {
    return {
      rawUrl,
      normalizedUrl: '',
      host: '',
      riskLevel: 'high_risk',
      reasons: ['Blocked unsupported or unsafe link scheme'],
      isBlockedScheme: true,
    };
  }

  const host = parsed.hostname.toLowerCase();
  const pathAndQuery = `${parsed.pathname} ${parsed.search}`.toLowerCase();
  const reasons: string[] = [];
  let risk: LinkRiskLevel = 'safe';

  const elevate = (level: LinkRiskLevel, reason: string) => {
    if (!reasons.includes(reason)) reasons.push(reason);
    if (RISK_ORDER[level] > RISK_ORDER[risk]) risk = level;
  };

  if (parsed.username || parsed.password) {
    elevate('high_risk', "Link disguises its real destination using '@' credentials");
  }

  if (IPV4_REGEX.test(host) || host.startsWith('[')) {
    elevate('high_risk', 'Points to a raw IP address instead of a verified website');
  }

  if (host.includes('xn--') || /[^\x00-\x7F]/.test(host)) {
    elevate('high_risk', 'Uses lookalike internationalized domain encoding');
  }

  if (DANGEROUS_EXTENSIONS.some((ext) => pathAndQuery.includes(ext))) {
    elevate('high_risk', 'Links directly to an installable app or executable file');
  }

  const isShortener = Array.from(URL_SHORTENERS).some(
    (s) => host === s || host.endsWith(`.${s}`)
  );
  if (isShortener) {
    elevate('caution', 'Shortened link hides its final destination');
  }

  const tld = host.includes('.') ? host.slice(host.lastIndexOf('.') + 1) : '';
  const hasSuspiciousTld = SUSPICIOUS_TLDS.has(tld);
  if (hasSuspiciousTld) {
    elevate('caution', `Uses a domain extension (.${tld}) frequently seen in SMS scams`);
  }

  const lowerBody = messageBody.toLowerCase();
  const lowerSender = senderAddress.toLowerCase();

  for (const [brandKey, info] of Object.entries(OFFICIAL_BRAND_DOMAINS)) {
    const isOfficial = info.domains.some((d) => host === d || host.endsWith(`.${d}`));
    if (isOfficial) continue;

    if (host.includes(brandKey)) {
      elevate(
        'high_risk',
        `Domain mimics ${info.label} but is not an official ${info.label} website`
      );
      break;
    } else if (
      (lowerBody.includes(brandKey) || lowerSender.includes(brandKey)) &&
      (isShortener || hasSuspiciousTld)
    ) {
      elevate(
        'high_risk',
        `Mentions ${info.label} while linking to an unverified domain (${host})`
      );
      break;
    }
  }

  if (parsed.protocol === 'http:') {
    elevate('caution', 'Uses an unencrypted HTTP connection');
  }

  const lures = detectSmishingLures(messageBody);
  const isTrustedOfficial = Object.values(OFFICIAL_BRAND_DOMAINS).some((info) =>
    info.domains.some((d) => host === d || host.endsWith(`.${d}`))
  );
  if (lures.length > 0 && !isTrustedOfficial) {
    elevate('high_risk', lures[0]);
  }

  const cleanedSender = senderAddress.replace(/[\s()-]/g, '');
  if (
    PERSONAL_MOBILE_REGEX.test(cleanedSender) &&
    !isTrustedOfficial &&
    (lures.length > 0 || isShortener || hasSuspiciousTld)
  ) {
    elevate('high_risk', 'Sent from a personal phone number rather than an official sender ID');
  }

  return {
    rawUrl,
    normalizedUrl: normalized,
    host,
    riskLevel: risk,
    reasons,
    isBlockedScheme: false,
  };
}

export function assessMessageSafety(
  body: string,
  senderAddress = '',
  isOutgoing = false
): MessageSafetyAssessment {
  if (!body.trim() || isOutgoing) {
    return { riskLevel: 'safe', reasons: [], links: [] };
  }

  const urlSpans = extractInteractiveSpans(body).filter((s) => s.kind === 'url');
  const links = urlSpans.map((s) => analyzeUrl(s.displayText, body, senderAddress));

  const reasonsSet = new Set<string>();
  let highest: LinkRiskLevel = 'safe';

  for (const link of links) {
    if (RISK_ORDER[link.riskLevel] > RISK_ORDER[highest]) highest = link.riskLevel;
    for (const r of link.reasons) reasonsSet.add(r);
  }

  if (links.length === 0) {
    const lures = detectSmishingLures(body);
    const hasPhone = extractInteractiveSpans(body).some((s) => s.kind === 'phone');
    const cleanedSender = senderAddress.replace(/[\s()-]/g, '');
    const fromPersonal = PERSONAL_MOBILE_REGEX.test(cleanedSender);
    if (lures.length > 0 && (hasPhone || fromPersonal)) {
      highest = lures.length >= 2 || (hasPhone && fromPersonal) ? 'high_risk' : 'caution';
      for (const r of lures) reasonsSet.add(r);
    }
  }

  return {
    riskLevel: highest,
    reasons: Array.from(reasonsSet),
    links,
  };
}
