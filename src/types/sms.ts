export type SmsCategory = 'personal' | 'transactions' | 'promotions' | 'spam';

export type InboxFilter =
  | 'all'
  | 'personal'
  | 'transactions'
  | 'promotions'
  | 'starred'
  | 'archived'
  | 'spam';

export type AppSection = 'messages' | 'finance' | 'reminders' | 'offers' | 'settings';

export type SimSlot = 1 | 2;

export type ExpenseCategory =
  | 'Food & Dining'
  | 'Shopping'
  | 'Travel & Fuel'
  | 'Bills & Utilities'
  | 'Transfers & UPI'
  | 'Subscriptions'
  | 'Salary & Credits'
  | 'Other';

export interface ParsedOtp {
  code: string;
  service: string;
  expiresAt: number;
}

export interface ParsedTransaction {
  type: 'debit' | 'credit';
  amount: number;
  currency: '₹' | '$' | '€' | '£';
  accountMask: string;
  bankName: string;
  merchant: string;
  balance?: number;
  expenseCategory: ExpenseCategory;
  paymentMethod: 'UPI' | 'Card' | 'NetBanking' | 'Wallet' | 'Account';
}

export type ReminderType = 'bill' | 'flight' | 'train' | 'delivery' | 'appointment';

export interface ParsedReminder {
  id: string;
  messageId: string;
  type: ReminderType;
  title: string;
  subtitle: string;
  dueDate: string; // ISO date string or formatted date
  dueTimestamp: number;
  amount?: number;
  currency?: '₹' | '$' | '€' | '£';
  referenceCode?: string; // PNR, Tracking ID, Account #
  metaLine?: string; // e.g. "BLR -> DEL · Terminal 1" or "Seat 14A"
  completed: boolean;
  isManual?: boolean;
}

export interface ParsedOffer {
  id: string;
  messageId: string;
  brand: string;
  headline: string;
  code?: string;
  discountText: string;
  expiresText: string;
  receivedAt: number;
  body: string;
}

export type QuickSearchFilter = 'otp' | 'links' | 'bills' | 'starred' | 'unread';

export type AutoBackupFrequency = 'Off' | 'Daily' | 'Weekly' | 'Monthly';

export interface SmsMessage {
  id: string;
  threadId: string;
  senderId: string; // e.g., "+91 98201 44120" or "AD-HDFCBK"
  senderName: string; // e.g., "Aditi Sharma" or "HDFC Bank"
  direction: 'incoming' | 'outgoing';
  body: string;
  timestamp: number;
  read: boolean;
  starred: boolean;
  simSlot: SimSlot;
  scheduledFor?: number; // If set and > Date.now(), pending scheduled message
  deliveryStatus?: 'sending' | 'sent' | 'delivered' | 'failed' | 'scheduled';
  // On-device parsed metadata
  detectedCategory: SmsCategory;
  otp?: ParsedOtp;
  transaction?: ParsedTransaction;
  reminder?: ParsedReminder;
  offer?: ParsedOffer;
}

export interface ThreadMeta {
  threadId: string;
  senderId: string;
  senderName: string;
  categoryOverride?: SmsCategory;
  pinned: boolean;
  archived: boolean;
  muted: boolean;
  blocked: boolean;
  avatarTone: string;
  avatarUrl?: string;
  draftText?: string;
  preferredSimSlot?: SimSlot;
}

export interface SmsThread {
  meta: ThreadMeta;
  category: SmsCategory;
  messages: SmsMessage[];
  lastMessage: SmsMessage;
  unreadCount: number;
  hasStarred: boolean;
  latestOtp?: ParsedOtp;
}

export interface CustomRule {
  id: string;
  name: string;
  matchField: 'sender' | 'body' | 'both';
  keyword: string;
  targetCategory: SmsCategory;
  autoStar: boolean;
  enabled: boolean;
}

export interface CleanupSettings {
  autoDeleteOtpAfter24h: boolean;
  batterySaverMode: boolean;
  hideSensitiveOnLockScreen: boolean;
  proactiveReminderAlerts: boolean;
  autoBackupFrequency: AutoBackupFrequency;
  otpRetentionDays: number; // 0 = never, 1 = 24h, 3 = 3 days, 7 = 7 days
  promoRetentionDays: number; // 0 = never, 7, 15, 30
  spamRetentionDays: number; // 0 = never, 1, 7
  autoExtractFinance: boolean;
  autoExtractReminders: boolean;
  showOtpBanner: boolean;
  defaultSim: SimSlot;
  sim1Label: string;
  sim2Label: string;
  lastCleanupAt?: number;
  lastCleanedCount?: number;
}
