import { SmsCategory } from '../types/sms';

export type SenderKind =
  | 'personal_number'
  | 'trai_promo'
  | 'trai_transactional'
  | 'trai_service'
  | 'shortcode_or_brand';

export interface SenderInteractionProfile {
  normalizedAddress: string;
  incomingCount: number;
  outgoingReplyCount: number;
  readIncomingCount: number;
  starredCount: number;
  dismissedOfferCount: number;
  pinned: boolean;
  muted: boolean;
  blocked: boolean;
  userCategoryOverride?: SmsCategory;
}

export interface MlFeatureInput {
  address: string;
  normalizedAddress: string;
  body: string;
  senderKind: SenderKind;
  isSavedContact: boolean;
  isKnownBank: boolean;
  isOutgoing: boolean;
  hasOtp: boolean;
  hasTransaction: boolean;
  hasReminder: boolean;
  interaction?: SenderInteractionProfile;
}

export interface MlPrediction {
  category: SmsCategory;
  confidence: number;
  scores: Record<SmsCategory, number>;
}

const MODEL_STORAGE_KEY = 'sms_organizer2_ml_model_v1';
const CATEGORIES: SmsCategory[] = ['personal', 'transactions', 'promotions', 'spam'];

const STOP_WORDS = new Set([
  'the', 'and', 'for', 'your', 'you', 'with', 'from', 'this', 'that', 'have', 'has',
  'are', 'was', 'were', 'will', 'can', 'all', 'our', 'not', 'but', 'into', 'been',
  'dear', 'sir', 'madam', 'hello', 'hi', 'please', 'thank', 'thanks', 'regards',
]);

