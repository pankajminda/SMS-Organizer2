import { CleanupSettings, CustomRule, SmsMessage, ThreadMeta } from '../types/sms';
import { classifySmsMessage, normalizeThreadId, pickAvatarTone } from '../utils/smsParser';

const HOUR = 3600 * 1000;
const DAY = 24 * HOUR;

export const DEFAULT_CLEANUP_SETTINGS: CleanupSettings = {
  autoDeleteOtpAfter24h: false,
  batterySaverMode: true,
  hideSensitiveOnLockScreen: false,
  proactiveReminderAlerts: true,
  autoBackupFrequency: 'Weekly',
  otpRetentionDays: 3,
  promoRetentionDays: 15,
  spamRetentionDays: 7,
  autoExtractFinance: true,
  autoExtractReminders: true,
  showOtpBanner: true,
  defaultSim: 1,
  sim1Label: 'SIM 1 · Personal',
  sim2Label: 'SIM 2 · Work',
};

export const DEFAULT_CUSTOM_RULES: CustomRule[] = [
  {
    id: 'rule-rent',
    name: 'Highlight Rent & Society Bills',
    matchField: 'body',
    keyword: 'maintenance',
    targetCategory: 'transactions',
    autoStar: true,
    enabled: true,
  },
  {
    id: 'rule-school',
    name: 'Keep Family & Doctor Personal',
    matchField: 'sender',
    keyword: 'Clinic',
    targetCategory: 'personal',
    autoStar: false,
    enabled: true,
  },
];

export interface SimulationPreset {
  id: string;
  label: string;
  senderId: string;
  senderName: string;
  body: string;
}

export const SIMULATION_PRESETS: SimulationPreset[] = [
  {
    id: 'sim-otp',
    label: 'Bank Login OTP',
    senderId: 'AD-HDFCBK',
    senderName: 'HDFC Bank',
    body: '749218 is your OTP for HDFC Bank NetBanking login. Valid for 5 minutes. Do not share this code with anyone.',
  },
  {
    id: 'sim-upi',
    label: 'UPI Spend Alert',
    senderId: 'AX-HDFCBK',
    senderName: 'HDFC Bank',
    body: 'Rs. 645.00 debited from A/c XX4821 on 02-Dec via UPI to Blue Tokai Coffee Roasters. Ref 63382910421. Avl Bal: Rs. 1,42,195.50.',
  },
  {
    id: 'sim-flight',
    label: 'Flight Boarding Pass',
    senderId: 'JD-INDIGO',
    senderName: 'IndiGo Airlines',
    body: 'Boarding alert: Flight 6E 2418 BLR to DEL on 05 Dec, 07:15 AM. PNR: K7M9QP. Terminal 1, Gate 14, Seat 12A. Reach 90 mins prior.',
  },
  {
    id: 'sim-bill',
    label: 'Credit Card Bill Due',
    senderId: 'VM-ICICIB',
    senderName: 'ICICI Bank',
    body: 'Your ICICI Coral Credit Card XX9014 statement generated. Total bill of Rs. 18,450.00 is due by 12 Dec 2026. Pay early to avoid late fee.',
  },
  {
    id: 'sim-offer',
    label: 'Coupon Code Deal',
    senderId: 'DM-SWIGGY',
    senderName: 'Swiggy',
    body: 'Weekend treat! Get Flat Rs. 175 OFF on gourmet orders above Rs. 499. Use code FEAST175 at checkout. Valid till 08 Dec.',
  },
  {
    id: 'sim-spam',
    label: 'Phishing Spam Alert',
    senderId: 'QP-ALERT9',
    senderName: 'QP-ALERT9',
    body: 'URGENT: Your bank KYC expired and account will be blocked today. Update PAN immediately at http://kyc-verify-now.example to avoid suspension.',
  },
];

