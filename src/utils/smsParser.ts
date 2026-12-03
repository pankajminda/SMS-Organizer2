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

const BANK_SENDER_PATTERNS: Array<{ pattern: RegExp; name: string }> = [
  { pattern: /HDFC/i, name: 'HDFC Bank' },
  { pattern: /ICICI/i, name: 'ICICI Bank' },
  { pattern: /SBI/i, name: 'State Bank of India' },
  { pattern: /AXIS/i, name: 'Axis Bank' },
  { pattern: /KOTAK/i, name: 'Kotak Mahindra Bank' },
  { pattern: /AMEX/i, name: 'American Express' },
  { pattern: /CHASE/i, name: 'Chase Bank' },
  { pattern: /CITI/i, name: 'Citibank' },
  { pattern: /HSBC/i, name: 'HSBC' },
  { pattern: /PAYTM/i, name: 'Paytm Wallet' },
  { pattern: /GPAY|GOOGLE/i, name: 'Google Pay' },
  { pattern: /PHONEPE/i, name: 'PhonePe' },
];

const AVATAR_TONES = [
  'bg-blue-600 text-white dark:bg-blue-500',
  'bg-slate-700 text-white dark:bg-slate-600',
  'bg-sky-700 text-white dark:bg-sky-600',
  'bg-amber-700 text-white dark:bg-amber-600',
  'bg-indigo-700 text-white dark:bg-indigo-600',
  'bg-rose-700 text-white dark:bg-rose-600',
  'bg-emerald-700 text-white dark:bg-emerald-600',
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
  if (/(?:₹|\bRs\.?|\bINR\b)/i.test(text)) return '₹';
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

export function extractOtp(body: string, senderName: string, timestamp: number): ParsedOtp | undefined {
  const otpKeywordRegex = /\b(otp|one[\s-]?time[\s-]?password|verification\s?code|security\s?code|passcode|login\s?code|auth\s?code|pin\s?for|code\s?is)\b/i;
  if (!otpKeywordRegex.test(body)) return undefined;

  // Match 4 to 8 digit codes near OTP context, avoiding currency amounts or dates
  const explicitMatch =
    body.match(/(?:otp|code|passcode|pin)(?:\s+is|\s*[:#-])?\s*(\d{4,8})\b/i) ||
    body.match(/\b(\d{4,8})\b(?=\s+(?:is\s+your|as\s+your|for\s+verifying|valid\s+for))/i) ||
    body.match(/\b(\d{6})\b/) ||
    body.match(/\b(\d{4,5})\b/);

  if (!explicitMatch) return undefined;

  const minMatch = body.match(/valid\s+(?:for\s+)?(\d+)\s*(min|minute|mins|minutes)/i);
  const mins = minMatch ? parseInt(minMatch[1], 10) : 10;

  return {
    code: explicitMatch[1],
    service: senderName,
    expiresAt: timestamp + mins * 60 * 1000,
  };
}

export function extractTransaction(
  body: string,
  senderId: string,
  senderName: string
): ParsedTransaction | undefined {
  // Don't treat pure promo / loan offers / bill-due reminders (without debit/credit) as completed transactions
  const isPromoOffer = /\b(get\s+up\s+to|cashback\s+offer|pre-approved|apply\s+now|use\s+code|flat\s+\d+%?\s+off|win\s+up\s+to)\b/i.test(body);
  if (isPromoOffer) return undefined;

  const isDebit = /\b(debited|spent|paid|deducted|withdrawn|charged|purchase|sent\s+(?:rs|inr|₹|\$)|txn\s+of)\b/i.test(body);
  const isCredit = /\b(credited|received|deposited|refund(?:ed)?|salary\s+credited|cashback\s+credited)\b/i.test(body);
  if (!isDebit && !isCredit) return undefined;

  // Ignore "bill due" notices unless "paid" is present
  if (/\b(bill\s+of|statement\s+generated|total\s+due|min\s+due)\b/i.test(body) && !/\b(paid|debited|received)\b/i.test(body)) {
    return undefined;
  }

  const currency = detectCurrency(body);
  const amountRegex = /(?:₹|Rs\.?|INR|\$|USD|€|EUR|£|GBP)\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i;
  const amountMatch = body.match(amountRegex);
  if (!amountMatch) return undefined;

  const amount = parseAmountNumber(amountMatch[1]);
  if (amount <= 0) return undefined;

  const balanceMatch = body.match(
    /(?:avl\.?\s*bal|avail(?:able)?\s*bal(?:ance)?|bal(?:ance)?(?:\s*is)?|closing\s*bal)[:\s]*(?:₹|Rs\.?|INR|\$|USD|€|£)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i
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

  // 1. Flight reminder
  if (/\b(flight|boarding|indigo|air\s?india|vistara|delta|united|pnr)\b/i.test(body) && /\b(pnr|flight|boarding|dep|departure)\b/i.test(body)) {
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
  if (/\b(train|irctc|coach|berth|amtrak)\b/i.test(body) && /\b(pnr|confirmed|coach|dep)\b/i.test(body)) {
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

  // 3. Bill due reminder
  if (/\b(bill|statement|emi|premium|electricity|broadband|postpaid|credit\s+card)\b/i.test(body) && /\b(due|pay\s+by|last\s+date|due\s+date|before)\b/i.test(body)) {
    const amountMatch = body.match(/(?:₹|Rs\.?|INR|\$|USD|€|£)\s*([0-9][0-9,]*(?:\.\d{1,2})?)/i);
    const dateMatch = body.match(/(?:due(?:\s+date|\s+by|\s+on)?|pay\s+by|before)[:\s]*(\d{1,2}[-\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[-\s]\d{2,4})?|\d{1,2}\/\d{1,2}\/\d{2,4})/i);
    const acctMatch = body.match(/(?:a\/c|card|id|no\.?)[:\s#-]*([A-Z0-9*xX]{4,12})/i);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'bill',
      title: `${senderName} Bill Due`,
      subtitle: /\bcredit\s+card\b/i.test(body) ? 'Credit Card Statement' : /\bfiber|broadband\b/i.test(body) ? 'Internet Bill' : /\belectric|power\b/i.test(body) ? 'Electricity Utility' : 'Monthly Bill',
      dueDate: dateMatch ? dateMatch[1] : 'Due soon',
      dueTimestamp: timestamp + 3 * 24 * 60 * 60 * 1000,
      amount: amountMatch ? parseAmountNumber(amountMatch[1]) : undefined,
      currency,
      referenceCode: acctMatch ? `Acct ${acctMatch[1]}` : undefined,
      metaLine: 'Auto-detected from SMS',
      completed: false,
    };
  }

  // 4. Package Delivery reminder
  if (/\b(out\s+for\s+delivery|arriving\s+today|shipped|dispatched|courier|package)\b/i.test(body)) {
    const trackMatch = body.match(/(?:AWB|Order|Tracking|ID)[:\s#-]*([A-Z0-9-]{5,18})/i);
    const deliveryOtp = body.match(/(?:delivery\s+otp|share\s+otp|pin)[:\s]*(\d{4,6})/i);

    return {
      id: `rem-${messageId}`,
      messageId,
      type: 'delivery',
      title: /\bout\s+for\s+delivery\b/i.test(body) ? `${senderName} arriving today` : `${senderName} shipment`,
      subtitle: deliveryOtp ? `Delivery PIN: ${deliveryOtp[1]}` : 'Package tracking',
      dueDate: /\btoday\b/i.test(body) ? 'Today' : 'In transit',
      dueTimestamp: timestamp + 8 * 60 * 60 * 1000,
      referenceCode: trackMatch ? `#${trackMatch[1]}` : undefined,
      metaLine: /\bout\s+for\s+delivery\b/i.test(body) ? 'Out for delivery' : 'Shipped',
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
  const offerSignal = /\b(flat\s+\d+%?|up\s+to\s+\d+%?\s+off|cashback|use\s+code|coupon|voucher|promo\s+code|discount|sale|off\s+on)\b/i;
  if (!offerSignal.test(body)) return undefined;

  // Exclude obvious phishing spam
  if (/\b(lottery|won\s+\$|claim\s+prize|urgent\s+kyc|click\s+bit\.ly|account\s+suspended)\b/i.test(body)) {
    return undefined;
  }

  const codeMatch = body.match(/(?:use\s+code|code|coupon|promo)[:\s-]*([A-Z0-9]{4,14})\b/i);
  const discountMatch = body.match(/(flat\s+(?:₹|Rs\.?|\$)?\s?\d+(?:%|\s*off)?|up\s+to\s+\d+%\s+off|\d+%\s+(?:off|cashback|discount)|(?:₹|Rs\.?|\$)\s?\d+\s+(?:off|cashback))/i);
  const validMatch = body.match(/(?:valid\s+(?:till|until)|expires?\s+(?:on)?|ends?)[:\s]*(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)|today|tonight|this\s+weekend)/i);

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

export function detectSpam(body: string, senderId: string): boolean {
  const spamPatterns = [
    /\b(congratulations!?\s+you\s+(?:have\s+)?won|lottery|jackpot|claim\s+your\s+prize)\b/i,
    /\b(kyc\s+(?:expired|suspended|blocked)|account\s+will\s+be\s+blocked\s+today|update\s+pan\s+immediately)\b/i,
    /\b(earn\s+(?:₹|rs\.?|\$)?\s*\d{4,6}\s*(?:daily|per\s+day|from\s+home)|part[\s-]?time\s+job\s+whatsapp)\b/i,
    /\b(instant\s+loan\s+without\s+cibil|100%\s+guaranteed\s+stock\s+tips)\b/i,
  ];
  if (spamPatterns.some((p) => p.test(body))) return true;
  if (/SPAM|SCAM|LOANBOT/i.test(senderId)) return true;
  return false;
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
    deliveryStatus?: 'sent' | 'delivered' | 'scheduled';
  },
  customRules: CustomRule[] = [],
  options: { autoExtractFinance?: boolean; autoExtractReminders?: boolean } = {}
): SmsMessage {
  const autoExtractFinance = options.autoExtractFinance ?? true;
  const autoExtractReminders = options.autoExtractReminders ?? true;
  const threadId = normalizeThreadId(input.senderId);
  const senderName = inferSenderDisplayName(input.senderId, input.senderName);
  const direction = input.direction ?? 'incoming';

  const otp = direction === 'incoming' ? extractOtp(input.body, senderName, input.timestamp) : undefined;
  const transaction =
    direction === 'incoming' && autoExtractFinance
      ? extractTransaction(input.body, input.senderId, senderName)
      : undefined;
  const reminder =
    direction === 'incoming' && autoExtractReminders
      ? extractReminder(input.id, input.body, senderName, input.timestamp)
      : undefined;
  const offer = direction === 'incoming' ? extractOffer(input.id, input.body, senderName, input.timestamp) : undefined;
  const isSpam = direction === 'incoming' ? detectSpam(input.body, input.senderId) : false;

  // Determine base category
  let detectedCategory: SmsCategory = 'personal';
  const looksLikeShortcode = !/^\+?\d[\d\s()-]{6,}$/.test(input.senderId.trim());

  if (isSpam) {
    detectedCategory = 'spam';
  } else if (transaction || otp || reminder) {
    detectedCategory = 'transactions';
  } else if (offer || /\b(sale|offer|discount|unsubscribe|reply\s+stop|shop\s+now|limited\s+period|promo)\b/i.test(input.body)) {
    detectedCategory = 'promotions';
  } else if (looksLikeShortcode && direction === 'incoming') {
    // Non-phone-number sender IDs default to transactions if alert-like, otherwise promotions
    detectedCategory = /\b(order|delivery|account|statement|booked|alert|receipt|verified)\b/i.test(input.body)
      ? 'transactions'
      : 'promotions';
  } else {
    detectedCategory = 'personal';
  }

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