const BASE_FEATURE_WEIGHTS: Record<string, Partial<Record<SmsCategory, number>>> = {
  lottery: { spam: 3.4, promotions: -0.5 },
  jackpot: { spam: 3.4 },
  rummy: { spam: 3.2, promotions: 0.4 },
  teen_patti: { spam: 3.5 },
  casino: { spam: 3.2 },
  betting: { spam: 3.2 },
  free_spins: { spam: 3.0 },
  real_cash: { spam: 2.6, promotions: 0.5 },
  lucky_draw: { spam: 3.0 },
  claim_prize: { spam: 3.6 },
  kyc_expired: { spam: 3.8 },
  kyc_suspended: { spam: 3.8 },
  kyc_blocked: { spam: 3.8 },
  pan_immediately: { spam: 3.6 },
  be_blocked: { spam: 2.8 },
  be_suspended: { spam: 2.6 },
  be_disconnected: { spam: 2.8 },
  work_from: { spam: 2.2 },
  part_time: { spam: 2.3 },
  earn_daily: { spam: 3.2 },
  per_day: { spam: 1.8 },
  without_cibil: { spam: 3.5 },
  low_cibil: { spam: 3.2 },
  sure_shot: { spam: 3.4, transactions: -1.5 },
  stoploss: { spam: 3.4, transactions: -1.5 },
  nse_cash: { spam: 3.2, transactions: -1.2 },
  intraday_tips: { spam: 3.2 },
  stock_tips: { spam: 3.0 },
  instant_loan: { spam: 2.1, promotions: 1.2 },
  personal_loan: { promotions: 1.8, spam: 1.2 },
  pre_approved: { promotions: 2.2, spam: 1.1, transactions: -1.2 },
  congratulations: { spam: 1.5, promotions: 1.3 },
  won: { spam: 1.8, promotions: 0.7 },
  unclaimed: { spam: 2.5 },
  spam: { spam: 4.5 },

  discount: { promotions: 2.4, transactions: -0.4 },
  coupon: { promotions: 2.5, transactions: -0.5 },
  voucher: { promotions: 2.2 },
  promo: { promotions: 2.4 },
  sale: { promotions: 2.0 },
  mega_sale: { promotions: 2.9 },
  flash_sale: { promotions: 2.9 },
  festive_sale: { promotions: 2.9 },
  black_friday: { promotions: 2.8, transactions: -1.0 },
  trial_point: { promotions: 2.8, transactions: -1.0 },
  trial_points: { promotions: 2.8, transactions: -1.0 },
  bonus_points: { promotions: 2.8, transactions: -1.0 },
  reward_points: { promotions: 2.2, transactions: -0.6 },
  next_purchase: { promotions: 2.6, transactions: -1.2 },
  limited_drop: { promotions: 2.5, transactions: -0.8 },
  book_packages: { promotions: 3.4, transactions: -2.2 },
  reasonable_rates: { promotions: 2.6, transactions: -1.5 },
  irctctourism: { promotions: 3.5, transactions: -2.5 },
  try_now: { promotions: 2.3 },
  shop_now: { promotions: 2.7 },
  order_now: { promotions: 2.4 },
  buy_now: { promotions: 2.5 },
  book_now: { promotions: 2.2 },
  apply_now: { promotions: 2.4, spam: 0.6 },
  use_code: { promotions: 2.8, transactions: -0.6 },
  flat: { promotions: 1.4 },
  cashback: { promotions: 1.9 },
  exclusive: { promotions: 1.8 },
  limited_period: { promotions: 2.4 },
  limited_time: { promotions: 2.3 },
  hurry: { promotions: 2.1, spam: 0.4 },
  unsubscribe: { promotions: 2.7 },
  reply_stop: { promotions: 2.6 },
  opt_out: { promotions: 2.5 },
  offer: { promotions: 1.6 },
  deals: { promotions: 1.9 },

  debited: { transactions: 3.4, promotions: -1.5, spam: -1.5 },
  credited: { transactions: 3.3, promotions: -1.2, spam: -1.2 },
  withdrawn: { transactions: 3.2 },
  deducted: { transactions: 2.8 },
  upi: { transactions: 2.6 },
  vpa: { transactions: 2.5 },
  neft: { transactions: 3.0 },
  imps: { transactions: 3.0 },
  rtgs: { transactions: 3.0 },
  avl_bal: { transactions: 3.2 },
  available_balance: { transactions: 3.2 },
  wallet_balance: { transactions: 3.0 },
  balance: { transactions: 1.9 },
  statement: { transactions: 2.3 },
  invoice: { transactions: 2.4 },
  receipt: { transactions: 2.3 },
  otp: { transactions: 3.4, promotions: -1.5 },
  verification_code: { transactions: 3.5, promotions: -1.5 },
  confirmation_pin: { transactions: 3.2 },
  passcode: { transactions: 3.0 },
  autopay: { transactions: 2.8, promotions: -1.4 },
  mandate: { transactions: 3.0, promotions: -1.5 },
  e_mandate: { transactions: 3.6, promotions: -2.0 },
  sihub: { transactions: 3.6, promotions: -2.0 },
  cardholder: { transactions: 2.8, promotions: -1.4 },
  card_ending: { transactions: 3.2, promotions: -1.8 },
  payment_due: { transactions: 3.2, promotions: -1.6 },
  due_on: { transactions: 2.8, promotions: -1.5 },
  be_processed: { transactions: 2.2, promotions: -1.0 },
  your_approval: { transactions: 2.4, promotions: -1.2 },
  standing_instruction: { transactions: 3.2, promotions: -1.6 },
  broking_debit: { transactions: 3.2 },
  traded_value: { transactions: 3.8, promotions: -1.8 },
  stock_exchange: { transactions: 3.2, promotions: -1.2 },
  cibil: { transactions: 3.8, promotions: -1.8 },
  credit_score: { transactions: 2.8, promotions: -1.0 },
  prescription: { transactions: 3.4, promotions: -1.5 },
  pickup_reminder: { transactions: 3.6, promotions: -1.8 },
  return_pick: { transactions: 3.0, promotions: -1.2 },
  paypal: { transactions: 3.2, promotions: -1.5 },
  kyc: { transactions: 2.4, promotions: -0.8 },
  account_confirmation: { transactions: 3.4, promotions: -1.5 },
  demat: { transactions: 2.8 },
  cdsl: { transactions: 3.0 },
  nsdl: { transactions: 3.0 },
  shipment: { transactions: 2.8 },
  dispatched: { transactions: 2.7 },
  delivered: { transactions: 2.5 },
  parcel: { transactions: 2.6 },
  pnr: { transactions: 3.1 },
  flight: { transactions: 2.3 },
  boarding: { transactions: 2.6 },
  irctc: { transactions: 3.0 },
  pucc: { transactions: 3.0 },
  fastag: { transactions: 2.9 },

  call_me: { personal: 2.4, promotions: -1.0 },
  reached: { personal: 2.1 },
  dinner: { personal: 2.2 },
  lunch: { personal: 2.2 },
  sorry: { personal: 1.8 },
  okay: { personal: 2.2 },
  coming: { personal: 1.9 },
  happy_birthday: { personal: 2.8 },
};

