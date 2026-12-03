import {
  CustomRule,
  ExpenseCategory,
  ParsedOffer,
  ParsedOtp,
  ParsedReminder,
  ParsedTransaction,
  SimSlot,
  SmsCategory,
  SmsMessage,
} from '../types/sms';
import {
  SenderInteractionProfile,
  SenderKind,
  smsMlClassifier,
} from './smsMlClassifier';

const BANK_SENDER_PATTERNS: Array<{ pattern: RegExp; name: string }> = [
  { pattern: /TATACD|TATA\s*CARD/i, name: 'Tata Card' },
  { pattern: /SBICRD|SBI\s*CARD/i, name: 'SBI Card' },
  { pattern: /HDFC/i, name: 'HDFC Bank' },
  { pattern: /ICICI/i, name: 'ICICI Bank' },
  { pattern: /SBI/i, name: 'State Bank of India' },
  { pattern: /AXIS/i, name: 'Axis Bank' },
  { pattern: /KOTAK/i, name: 'Kotak Mahindra Bank' },
  { pattern: /ONECARD|ONECAR/i, name: 'OneCard' },
  { pattern: /AUBANK|AUFB/i, name: 'AU Bank' },
  { pattern: /AMEX/i, name: 'American Express' },
  { pattern: /CHASE/i, name: 'Chase Bank' },
  { pattern: /CITI/i, name: 'Citibank' },
  { pattern: /HSBC/i, name: 'HSBC' },
  { pattern: /PAYTM/i, name: 'Paytm Wallet' },
  { pattern: /GPAY|GOOGLE/i, name: 'Google Pay' },
  { pattern: /PHONEPE/i, name: 'PhonePe' },
];

const AVATAR_TONES = [
  'bg-[#5C9CE6] text-white',
  'bg-[#4DB6AC] text-white',
  'bg-[#7986CB] text-white',
  'bg-[#E57373] text-white',
  'bg-[#EB984E] text-white',
  'bg-[#9575CD] text-white',
  'bg-[#52B788] text-white',
  'bg-[#78909C] text-white',
  'bg-[#F06292] text-white',
];

export function pickAvatarTone(seed: string): string {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return AVATAR_TONES[Math.abs(hash) % AVATAR_TONES.length];
}

export function normalizeThreadId(senderId: string): string {
  const cleaned = senderId.trim().toUpperCase().replace(/[^A-Z0-9+]/g, '');
  // Strip Indian DLT 2-letter prefixes like AD-, VM-, JX-, BK-, DM-
  const dltStripped = cleaned.replace(/^(AD|VM|VK|JX|JD|BZ|DM|TM|QP|CP|AX|BP|IM|MD)/, '');
  if (dltStripped.length >= 4 && /^[A-Z0-9]+$/.test(dltStripped) && !cleaned.startsWith('+')) {
    return dltStripped;
  }
  return cleaned || senderId;
}

export function inferSenderDisplayName(senderId: string, providedName?: string): string {
  if (providedName && providedName.trim()) return providedName.trim();
  const bankMatch = BANK_SENDER_PATTERNS.find((b) => b.pattern.test(senderId));
  if (bankMatch) return bankMatch.name;

  const knownBrands: Array<[RegExp, string]> = [
    [/AMZN|AMAZON/i, 'Amazon'],
    [/INDIGO|6E/i, 'IndiGo Airlines'],
    [/IRCTC/i, 'IRCTC Rail'],
    [/AIRTEL/i, 'Airtel Fiber'],
    [/JIO/i, 'Jio'],
    [/BESCOM|TATA\s?PWR|ELECTRIC/i, 'City Power Utility'],
    [/SWIGGY/i, 'Swiggy'],
    [/ZOMATO/i, 'Zomato'],
    [/BLUEDART|DELHIVERY|UPS|FEDEX/i, 'Express Delivery'],
    [/UBER/i, 'Uber'],
    [/NYKAA/i, 'Nykaa'],
    [/MYNTRA/i, 'Myntra'],
    [/NETFLIX/i, 'Netflix'],
    [/SPOTIFY/i, 'Spotify'],
    [/DELTA|UNITED/i, 'Airlines Alerts'],
  ];

  for (const [regex, label] of knownBrands) {
    if (regex.test(senderId)) return label;
  }

  return senderId;
}