export function createSeedData(): {
  messages: SmsMessage[];
  threadMeta: Record<string, ThreadMeta>;
} {
  const now = Date.now();

  const rawMessages: Array<{
    id: string;
    senderId: string;
    senderName: string;
    body: string;
    offsetMs: number;
    direction?: 'incoming' | 'outgoing';
    read?: boolean;
    starred?: boolean;
    simSlot?: 1 | 2;
  }> = [
    // 1. Fresh OTP (Unread, very recent)
    {
      id: 'm-otp-1',
      senderId: 'AD-HDFCBK',
      senderName: 'HDFC Bank',
      body: '482916 is your OTP for authenticating your UPI AutoPay mandate of Rs. 1,499.00. Valid for 10 mins. Never share OTP with anyone.',
      offsetMs: -3 * 60 * 1000,
      read: false,
      simSlot: 1,
    },
    // HDFC Bank recent transactions
    {
      id: 'm-hdfc-1',
      senderId: 'AD-HDFCBK',
      senderName: 'HDFC Bank',
      body: 'Rs. 1,240.00 debited from A/c XX4821 on 02-Dec via UPI to Swiggy Instamart. Ref 6338011294. Avl Bal: Rs. 1,42,840.50.',
      offsetMs: -2 * HOUR,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-hdfc-2',
      senderId: 'AD-HDFCBK',
      senderName: 'HDFC Bank',
      body: 'Rs. 1,85,000.00 credited to A/c XX4821 on 01-Dec from Acme Tech Solutions Salary Nov. Avl Bal: Rs. 1,44,080.50.',
      offsetMs: -1 * DAY - 3 * HOUR,
      read: true,
      starred: true,
      simSlot: 1,
    },
    {
      id: 'm-hdfc-3',
      senderId: 'AD-HDFCBK',
      senderName: 'HDFC Bank',
      body: 'Rs. 4,299.00 debited from A/c XX4821 via Card ending 4821 at Amazon India Retail on 29-Nov. Avl Bal: Rs. 1,39,840.50.',
      offsetMs: -3 * DAY,
      read: true,
      simSlot: 1,
    },

    // 2. Personal conversation - Aditi (Pinned)
    {
      id: 'm-aditi-1',
      senderId: '+91 98201 44120',
      senderName: 'Aditi Sharma',
      body: 'Hey! Did you get the IndiGo PNR for Friday morning? Want to book the airport cab together?',
      offsetMs: -52 * 60 * 1000,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-aditi-2',
      senderId: '+91 98201 44120',
      senderName: 'Aditi Sharma',
      body: 'Yep! Just got it — 6E 214 departing 06:40 AM from Terminal 1. I can schedule an Uber Premier for 4:45 AM.',
      offsetMs: -44 * 60 * 1000,
      direction: 'outgoing',
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-aditi-3',
      senderId: '+91 98201 44120',
      senderName: 'Aditi Sharma',
      body: 'Perfect, count me in. Also grab those travel adapters before we leave!',
      offsetMs: -18 * 60 * 1000,
      read: false,
      simSlot: 1,
    },

    // 3. Personal conversation - Rohan (Work SIM 2)
    {
      id: 'm-rohan-1',
      senderId: '+91 98860 77312',
      senderName: 'Rohan Mehta',
      body: 'Client moved the Android release review to 3:30 PM tomorrow. Sending the updated APK build notes shortly.',
      offsetMs: -4 * HOUR,
      read: true,
      simSlot: 2,
    },
    {
      id: 'm-rohan-2',
      senderId: '+91 98860 77312',
      senderName: 'Rohan Mehta',
      body: 'Got it, thanks for the heads up. Will review the backup XML schema before the call.',
      offsetMs: -3.5 * HOUR,
      direction: 'outgoing',
      read: true,
      simSlot: 2,
    },

    // 4. Personal - Mom
    {
      id: 'm-mom-1',
      senderId: '+91 98111 29045',
      senderName: 'Mom',
      body: 'Call me once you reach home tonight. Dad wanted to check on your train tickets for next weekend.',
      offsetMs: -7 * HOUR,
      read: true,
      starred: true,
      simSlot: 1,
    },

    // 5. Flight booking - IndiGo
    {
      id: 'm-indigo-1',
      senderId: 'JD-INDIGO',
      senderName: 'IndiGo Airlines',
      body: 'Confirmed: Flight 6E 214 BLR to DEL on 04 Dec, 06:40 AM. PNR: W8R4KL. Terminal 1, Seat 14A. Web check-in opens 48 hrs before departure.',
      offsetMs: -6 * HOUR,
      read: false,
      starred: true,
      simSlot: 1,
    },

    // 6. ICICI Credit Card - Transaction + Bill Due
    {
      id: 'm-icici-1',
      senderId: 'VM-ICICIB',
      senderName: 'ICICI Bank',
      body: 'Rs. 2,850.00 spent on ICICI Credit Card XX9014 at Uber Rides & Shell Fuel on 01-Dec. Avl Limit: Rs. 2,14,500.00.',
      offsetMs: -1 * DAY - 5 * HOUR,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-icici-2',
      senderId: 'VM-ICICIB',
      senderName: 'ICICI Bank',
      body: 'Reminder: ICICI Credit Card XX9014 statement bill of Rs. 24,680.00 is due by 09 Dec 2026. Minimum due Rs. 1,234.00.',
      offsetMs: -11 * HOUR,
      read: false,
      simSlot: 1,
    },

    // 7. Airtel Fiber Bill Due
    {
      id: 'm-airtel-1',
      senderId: 'JX-AIRTEL',
      senderName: 'Airtel Fiber',
      body: 'Your Airtel Xstream Fiber broadband bill of Rs. 1,179.00 for A/c 70192834 is due by 06 Dec 2026. Pay via UPI to avoid speed reduction.',
      offsetMs: -16 * HOUR,
      read: true,
      simSlot: 1,
    },

    // 8. Amazon Delivery Out for Delivery
    {
      id: 'm-amzn-1',
      senderId: 'VM-AMZNIN',
      senderName: 'Amazon',
      body: 'Out for delivery: Your Amazon order #408-9182736 (Anker 65W GaN Charger) is arriving today by 7 PM. Delivery OTP: 6194.',
      offsetMs: -95 * 60 * 1000,
      read: false,
      simSlot: 1,
    },

    // 9. IRCTC Train Booking
    {
      id: 'm-irctc-1',
      senderId: 'AD-IRCTCR',
      senderName: 'IRCTC Rail',
      body: 'PNR: 4829104721 Confirmed. Train No. 12008 Shatabdi Express on 13 Dec. Coach C4/28. Departure 06:00 AM.',
      offsetMs: -2 * DAY,
      read: true,
      simSlot: 1,
    },

    // 10. SBI Account Dining + Subscription
    {
      id: 'm-sbi-1',
      senderId: 'BZ-SBIINB',
      senderName: 'State Bank of India',
      body: 'Rs. 649.00 debited from A/c XX7712 on 30-Nov towards Netflix Subscription AutoPay. Avl Bal: Rs. 58,920.00.',
      offsetMs: -2 * DAY - 4 * HOUR,
      read: true,
      simSlot: 2,
    },
    {
      id: 'm-sbi-2',
      senderId: 'BZ-SBIINB',
      senderName: 'State Bank of India',
      body: 'Rs. 1,890.00 debited from A/c XX7712 on 28-Nov via UPI to Third Wave Coffee & Bistro. Avl Bal: Rs. 59,569.00.',
      offsetMs: -4 * DAY,
      read: true,
      simSlot: 2,
    },

    // 11. Expired OTP (for Auto-Cleanup demonstration!)
    {
      id: 'm-otp-old',
      senderId: 'VM-GOOGLE',
      senderName: 'Google',
      body: 'G-904812 is your Google verification code. Valid for 10 minutes.',
      offsetMs: -5 * DAY,
      read: true,
      simSlot: 1,
    },

    // 12. Promotions & Offers
    {
      id: 'm-promo-1',
      senderId: 'DM-MYNTRA',
      senderName: 'Myntra',
      body: 'Winter Edit is LIVE! Enjoy Flat 30% OFF on jackets, knitwear & sneakers. Use code WINTER30 at checkout. Valid till 10 Dec.',
      offsetMs: -5 * HOUR,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-promo-2',
      senderId: 'DM-ZOMATO',
      senderName: 'Zomato',
      body: 'Craving dinner? Get Flat Rs. 150 OFF on orders above Rs. 399 from top-rated kitchens near you. Use code DINE150. Valid tonight.',
      offsetMs: -1 * DAY - 1 * HOUR,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-promo-3',
      senderId: 'AD-NYKAA',
      senderName: 'Nykaa',
      body: 'Up to 40% OFF on skincare essentials plus free mini serum on Rs. 1,299+. Apply coupon GLOW40 before 14 Dec.',
      offsetMs: -3 * DAY - 2 * HOUR,
      read: true,
      simSlot: 1,
    },
    {
      id: 'm-promo-old',
      senderId: 'QP-DEALS',
      senderName: 'MegaMall Deals',
      body: 'Flash Sale! Flat 20% discount on home appliances. Use code HOME20. Limited period offer.',
      offsetMs: -21 * DAY,
      read: true,
      simSlot: 1,
    },

    // 13. Spam messages
    {
      id: 'm-spam-1',
      senderId: 'TX-LOAN99',
      senderName: 'TX-LOAN99',
      body: 'Congratulations! You have won Rs. 5,00,000 cash prize lottery. Click here to claim your prize now before midnight.',
      offsetMs: -9 * HOUR,
      read: false,
      simSlot: 1,
    },
    {
      id: 'm-spam-2',
      senderId: 'DM-KYC01',
      senderName: 'DM-KYC01',
      body: 'Dear customer, your bank KYC expired and account will be blocked today. Update PAN immediately at bit.ly/fake-kyc.',
      offsetMs: -9 * DAY,
      read: true,
      simSlot: 1,
    },
  ];

  const messages: SmsMessage[] = rawMessages.map((item) =>
    classifySmsMessage(
      {
        id: item.id,
        senderId: item.senderId,
        senderName: item.senderName,
        body: item.body,
        timestamp: now + item.offsetMs,
        direction: item.direction ?? 'incoming',
        read: item.read,
        starred: item.starred,
        simSlot: item.simSlot ?? 1,
      },
      DEFAULT_CUSTOM_RULES
    )
  );

  const threadMeta: Record<string, ThreadMeta> = {};
  for (const msg of messages) {
    if (!threadMeta[msg.threadId]) {
      threadMeta[msg.threadId] = {
        threadId: msg.threadId,
        senderId: msg.senderId,
        senderName: msg.senderName,
        pinned: msg.threadId === normalizeThreadId('+91 98201 44120'),
        archived: false,
        muted: false,
        blocked: false,
        avatarTone: pickAvatarTone(msg.senderName),
      };
    }
  }

  return { messages, threadMeta };
}