interface SerializedModel {
  trainedExamples: number;
  tokenCounts: Record<SmsCategory, Record<string, number>>;
  senderWeights: Record<string, Partial<Record<SmsCategory, number>>>;
}

class WebSmsMlClassifier {
  private tokenCounts: Record<SmsCategory, Record<string, number>> = {
    personal: {},
    transactions: {},
    promotions: {},
    spam: {},
  };

  private classTokenTotals: Record<SmsCategory, number> = {
    personal: 0,
    transactions: 0,
    promotions: 0,
    spam: 0,
  };

  private senderWeights: Record<string, Partial<Record<SmsCategory, number>>> = {};
  private trainedExamples = 0;

  constructor() {
    this.load();
  }

  private tokenize(text: string): string[] {
    const raw = text
      .toLowerCase()
      .replace(/https?:\/\/\S+/g, ' __url__ ')
      .replace(/[^a-z0-9₹$%]+/g, ' ')
      .trim()
      .split(/\s+/)
      .filter((w) => w.length >= 2 && !STOP_WORDS.has(w) && !/^\d+$/.test(w));

    const out = [...raw];
    for (let i = 0; i < raw.length - 1; i++) {
      out.push(`${raw[i]}_${raw[i + 1]}`);
    }
    return out;
  }

  public trainOnExample(
    normalizedAddress: string,
    body: string,
    category: SmsCategory,
    weight = 2.5
  ): void {
    const tokens = this.tokenize(body).slice(0, 60);
    for (const tok of tokens) {
      this.tokenCounts[category][tok] = (this.tokenCounts[category][tok] || 0) + weight;
      this.classTokenTotals[category] += weight;
    }
    if (normalizedAddress) {
      if (!this.senderWeights[normalizedAddress]) this.senderWeights[normalizedAddress] = {};
      this.senderWeights[normalizedAddress][category] =
        (this.senderWeights[normalizedAddress][category] || 0) + weight;
    }
    this.trainedExamples++;
    this.save();
  }