function detectCurrency(text: string): '₹' | '$' | '€' | '£' {
  if (/(?:₹|\bRs\.?|\bINR\.?(?=\s|\d|$))/i.test(text)) return '₹';
  if (/(?:\$|\bUSD\b)/i.test(text)) return '$';
  if (/(?:€|\bEUR\b)/i.test(text)) return '€';
  if (/(?:£|\bGBP\b)/i.test(text)) return '£';
  return '₹';
}

function parseAmountNumber(raw: string): number {
  const num = parseFloat(raw.replace(/,/g, ''));
  return Number.isFinite(num) ? num : 0;
}

function classifyExpenseCategory(text: string, merchant: string, isCredit: boolean): ExpenseCategory {
  if (isCredit) return 'Salary & Credits';
  const combined = `${merchant} ${text}`.toLowerCase();
  if (/swiggy|zomato|starbucks|cafe|coffee|restaurant|dining|bakery|pizza|burger|ubereats|doordash|blue tokai/.test(combined)) {
    return 'Food & Dining';
  }
  if (/amazon|flipkart|myntra|nykaa|apple|ikea|target|walmart|store|mart|retail|croma|decathlon/.test(combined)) {
    return 'Shopping';
  }
  if (/indigo|irctc|uber|ola|rapido|shell|fuel|petrol|flight|airlines|metro|toll|fastag|delta|lyft/.test(combined)) {
    return 'Travel & Fuel';
  }
  if (/airtel|jio|electricity|bescom|broadband|fiber|water|gas|insurance|bill|postpaid|utility|verizon|comcast/.test(combined)) {
    return 'Bills & Utilities';
  }
  if (/netflix|spotify|youtube|icloud|prime|chatgpt|adobe|notion|subscription|gym/.test(combined)) {
    return 'Subscriptions';
  }
  if (/upi|vpa|neft|imps|rtgs|transfer|zelle|venmo|sent to/.test(combined)) {
    return 'Transfers & UPI';
  }
  return 'Other';
}