  public isAutomatedVerificationPayload(body: string): boolean {
    const trimmed = body.trim();
    if (!trimmed) return false;
    if (
      /\b(simbind\w*|hdfcupi|hdfcwc[a-z0-9]{8,}|hdfcmbc\w*|cdslmb\w*|janprod|mycrd|credupi|yesprodupi|godigital|mbactivate|upireg|mbprod|mobverify|simverify|devverify|iciciupi|axisupi|sbiupi|kotakupi|bhimupi|paytmupi|phonepeupi|gpay\s+verif)\b/i.test(
        trimmed
      ) ||
      /(?:do\s+not\s+(?:edit|modify|alter|delete|change|copy|forward|share)(?:\s+(?:or\s+)?(?:edit|modify|alter|delete|change|copy|forward|share)){0,3}\s+(?:this\s+)?(?:sms|message)|(?:device|sim|mobile\s+number)\s+(?:binding|verification)\s+(?:sms|code|token|message|request))/i.test(
        trimmed
      )
    ) {
      return true;
    }

    const withoutUrls = trimmed.replace(/https?:\/\/\S+|www\.\S+/gi, ' ');
    if (/^\s*[A-Z][A-Z0-9_-]{2,16}(?:\s+|\r?\n)[A-Za-z0-9+/=_#*:.%$!&?()@^~-]{14,}/.test(withoutUrls)) {
      const secondToken = withoutUrls.trim().split(/\s+/)[1] || '';
      const digits = (secondToken.match(/\d/g) || []).length;
      const letters = (secondToken.match(/[A-Za-z]/g) || []).length;
      if (digits >= 3 && letters >= 3) return true;
    }

    const tokens = withoutUrls.match(/[A-Za-z0-9+/=_#*:.%$!&?()@^~-]{20,}/g) || [];
    for (const token of tokens) {
      const digits = (token.match(/\d/g) || []).length;
      const upper = (token.match(/[A-Z]/g) || []).length;
      const lower = (token.match(/[a-z]/g) || []).length;
      const letters = upper + lower;
      const encodedSymbols = (token.match(/[+/=#*_%$!&?().]/g) || []).length;
      if (digits >= 4 && letters >= 4) {
        if (encodedSymbols >= 1) return true;
        if (upper >= 3 && lower >= 3 && token.length >= 20) return true;
        if (token.length >= 24 && digits >= 6 && letters >= 6) return true;
      }
    }
    return false;
  }

  public classify(input: MlFeatureInput): MlPrediction {
    if (input.interaction?.blocked) {
      return {
        category: 'spam',
        confidence: 0.99,
        scores: { personal: 0, transactions: 0, promotions: 0.01, spam: 0.99 },
      };
    }
    const explicitSpamTag =
      /(?:^|\s|\[|\()(?:suspected\s+spam|potential\s+spam|likely\s+spam|spam\s+alert|spam\b|\[spam\]|spam:)/i.test(
        input.body
      ) || /\b(spam|scam|fraud|loanbot|betting|rummy|casino)\b/i.test(input.address);
    if (!input.isOutgoing && !input.isSavedContact && !input.interaction?.userCategoryOverride && explicitSpamTag) {
      return {
        category: 'spam',
        confidence: 0.99,
        scores: { personal: 0, transactions: 0, promotions: 0.01, spam: 0.99 },
      };
    }
    const isAutoVerification = this.isAutomatedVerificationPayload(input.body);
    if (isAutoVerification && input.interaction?.userCategoryOverride !== 'personal') {
      return {
        category: 'transactions',
        confidence: 0.98,
        scores: { personal: 0.006, transactions: 0.98, promotions: 0.006, spam: 0.006 },
      };
    }
    if (input.isOutgoing) {
      const cat: SmsCategory =
        (input.senderKind === 'personal_number' || input.isSavedContact) && !isAutoVerification
          ? 'personal'
          : 'transactions';
      return {
        category: cat,
        confidence: 0.98,
        scores: {
          personal: cat === 'personal' ? 0.98 : 0.006,
          transactions: cat === 'transactions' ? 0.98 : 0.006,
          promotions: 0.006,
          spam: 0.006,
        },
      };
    }

    const logits: Record<SmsCategory, number> = {
      personal: -0.25,
      transactions: 0,
      promotions: 0,
      spam: -0.65,
    };

    // 1. Sender identity features
    switch (input.senderKind) {
      case 'personal_number':
        logits.personal += input.isSavedContact ? 4.6 : 2.2;
        logits.promotions += input.isSavedContact ? -2.4 : -0.4;
        logits.spam += input.isSavedContact ? -3.5 : 0.15;
        break;
      case 'trai_transactional':
        logits.transactions += 3.2;
        logits.promotions -= 1.2;
        logits.spam -= 1.8;
        break;
      case 'trai_promo':
        logits.promotions += 3.1;
        logits.transactions -= 1.5;
        logits.spam += 0.45;
        break;
      case 'trai_service':
        logits.transactions += 1.1;
        logits.promotions += 0.9;
        logits.spam -= 0.8;
        break;
      case 'shortcode_or_brand':
        logits.promotions += 1.1;
        logits.transactions += 0.85;
        logits.spam -= 0.2;
        break;
    }

    if (input.isKnownBank) {
      logits.transactions += 2.1;
      logits.spam -= 1.4;
    }
    if (/\b(spam|scam|fraud|loanbot|betting|rummy|casino)\b/i.test(input.address)) {
      logits.spam += 6.5;
    }

    // 2. Keyword, bigram, and structural features
    if (input.hasOtp) {
      logits.transactions += 4.4;
      logits.promotions -= 2.5;
      logits.spam -= 2.0;
    }
    if (input.hasTransaction) {
      logits.transactions += 4.8;
      logits.promotions -= 2.2;
      logits.spam -= 2.2;
    }
    if (input.hasReminder) {
      logits.transactions += 3.6;
      logits.promotions -= 1.8;
    }

    if (
      /(?:^|\s|\[|\()(?:suspected\s+spam|potential\s+spam|likely\s+spam|spam\s+alert|spam\b|\[spam\]|spam:)/i.test(
        input.body
      )
    ) {
      logits.spam += 7.0;
    }
    if (
      /\b(buy\s+\d+\s+qty\b|nse\s+cash\s+above|target\s+sure\s+shot|stoploss\s+(?:rs\.?|₹)?\s*\d+|sure\s+shot\s+(?:rs\.?|₹|target|tips))\b/i.test(
        input.body
      )
    ) {
      logits.spam += 6.2;
      logits.transactions -= 2.5;
      logits.promotions -= 1.5;
    }

    const tokens = Array.from(new Set(this.tokenize(input.body)));
    for (const tok of tokens) {
      const weights = BASE_FEATURE_WEIGHTS[tok];
      if (!weights) continue;
      for (const cat of CATEGORIES) {
        if (weights[cat]) logits[cat] += weights[cat]!;
      }
    }

    const hasUrl = /(https?:\/\/|www\.)/i.test(input.body);
    const hasShortLink = /\b(bit\.ly|tinyurl\.com|t\.ly|rb\.gy|cutt\.ly|wa\.me)\//i.test(input.body);
    const hasPercent = input.body.includes('%');
    const hasCurrency = /(?:₹|Rs\.?|INR\.?|\$|USD|€|£)\s*[0-9]/i.test(input.body);

    if (hasUrl) {
      logits.promotions += 0.85;
      logits.personal += input.isSavedContact ? -0.1 : -1.1;
      if (input.senderKind === 'personal_number' && !input.isSavedContact) {
        logits.spam += 0.9;
        if (
          hasCurrency &&
          !input.hasOtp &&
          !input.hasTransaction &&
          !input.hasReminder &&
          (input.interaction?.outgoingReplyCount || 0) === 0
        ) {
          logits.spam += 3.8;
          logits.promotions -= 1.5;
          logits.personal -= 2.0;
        }
      }
    }
    if (hasShortLink && !input.isSavedContact && !input.isKnownBank && input.senderKind !== 'trai_transactional') {
      logits.spam += 2.2;
    }
    if (hasPercent) {
      logits.promotions += 1.35;
      logits.personal -= 0.8;
    }
    if (hasCurrency && !input.hasTransaction && !input.hasReminder) {
      logits.promotions += 0.55;
      logits.transactions += 0.35;
    }
    if (
      input.body.length > 0 &&
      input.body.length <= 65 &&
      !hasUrl &&
      !hasPercent &&
      !hasCurrency &&
      input.senderKind === 'personal_number'
    ) {
      logits.personal += 1.4;
    }

    // 3. Historical interaction signals
    const p = input.interaction;
    if (p) {
      if (p.outgoingReplyCount > 0 && p.incomingCount > 0) {
        const boost = Math.min(4.2, 1.8 + Math.log(p.outgoingReplyCount + 1));
        if (input.senderKind === 'personal_number' || input.isSavedContact) {
          logits.personal += boost;
        } else {
          logits.transactions += 1.2;
        }
        logits.spam -= 3.5;
        logits.promotions -= 2.0;
      }
      if (p.incomingCount >= 4 && p.outgoingReplyCount === 0) {
        const readRatio = p.readIncomingCount / p.incomingCount;
        if (readRatio < 0.25) {
          logits.promotions += 1.4;
          logits.spam += 0.85;
          logits.personal -= 1.5;
        }
      }
      if (p.starredCount > 0) {
        logits.spam -= 2.6;
        logits.promotions -= 0.8;
      }
      if (p.pinned) logits.spam -= 3.0;
      if (p.muted) {
        logits.promotions += 0.9;
        logits.spam += 0.4;
      }
      if (p.dismissedOfferCount > 0) logits.promotions += 1.5;
      if (p.userCategoryOverride) logits[p.userCategoryOverride] += 5.5;
    }

    // 4. Online-learned Naive Bayes & sender affinity
    if (this.trainedExamples > 0) {
      const sWeights = this.senderWeights[input.normalizedAddress];
      if (sWeights) {
        const total = Math.max(
          1,
          CATEGORIES.reduce((acc, c) => acc + (sWeights[c] || 0), 0)
        );
        for (const cat of CATEGORIES) {
          if (sWeights[cat]) logits[cat] += (sWeights[cat]! / total) * 2.8;
        }
      }

      const vocabSet = new Set<string>();
      for (const cat of CATEGORIES) {
        for (const k of Object.keys(this.tokenCounts[cat])) vocabSet.add(k);
      }
      const vocabSize = Math.max(1, vocabSet.size);
      const nbScale = Math.max(0.15, Math.min(0.85, this.trainedExamples / 12));
      const slice = tokens.slice(0, 40);

      if (slice.length > 0) {
        const nbRaw: Record<SmsCategory, number> = {
          personal: 0,
          transactions: 0,
          promotions: 0,
          spam: 0,
        };
        for (const cat of CATEGORIES) {
          let sum = 0;
          for (const tok of slice) {
            const cnt = this.tokenCounts[cat][tok] || 0;
            sum += Math.log((cnt + 1) / (this.classTokenTotals[cat] + vocabSize));
          }
          nbRaw[cat] = sum / slice.length;
        }
        const mean = (nbRaw.personal + nbRaw.transactions + nbRaw.promotions + nbRaw.spam) / 4;
        for (const cat of CATEGORIES) {
          logits[cat] += (nbRaw[cat] - mean) * nbScale * 2.0;
        }
      }
    }

    // Non-personal shortcodes cannot win Personal unless explicitly overridden
    const isHuman = input.senderKind === 'personal_number' || input.isSavedContact;
    if (!isHuman && input.interaction?.userCategoryOverride !== 'personal') {
      logits.personal -= 9.0;
    }

    // Softmax
    const maxLogit = Math.max(logits.personal, logits.transactions, logits.promotions, logits.spam);
    const exps: Record<SmsCategory, number> = {
      personal: Math.exp(Math.max(-30, Math.min(30, logits.personal - maxLogit))),
      transactions: Math.exp(Math.max(-30, Math.min(30, logits.transactions - maxLogit))),
      promotions: Math.exp(Math.max(-30, Math.min(30, logits.promotions - maxLogit))),
      spam: Math.exp(Math.max(-30, Math.min(30, logits.spam - maxLogit))),
    };
    const sum = Math.max(1e-9, exps.personal + exps.transactions + exps.promotions + exps.spam);
    const scores: Record<SmsCategory, number> = {
      personal: exps.personal / sum,
      transactions: exps.transactions / sum,
      promotions: exps.promotions / sum,
      spam: exps.spam / sum,
    };

    let best: SmsCategory = 'transactions';
    let bestScore = -1;
    for (const cat of CATEGORIES) {
      if (scores[cat] > bestScore) {
        bestScore = scores[cat];
        best = cat;
      }
    }

    return { category: best, confidence: bestScore, scores };
  }

  private save(): void {
    try {
      const payload: SerializedModel = {
        trainedExamples: this.trainedExamples,
        tokenCounts: this.tokenCounts,
        senderWeights: this.senderWeights,
      };
      localStorage.setItem(MODEL_STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Safe ignore
    }
  }

  private load(): void {
    try {
      const raw = localStorage.getItem(MODEL_STORAGE_KEY);
      if (!raw) return;
      const parsed = JSON.parse(raw) as Partial<SerializedModel>;
      this.trainedExamples = parsed.trainedExamples || 0;
      if (parsed.tokenCounts) {
        for (const cat of CATEGORIES) {
          this.tokenCounts[cat] = parsed.tokenCounts[cat] || {};
          this.classTokenTotals[cat] = Object.values(this.tokenCounts[cat]).reduce(
            (a, b) => a + b,
            0
          );
        }
      }
      if (parsed.senderWeights) {
        this.senderWeights = parsed.senderWeights;
      }
    } catch {
      // Safe ignore
    }
  }
}

export const smsMlClassifier = new WebSmsMlClassifier();