const OTP_CURRENCY_PREFIX_REGEX = /(?:₹|Rs\.?|INR\.?|\$|USD|€|£)\s*\d/i;
const OTP_NON_OTP_PREFIX_REGEX =
  /(?:ending(?:\s+in)?|a\/c|acct|account|card|xx+|x{2,4}|ref(?:\s*no\.?)?|order(?:\s*id)?|txn|utr|call|dial|helpline|toll[\s-]?free|no\.)\s*[:#-]*\s*$/i;
const SOFT_AUTH_CONTEXT_REGEX =
  /\b(otp|one[\s-]?time|verif(?:y|ication)|passcode|pin|login|sign[\s-]?in|auth(?:enticat(?:e|ion))?|do\s+not\s+share|never\s+share|valid\s+for\s+\d+\s*(?:min|sec)|expires?\s+in\s+\d+)\b/i;

function isValidOtpCandidate(code: string, body: string): boolean {
  if (code.length < 4 || code.length > 8) return false;
  if (/^202[4-8]$/.test(code)) {
    const explicit = new RegExp(`(?:otp|code|pin)\\s*(?:is|:)?\\s*${code}\\b`, 'i');
    if (!explicit.test(body)) return false;
  }
  return true;
}

function isExcludedOtpNumberContext(text: string, matchIndex: number, candidate: string): boolean {
  const currencyWindow = text.slice(Math.max(0, matchIndex - 8), matchIndex);
  if (OTP_CURRENCY_PREFIX_REGEX.test(currencyWindow + candidate)) return true;

  const prefixWindow = text.slice(Math.max(0, matchIndex - 22), matchIndex);
  if (OTP_NON_OTP_PREFIX_REGEX.test(prefixWindow)) return true;

  return false;
}

/**
 * Secondary fallback Regex engine dedicated to multi-line SMS messages where the OTP code
 * appears on a trailing line or at the very end of the text body.
 */
function extractMultilineTrailingOtp(body: string): string | undefined {
  const rawLines = body
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);

  if (rawLines.length < 2) return undefined;

  // Stage 1: Standard WebOTP trailing line ("@domain.com #123456")
  for (const line of rawLines.slice(-2).reverse()) {
    const webOtp = line.match(/^@[A-Za-z0-9.-]+\s+#(\d{4,8})\s*$/);
    if (webOtp && isValidOtpCandidate(webOtp[1], body)) return webOtp[1];
  }

  // Strip trailing SMS Retriever app-hash lines (e.g. "/wAX/OsgZgE")
  const meaningfulLines = [...rawLines];
  while (meaningfulLines.length > 1) {
    const tail = meaningfulLines[meaningfulLines.length - 1];
    const looksLikeAppHash =
      !tail.includes(' ') &&
      /^[A-Za-z0-9+/=_-]{8,16}$/.test(tail) &&
      /[A-Za-z]/.test(tail) &&
      !/^\d+$/.test(tail);
    if (looksLikeAppHash) {
      meaningfulLines.pop();
    } else {
      break;
    }
  }

  const trailingLines = meaningfulLines.slice(-2).reverse();

  // Stage 2: Dedicated standalone OTP line at the end (e.g. "849201", "- 849201", "482 916")
  for (const line of trailingLines) {
    const standalone = line.match(
      /^\s*(?:[A-Z]-|[-•>*#:[(]\s*)?(\d{4,8}|\d{3}[\s-]\d{3})\s*[\]).!]?\s*$/
    );
    if (standalone) {
      const normalized = standalone[1].replace(/[\s-]/g, '');
      if (isValidOtpCandidate(normalized, body)) return normalized;
    }
  }

  // Stage 3: Labelled code at the end of a trailing line (e.g. "Code: 849201")
  for (const line of trailingLines) {
    const labelled = line.match(
      /(?:otp|code|pin|passcode|password|token|is)\s*[:=#-]?\s*(?:[A-Z]-)?(\d{4,8}|\d{3}[\s-]\d{3})\s*[.!]?\s*$/i
    );
    if (labelled) {
      const normalized = labelled[1].replace(/[\s-]/g, '');
      if (isValidOtpCandidate(normalized, body)) return normalized;
    }
  }

  // Stage 4: Bare 4-8 digit code anchored at the very end of the final meaningful line
  const finalLine = meaningfulLines[meaningfulLines.length - 1];
  const endAnchored = finalLine.match(/\b(\d{4,8})\b\s*[.!]?\s*$/);
  if (endAnchored && endAnchored.index !== undefined) {
    const candidate = endAnchored[1];
    if (
      !isExcludedOtpNumberContext(finalLine, endAnchored.index, candidate) &&
      isValidOtpCandidate(candidate, body)
    ) {
      return candidate;
    }
  }

  return undefined;
}

const SHORT_DO_NOT_SHARE_OTP_REGEX = /\b(?:do\s+not\s+share|never\s+share|don'?t\s+share)\b/i;

export function extractOtp(body: string, senderName: string, timestamp: number): ParsedOtp | undefined {
  const otpKeywordRegex =
    /(<#>|\b(?:otp|one[\s-]?time[\s-]?(?:password|pin|code)|verification\s+code|confirmation\s+(?:pin|code)|security\s+code|passcode|login\s+code|auth(?:entication)?\s+code|delivery\s+(?:otp|pin|code)|code\s+is)\b)/i;
  const hasPrimaryKeyword = otpKeywordRegex.test(body);
  const isMultiLine = /\r?\n/.test(body);
  const hasSoftMultiLineContext = isMultiLine && SOFT_AUTH_CONTEXT_REGEX.test(body);
  const hasShortDoNotShareContext =
    body.length <= 80 &&
    SHORT_DO_NOT_SHARE_OTP_REGEX.test(body) &&
    !/https?:\/\/|www\./i.test(body) &&
    !OTP_CURRENCY_PREFIX_REGEX.test(body);

  if (!hasPrimaryKeyword && !hasSoftMultiLineContext && !hasShortDoNotShareContext) return undefined;

  let code: string | undefined;

  // Primary Engine: High-precision inline context matches
  if (hasPrimaryKeyword) {
    const beforeContext = body.match(
      /(?:<#>\s*|\buse\s+|\benter\s+)?\b(\d{4,8})\b(?=\s+(?:is\s+(?:your|the|a)|as\s+(?:your|the)|for\s+(?:verifying|login|your|confirming)|to\s+(?:verify|confirm)))/i
    );
    const afterContext = body.match(
      /(?:otp|verification\s+code|confirmation\s+pin|confirmation\s+code|security\s+code|login\s+code|passcode|code|pin)(?:\s+(?:for\s+\w+|to\s+\w+)){0,3}(?:\s+is|\s*[:#=-])?\s*(?:[A-Z]-)?(\d{4,8})\b/i
    );
    const retrieverMatch = body.match(/<#>[^\d]{0,24}\b(\d{4,8})\b/);

    for (const candidate of [beforeContext?.[1], afterContext?.[1], retrieverMatch?.[1]]) {
      if (candidate && isValidOtpCandidate(candidate, body)) {
        code = candidate;
        break;
      }
    }
  }

  // Secondary Fallback Engine: Multi-line SMS where the OTP sits at the end of the text body
  if (!code && isMultiLine) {
    code = extractMultilineTrailingOtp(body);
  }

  // Final Inline Fallback (with non-OTP prefix filtering)
  if (!code && (hasPrimaryKeyword || hasShortDoNotShareContext)) {
    const inlineRegex = /\b(\d{4,8})\b(?!\s*(?:\.\d|am\b|pm\b|hrs?\b|mins?\b|days?\b|gb\b|mb\b|rs\b|inr\b|usd\b))/gi;
    let m: RegExpExecArray | null;
    while ((m = inlineRegex.exec(body)) !== null) {
      const candidate = m[1];
      if (isExcludedOtpNumberContext(body, m.index, candidate)) continue;
      if (isValidOtpCandidate(candidate, body)) {
        code = candidate;
        break;
      }
    }
  }

  if (!code) return undefined;

  const minMatch = body.match(/valid\s+(?:for\s+)?(\d+)\s*(min|minute|mins|minutes)/i);
  const mins = minMatch ? parseInt(minMatch[1], 10) : 15;

  return {
    code,
    service: senderName,
    expiresAt: timestamp + mins * 60 * 1000,
  };
}

export function extractTransaction(
  body: string,
  senderId: string,
  senderName: string
): ParsedTransaction | undefined {
  // Don't treat pure promo / loan offers / loyalty cashback / bill-due reminders (without hard bank anchor) as completed transactions
  const hasHardAnchor = /\b(debited|credited|withdrawn|deducted|a\/c|acct|upi\s+ref|utr|avl\.?\s*bal|card\s+ending|mandate|autopay|neft|imps|rtgs)\b/i.test(body);
  const isPromoOffer = !hasHardAnchor && /\b(get\s+up\s+to|cashback\s+(?:offer|to\s+spend)|on\s+your\s+next\s+purchase|bonus\s+points|trial\s+points?|before\s+it\s+expires|pre-?approved|apply\s+now|use\s+code|flat\s+\d+%?\s+off|win\s+up\s+to)\b/i.test(body);
  if (isPromoOffer) return undefined;

  const isDebit = /\b(debited|spent|paid|deducted|withdrawn|charged|(?<!next\s)purchase|sent\s+(?:rs|inr|₹|\$)|txn\s+of)\b/i.test(body);
  const isCredit = /\b(credited|received|deposited|refund(?:ed)?|salary\s+credited|cashback\s+credited)\b/i.test(body);
  if (!isDebit && !isCredit) return undefined;

  // Ignore upcoming / pre-debit / e-Mandate / "bill due" notices unless actually paid/debited/received/credited
  if (
    /\b(e-?mandate\s+payment|will\s+be\s+(?:debited|auto-?debited|deducted|processed)|requires\s+your\s+approval|is\s+due\s+on|scheduled\s+for)\b/i.test(body)
  ) {
    return undefined;
  }
  if (/\b(bill\s+of|statement\s+generated|total\s+due|min\s+due)\b/i.test(body) && !/\b(paid|debited|received|credited)\b/i.test(body)) {
    return undefined;
  }

  const currency = detectCurrency(body);
  const amountRegex = /(?:₹|Rs\.?|INR\.?|\$|USD|€|EUR|£|GBP)\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i;
  const amountMatch = body.match(amountRegex);
  if (!amountMatch) return undefined;

  const amount = parseAmountNumber(amountMatch[1]);
  if (amount <= 0) return undefined;

  const balanceMatch = body.match(
    /(?:avl\.?\s*bal|avail(?:able)?\s*bal(?:ance)?|bal(?:ance)?(?:\s*is)?|closing\s*bal)[:\s]*(?:₹|Rs\.?|INR\.?|\$|USD|€|£)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i
  );
  const balance = balanceMatch ? parseAmountNumber(balanceMatch[1]) : undefined;

  const accountMatch = body.match(/(?:a\/c|acct|account|card|ending(?:\s+in)?|xx|x{2,4})[\s:-]*([xX*]*\d{4})\b/i);
  const accountMask = accountMatch ? `••${accountMatch[1].slice(-4)}` : '••0000';

  const merchantMatch =
    body.match(/(?:at|to|towards|via\s+UPI\s+to|VPA|merchant|info[:\s-]+)\s+([A-Za-z0-9 &'.@_-]{2,32}?)(?:\s+on|\s+ref|\s+avl|\s+bal|\s+using|\s+via|\.|,|$)/i) ||
    body.match(/from\s+([A-Za-z0-9 &'._-]{2,32}?)(?:\s+on|\s+ref|\.|,|$)/i);

  let merchant = merchantMatch ? merchantMatch[1].trim() : senderName;
  merchant = merchant.replace(/^(UPI\/|VPA\s+)/i, '').replace(/[-_]+$/, '').trim();
  if (!merchant || merchant.length < 2) merchant = senderName;

  const bankEntry = BANK_SENDER_PATTERNS.find((b) => b.pattern.test(senderId) || b.pattern.test(body));
  const bankName = bankEntry ? bankEntry.name : senderName;

  let paymentMethod: ParsedTransaction['paymentMethod'] = 'Account';
  if (/\bUPI\b|VPA|@/i.test(body)) paymentMethod = 'UPI';
  else if (/\bcard\b|\bcredit\b|\bdebit\s+card\b|\bPOS\b/i.test(body)) paymentMethod = 'Card';
  else if (/\bNEFT\b|\bIMPS\b|\bRTGS\b/i.test(body)) paymentMethod = 'NetBanking';
  else if (/\bwallet\b|\bpaytm\b|\bamazon\s+pay\b/i.test(body)) paymentMethod = 'Wallet';

  const type: 'debit' | 'credit' = isDebit && !isCredit ? 'debit' : isCredit && !isDebit ? 'credit' : body.search(/debited|spent|paid/i) < body.search(/credited|received/i) ? 'debit' : 'credit';

  return {
    type,
    amount,
    currency,
    accountMask,
    bankName,
    merchant,
    balance,
    expenseCategory: classifyExpenseCategory(body, merchant, type === 'credit'),
    paymentMethod,
  };
}

export function extractReminder(
  messageId: string,
  body: string,
  senderName: string,
  timestamp: number
): ParsedReminder | undefined {
  const currency = detectCurrency(body);

  const isTravelAdOrInsurance = /\b(book\s+packages|unable\s+to\s+get|irctctourism|tour\s+package|reasonable\s+rates|insurance\s+certificate|pa\s+insurance|update\s+nominee)\b/i.test(body);

  // 1. Flight reminder
  if (!isTravelAdOrInsurance && /\b(flight|boarding|indigo|air\s?india|vistara|delta|united)\b/i.test(body) && /\b(pnr|flight|boarding|dep|departure)\b/i.test(body)) {
    const pnrMatch = body.match(/\bPNR[:\s#-]*([A-Z0-9]{5,10})\b/i);
    const flightMatch = body.match(/\b([A-Z0-9]{2}\s?-?\d{2,4})\b/);
    const routeMatch = body.match(/\b([A-Z]{3})\s*(?:to|->|-|–)\s*([A-Z]{3})\b/);
    const dateMatch = body.match(/(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:\s+\d{2,4})?(?:,?\s+\d{1,2}:\d{2}\s*(?:AM|PM)?)?)/i);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'flight',
      title: routeMatch ? `Flight ${routeMatch[1]} → ${routeMatch[2]}` : `${senderName} Flight`,
      subtitle: flightMatch ? `Flight ${flightMatch[1]} · ${senderName}` : senderName,
      dueDate: dateMatch ? dateMatch[1] : 'Upcoming',
      dueTimestamp: timestamp + 2 * 24 * 60 * 60 * 1000,
      referenceCode: pnrMatch ? `PNR ${pnrMatch[1].toUpperCase()}` : undefined,
      metaLine: body.match(/(?:Terminal\s*\w+|Gate\s*\w+|Seat\s*\w+)/i)?.[0] || 'Web check-in open',
      completed: false,
    };
  }

  // 2. Train reminder (IRCTC / Amtrak / Eurostar)
  if (!isTravelAdOrInsurance && /\b(train|irctc|coach|berth|amtrak)\b/i.test(body) && /\b(pnr|confirmed|coach|dep|trn:)\b/i.test(body)) {
    const pnrMatch = body.match(/\bPNR[:\s#-]*(\d{8,12}|[A-Z0-9]{6,10})\b/i);
    const trainMatch = body.match(/\bTrain(?:\s+No\.?)?[:\s#-]*(\d{4,6})\b/i);
    const coachMatch = body.match(/\b([A-Z]\d+\s*\/\s*\d+|Coach\s*[A-Z0-9]+)\b/i);
    const dateMatch = body.match(/(\d{1,2}[-\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[-\s]\d{2,4})?)/i);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'train',
      title: trainMatch ? `Train ${trainMatch[1]} Journey` : `${senderName} Train Booking`,
      subtitle: senderName,
      dueDate: dateMatch ? dateMatch[1] : 'Upcoming',
      dueTimestamp: timestamp + 4 * 24 * 60 * 60 * 1000,
      referenceCode: pnrMatch ? `PNR ${pnrMatch[1]}` : undefined,
      metaLine: coachMatch ? `Seat ${coachMatch[1]}` : 'Confirmed ticket',
      completed: false,
    };
  }

  // 3. Bill & e-Mandate payment due reminder (excluding already-paid confirmations)
  const isBillAlreadyPaid =
    /\b(thank\s+you\s+for\s+(?:your\s+)?(?:the\s+)?payment|we\s+have\s+received\s+(?:your\s+)?payment|payment\s+(?:of\s+[^\n]{0,24}\s+)?(?:received|successful|credited|processed|confirmed)|bill\s+(?:has\s+been\s+)?paid|successfully\s+paid|has\s+been\s+paid|paid\s+successfully|auto-?debited\s+successfully|received\s+towards\s+your)\b/i.test(body);
  if (
    !isBillAlreadyPaid &&
    /\b(bill|statement|emi|premium|electricity|broadband|postpaid|credit\s+card|cardholder|e-?mandate|standing\s+instruction|sihub|autopay|auto-?debit|recurring\s+payment)\b/i.test(body) &&
    /\b(due|pay\s+by|last\s+date|due\s+date|before|payable)\b/i.test(body)
  ) {
    const amountMatch = body.match(/(?:₹|Rs\.?|INR\.?|\$|USD|€|EUR|£|GBP)\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i);
    const dateMatch = body.match(/(?:due(?:\s+date|\s+by|\s+on)?|pay\s+by|before)[:\s]*(\d{1,2}[-\s/](?:(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[-\s/]\d{2,4})?|\d{1,2}[-\s/]\d{2,4}))/i);
    const sihubMatch = body.match(/(?:SiHub\s+ID|Mandate\s+ID)[:\s#-]*([A-Za-z0-9-]{4,18})/i);
    const acctMatch = body.match(/(?:a\/c|card|id|no\.?)[:\s#-]*([A-Z0-9*xX]{4,12})/i);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'bill',
      title: `${senderName} Payment Due`,
      subtitle: /\be-?mandate|sihub|standing\s+instruction\b/i.test(body)
        ? 'Credit Card e-Mandate'
        : /\bcredit\s+card|cardholder\b/i.test(body)
        ? 'Credit Card Payment'
        : /\bfiber|broadband\b/i.test(body)
        ? 'Internet Bill'
        : /\belectric|power\b/i.test(body)
        ? 'Electricity Utility'
        : 'Monthly Bill',
      dueDate: dateMatch ? dateMatch[1] : 'Due soon',
      dueTimestamp: timestamp + 3 * 24 * 60 * 60 * 1000,
      amount: amountMatch ? parseAmountNumber(amountMatch[1]) : undefined,
      currency,
      referenceCode: sihubMatch ? `ID ${sihubMatch[1]}` : acctMatch ? `Acct ${acctMatch[1]}` : undefined,
      metaLine: 'Auto-detected from SMS',
      completed: false,
    };
  }

  // 4. Package Delivery & Return Pickup reminder
  if (/\b(out\s+for\s+delivery|arriving\s+today|shipped|dispatched|courier|package|pickup\s+reminder|return\s+pick\s*up)\b/i.test(body)) {
    const trackMatch = body.match(/(?:AWB|Order|Tracking|ID)[:\s#-]*([A-Z0-9-]{5,18})/i);
    const deliveryOtp = body.match(/(?:delivery\s+otp|share\s+otp|pin)[:\s]*(\d{4,6})/i);
    const isPickup = /\b(pickup\s+reminder|return\s+pick\s*up)\b/i.test(body);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'delivery',
      title: isPickup
        ? `${senderName} return pickup`
        : /\bout\s+for\s+delivery\b/i.test(body)
        ? `${senderName} arriving today`
        : `${senderName} shipment`,
      subtitle: deliveryOtp ? `Delivery PIN: ${deliveryOtp[1]}` : isPickup ? 'Return pickup' : 'Package tracking',
      dueDate: /\btoday\b/i.test(body) ? 'Today' : /\btomorrow\b/i.test(body) ? 'Tomorrow' : 'In transit',
      dueTimestamp: timestamp + 8 * 60 * 60 * 1000,
      referenceCode: trackMatch ? `#${trackMatch[1]}` : undefined,
      metaLine: isPickup ? 'Scheduled pickup' : /\bout\s+for\s+delivery\b/i.test(body) ? 'Out for delivery' : 'Shipped',
      completed: false,
    };
  }

  return undefined;
}

export function extractOffer(
  messageId: string,
  body: string,
  senderName: string,
  timestamp: number
): ParsedOffer | undefined {
  const offerSignal = /\b(flat\s+\d+%?|up\s+to\s+\d+%?\s+off|cashback|bonus\s+points|trial\s+points?|black\s+friday|on\s+your\s+next\s+purchase|use\s+code|coupon|voucher|promo\s+code|discount|sale|off\s+on)\b/i;
  if (!offerSignal.test(body)) return undefined;

  // Exclude obvious phishing spam
  if (/\b(lottery|won\s+\$|claim\s+prize|urgent\s+kyc|click\s+bit\.ly|account\s+suspended)\b/i.test(body)) {
    return undefined;
  }

  const codeMatch = body.match(/(?:use\s+code|code|coupon|promo)[:\s-]*([A-Z0-9]{4,14})\b/i);
  const discountMatch = body.match(/(flat\s+(?:₹|Rs\.?|\$)?\s?\d+(?:%|\s*off)?|up\s+to\s+\d+%\s+off|\d+%\s+(?:off|cashback|discount)|(?:₹|Rs\.?|\$)\s?\d+(?:\.\d{1,2})?\s+(?:off|cashback)|\d+\s+(?:bonus|trial|reward)\s+points?)/i);
  const validMatch = body.match(/(?:valid\s+(?:till|until)|till|expires?\s+(?:on)?|ends?)[:\s]*(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)|today|tonight|this\s+weekend)/i);

  const firstSentence = body.split(/[.!]\s+/)[0].slice(0, 88);

  return {
    id: `off-${messageId}`,
    messageId,
    brand: senderName,
    headline: firstSentence,
    code: codeMatch ? codeMatch[1].toUpperCase() : undefined,
    discountText: discountMatch ? discountMatch[1].toUpperCase() : 'Special Offer',
    expiresText: validMatch ? `Valid ${validMatch[1]}` : 'Limited time',
    receivedAt: timestamp,
    body,
  };
}

function classifySenderKind(senderId: string): SenderKind {
  const trimmed = senderId.trim();
  const upper = trimmed.toUpperCase();
  if (upper.endsWith('-P')) return 'trai_promo';
  if (upper.endsWith('-T') || upper.endsWith('-G')) return 'trai_transactional';
  if (upper.endsWith('-S')) return 'trai_service';
  if (/[A-Za-z]/.test(trimmed)) return 'shortcode_or_brand';

  const digits = trimmed.replace(/\D/g, '');
  if (digits.length < 10) return 'shortcode_or_brand';

  let local10: string | null = null;
  if (digits.length === 12 && digits.startsWith('91')) local10 = digits.slice(2);
  else if (digits.length === 11 && digits.startsWith('0')) local10 = digits.slice(1);
  else if (digits.length === 10) local10 = digits;

  if (local10) {
    if (local10.startsWith('140')) return 'trai_promo';
    if (local10.startsWith('160')) return 'trai_transactional';
    if (/^(1800|1860|1900)/.test(local10)) return 'shortcode_or_brand';
    if (/^[6-9]/.test(local10) || (trimmed.startsWith('+') && !trimmed.startsWith('+91'))) {
      return 'personal_number';
    }
    return 'shortcode_or_brand';
  }

  if (trimmed.startsWith('+') && digits.length >= 10 && digits.length <= 15) {
    return 'personal_number';
  }
  return 'shortcode_or_brand';
}

export function classifySmsMessage(
  input: {
    id: string;
    senderId: string;
    senderName?: string;
    body: string;
    timestamp: number;
    direction?: 'incoming' | 'outgoing';
    read?: boolean;
    starred?: boolean;
    simSlot?: SimSlot;
    scheduledFor?: number;
    deliveryStatus?: SmsMessage['deliveryStatus'];
  },
  customRules: CustomRule[] = [],
  options: {
    autoExtractFinance?: boolean;
    autoExtractReminders?: boolean;
    interaction?: SenderInteractionProfile;
  } = {}
): SmsMessage {
  const autoExtractFinance = options.autoExtractFinance ?? true;
  const autoExtractReminders = options.autoExtractReminders ?? true;
  const senderKind = classifySenderKind(input.senderId);
  const trimmedProvidedName = input.senderName?.trim();
  const isSavedContact = Boolean(
    trimmedProvidedName &&
      senderKind === 'personal_number' &&
      trimmedProvidedName !== input.senderId.trim() &&
      /[A-Za-z]/.test(trimmedProvidedName)
  );
  const isKnownBank = BANK_SENDER_PATTERNS.some((b) => b.pattern.test(input.senderId));
  const threadId = normalizeThreadId(input.senderId);
  const senderName = inferSenderDisplayName(input.senderId, input.senderName);
  const direction = input.direction ?? 'incoming';

  const rawOtp = direction === 'incoming' ? extractOtp(input.body, senderName, input.timestamp) : undefined;
  const rawTxn =
    direction === 'incoming' && autoExtractFinance
      ? extractTransaction(input.body, input.senderId, senderName)
      : undefined;
  const rawReminder =
    direction === 'incoming' && autoExtractReminders
      ? extractReminder(input.id, input.body, senderName, input.timestamp)
      : undefined;

  const prediction = smsMlClassifier.classify({
    address: input.senderId,
    normalizedAddress: threadId,
    body: input.body,
    senderKind,
    isSavedContact,
    isKnownBank,
    isOutgoing: direction === 'outgoing',
    hasOtp: Boolean(rawOtp),
    hasTransaction: Boolean(rawTxn),
    hasReminder: Boolean(rawReminder),
    interaction: options.interaction,
  });

  let detectedCategory: SmsCategory = prediction.category;
  const isSpam = detectedCategory === 'spam';
  const otp = isSpam ? undefined : rawOtp;
  const transaction = isSpam ? undefined : rawTxn;
  const reminder = isSpam ? undefined : rawReminder;
  const offer =
    direction === 'incoming' && detectedCategory === 'promotions' && !otp && !transaction && !reminder
      ? extractOffer(input.id, input.body, senderName, input.timestamp)
      : undefined;

  let autoStarred = Boolean(input.starred);

  // Apply user custom rules in order
  for (const rule of customRules) {
    if (!rule.enabled || !rule.keyword.trim()) continue;
    const kw = rule.keyword.toLowerCase();
    const matchSender =
      input.senderId.toLowerCase().includes(kw) || senderName.toLowerCase().includes(kw);
    const matchBody = input.body.toLowerCase().includes(kw);

    const matched =
      (rule.matchField === 'sender' && matchSender) ||
      (rule.matchField === 'body' && matchBody) ||
      (rule.matchField === 'both' && (matchSender || matchBody));

    if (matched) {
      detectedCategory = rule.targetCategory;
      if (rule.autoStar) autoStarred = true;
      break;
    }
  }

  return {
    id: input.id,
    threadId,
    senderId: input.senderId,
    senderName,
    direction,
    body: input.body,
    timestamp: input.timestamp,
    read: input.read ?? direction === 'outgoing',
    starred: autoStarred,
    simSlot: input.simSlot ?? 1,
    scheduledFor: input.scheduledFor,
    deliveryStatus: input.deliveryStatus ?? (direction === 'outgoing' ? 'delivered' : undefined),
    detectedCategory,
    otp,
    transaction,
    reminder,
    offer,
  };
}

export function formatCurrency(amount: number, currency: '₹' | '$' | '€' | '£' = '₹'): string {
  const locale = currency === '₹' ? 'en-IN' : 'en-US';
  const formatted = new Intl.NumberFormat(locale, {
    minimumFractionDigits: amount % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  }).format(amount);
  return `${currency}${formatted}`;
}

export function formatRelativeTime(timestamp: number): string {
  const now = Date.now();
  const diffMs = now - timestamp;
  const diffMin = Math.floor(diffMs / 60000);
  const diffHr = Math.floor(diffMs / 3600000);
  const diffDay = Math.floor(diffMs / 86400000);

  if (diffMs < 0) {
    return new Date(timestamp).toLocaleString([], {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  }
  if (diffMin < 1) return 'Just now';
  if (diffMin < 60) return `${diffMin}m`;
  if (diffHr < 24) {
    return new Date(timestamp).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  }
  if (diffDay === 1) return 'Yesterday';
  if (diffDay < 7) {
    return new Date(timestamp).toLocaleDateString([], { weekday: 'short' });
  }
  return new Date(timestamp).toLocaleDateString([], { month: 'short', day: 'numeric' });
}
