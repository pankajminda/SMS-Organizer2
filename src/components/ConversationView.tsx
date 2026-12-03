import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Archive,
  ArrowLeft,
  Bell,
  BellOff,
  CalendarClock,
  Check,
  CheckCheck,
  Clock,
  Copy,
  CreditCard,
  ExternalLink,
  Mail,
  MoreVertical,
  Package,
  Phone,
  Pin,
  Plane,
  Scissors,
  Send,
  ShieldAlert,
  ShieldBan,
  Smartphone,
  Star,
  Tag,
  Train,
  Trash2,
  X,
} from 'lucide-react';
import { CleanupSettings, SimSlot, SmsCategory, SmsMessage, SmsThread } from '../types/sms';
import {
  assessMessageSafety,
  extractInteractiveSpans,
  LinkSafetyReport,
} from '../utils/linkSafety';
import { formatCurrency } from '../utils/smsParser';
import { PartialCopyModal } from './PartialCopyModal';

interface ConversationViewProps {
  thread: SmsThread | null;
  settings: CleanupSettings;
  onBack: () => void;
  onSendMessage: (threadId: string, body: string, simSlot: SimSlot, scheduledFor?: number) => void;
  onSaveDraft: (threadId: string, draftText: string) => void;
  onSavePreferredSim: (threadId: string, simSlot: SimSlot) => void;
  onRetryFailedMessage: (messageId: string) => void;
  onSendScheduledNow: (messageId: string) => void;
  onCancelScheduled: (messageId: string) => void;
  onToggleStarMessage: (messageId: string) => void;
  onDeleteMessage: (messageId: string) => void;
  onTogglePinThread: (threadId: string) => void;
  onToggleMuteThread: (threadId: string) => void;
  onToggleArchiveThread: (threadId: string) => void;
  onToggleBlockThread: (threadId: string) => void;
  onMarkThreadUnread: (threadId: string) => void;
  onDeleteThread: (threadId: string) => void;
  onChangeThreadCategory: (threadId: string, category: SmsCategory) => void;
  onCopyText: (text: string, label: string) => void;
  onMarkReminderDone: (reminderId: string) => void;
  completedReminderIds: Set<string>;
}

const QUICK_REPLIES = [
  'Sounds good!',
  'On my way',
  'Call you in 10 mins',
  'Thanks, got it.',
];

function formatBubbleTime(timestamp: number): string {
  return new Date(timestamp).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
}

function formatDayHeader(timestamp: number): string {
  const d = new Date(timestamp);
  const today = new Date();
  if (d.toDateString() === today.toDateString()) return 'Today';
  const yesterday = new Date(Date.now() - 86400000);
  if (d.toDateString() === yesterday.toDateString()) return 'Yesterday';
  return d.toLocaleDateString([], { weekday: 'short', month: 'short', day: 'numeric' });
}

export const ConversationView: React.FC<ConversationViewProps> = ({
  thread,
  settings,
  onBack,
  onSendMessage,
  onSaveDraft,
  onSavePreferredSim,
  onRetryFailedMessage,
  onSendScheduledNow,
  onCancelScheduled,
  onToggleStarMessage,
  onDeleteMessage,
  onTogglePinThread,
  onToggleMuteThread,
  onToggleArchiveThread,
  onToggleBlockThread,
  onMarkThreadUnread,
  onDeleteThread,
  onChangeThreadCategory,
  onCopyText,
  onMarkReminderDone,
  completedReminderIds,
}) => {
  const [draft, setDraft] = useState(thread?.meta.draftText || '');
  const [simSlot, setSimSlot] = useState<SimSlot>(
    thread?.meta.preferredSimSlot || settings.defaultSim
  );
  const [menuOpen, setMenuOpen] = useState(false);
  const [scheduleOpen, setScheduleOpen] = useState(false);
  const [scheduledDateTime, setScheduledDateTime] = useState('');
  const [partialCopyMsg, setPartialCopyMsg] = useState<SmsMessage | null>(null);
  const [pendingLinkReport, setPendingLinkReport] = useState<LinkSafetyReport | null>(null);
  const [pendingPhone, setPendingPhone] = useState<string | null>(null);
  const scrollRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    setDraft(thread?.meta.draftText || '');
    setSimSlot(thread?.meta.preferredSimSlot || settings.defaultSim);
  }, [thread?.meta.threadId, settings.defaultSim]);

  useEffect(() => {
    setMenuOpen(false);
    setScheduleOpen(false);
    if (scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [thread?.meta.threadId, thread?.messages.length]);

  if (!thread) {
    return (
      <div className="hidden lg:flex flex-col items-center justify-center h-full bg-slate-50/70 dark:bg-[#0B1117] px-8 text-center">
        <div className="max-w-sm space-y-2">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Select a conversation
          </h2>
          <p className="text-sm text-slate-500 dark:text-slate-400 leading-relaxed">
            Pick a thread from the inbox to read messages, copy OTPs, manage smart cards, or schedule a reply.
          </p>
        </div>
      </div>
    );
  }

  const scheduledMessages = thread.messages.filter(
    (m) => m.deliveryStatus === 'scheduled' && m.scheduledFor
  );
  const regularMessages = thread.messages.filter((m) => m.deliveryStatus !== 'scheduled');

  const handleSend = (scheduledFor?: number) => {
    const clean = draft.trim();
    if (!clean) return;
    onSendMessage(thread.meta.threadId, clean, simSlot, scheduledFor);
    setDraft('');
    setScheduleOpen(false);
    setScheduledDateTime('');
  };

  const handleSchedulePreset = (offsetMs: number) => {
    handleSend(Date.now() + offsetMs);
  };

  const handleCustomSchedule = () => {
    if (!scheduledDateTime) return;
    const ts = new Date(scheduledDateTime).getTime();
    if (Number.isFinite(ts) && ts > Date.now()) {
      handleSend(ts);
    }
  };

  return (
    <div className="flex flex-col h-full bg-white dark:bg-[#131314]">
      {/* Sticky Conversation Header */}
      <header className="sticky top-0 z-20 flex items-center justify-between gap-3 px-3 sm:px-5 h-16 bg-[#F6F8FC]/95 dark:bg-[#1E1F20]/95 backdrop-blur-md border-b border-[#E0E2E0] dark:border-[#3C4043] shrink-0">
        <div className="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onBack}
            className="lg:hidden min-h-[44px] min-w-[44px] -ml-1 flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31]"
            aria-label="Back to inbox"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>

          <div
            className={`w-10 h-10 rounded-full overflow-hidden flex items-center justify-center text-sm font-medium shrink-0 ${thread.meta.avatarTone}`}
          >
            {thread.meta.avatarUrl ? (
              <img
                src={thread.meta.avatarUrl}
                alt={thread.meta.senderName}
                referrerPolicy="no-referrer"
                className="w-full h-full object-cover"
              />
            ) : (
              thread.meta.senderName.slice(0, 2).toUpperCase()
            )}
          </div>

          <div className="min-w-0">
            <div className="flex items-center gap-1.5">
              <h2 className="text-sm sm:text-base font-medium text-[#1F1F1F] dark:text-[#E3E3E3] truncate">
                {thread.meta.senderName}
              </h2>
              {thread.meta.blocked && (
                <span className="text-xs font-normal text-[#D93025] dark:text-[#F28B82] shrink-0">
                  · Blocked
                </span>
              )}
            </div>
            <div className="flex items-center gap-1.5 text-xs text-[#5F6368] dark:text-[#9AA0A6] truncate">
              <span className="font-mono text-[11px] truncate">{thread.meta.senderId}</span>
              <span aria-hidden="true">·</span>
              <label className="sr-only" htmlFor="thread-category-select">
                Move sender category
              </label>
              <select
                id="thread-category-select"
                value={thread.category}
                onChange={(e) =>
                  onChangeThreadCategory(thread.meta.threadId, e.target.value as SmsCategory)
                }
                className="bg-transparent text-xs font-medium text-blue-600 dark:text-blue-400 focus:outline-none cursor-pointer"
              >
                <option value="personal" className="bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100">
                  Personal
                </option>
                <option value="transactions" className="bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100">
                  Transactions
                </option>
                <option value="promotions" className="bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100">
                  Promotions
                </option>
                <option value="spam" className="bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100">
                  Spam
                </option>
              </select>
            </div>
          </div>
        </div>

        {/* Thread Actions */}
        <div className="flex items-center gap-1 shrink-0 relative">
          <button
            type="button"
            onClick={() => onTogglePinThread(thread.meta.threadId)}
            title={thread.meta.pinned ? 'Unpin conversation' : 'Pin conversation'}
            className={`min-h-[42px] min-w-[42px] flex items-center justify-center rounded-xl transition-colors ${
              thread.meta.pinned
                ? 'text-blue-600 dark:text-blue-400 bg-blue-50 dark:bg-blue-950/60'
                : 'text-slate-500 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            <Pin className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => onToggleArchiveThread(thread.meta.threadId)}
            title={thread.meta.archived ? 'Unarchive conversation' : 'Archive conversation'}
            className="min-h-[42px] min-w-[42px] flex items-center justify-center rounded-xl text-slate-500 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
          >
            <Archive className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => setMenuOpen((prev) => !prev)}
            aria-label="Conversation options"
            className="min-h-[42px] min-w-[42px] flex items-center justify-center rounded-xl text-slate-500 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
          >
            <MoreVertical className="w-4 h-4" />
          </button>

          {menuOpen && (
            <div className="absolute right-0 top-12 w-52 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-lg py-1.5 z-30">
              <button
                type="button"
                onClick={() => {
                  onToggleMuteThread(thread.meta.threadId);
                  setMenuOpen(false);
                }}
                className="w-full px-4 py-2.5 text-left text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center gap-2.5"
              >
                {thread.meta.muted ? <Bell className="w-4 h-4" /> : <BellOff className="w-4 h-4" />}
                <span>{thread.meta.muted ? 'Unmute alerts' : 'Mute notifications'}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onMarkThreadUnread(thread.meta.threadId);
                  setMenuOpen(false);
                }}
                className="w-full px-4 py-2.5 text-left text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center gap-2.5"
              >
                <Mail className="w-4 h-4" />
                <span>Mark as unread</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onToggleBlockThread(thread.meta.threadId);
                  setMenuOpen(false);
                }}
                className="w-full px-4 py-2.5 text-left text-xs font-medium text-amber-700 dark:text-amber-400 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center gap-2.5"
              >
                <ShieldBan className="w-4 h-4" />
                <span>{thread.meta.blocked ? 'Unblock sender' : 'Block & mark spam'}</span>
              </button>
              <div className="my-1 border-t border-slate-100 dark:border-slate-800" />
              <button
                type="button"
                onClick={() => {
                  onDeleteThread(thread.meta.threadId);
                  setMenuOpen(false);
                }}
                className="w-full px-4 py-2.5 text-left text-xs font-medium text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/30 flex items-center gap-2.5"
              >
                <Trash2 className="w-4 h-4" />
                <span>Delete conversation</span>
              </button>
            </div>
          )}
        </div>
      </header>

      {/* Message Stream */}
      <div
        ref={scrollRef}
        className="flex-1 overflow-y-auto sift-scroll px-4 sm:px-6 py-5 space-y-5"
      >
        {regularMessages.map((msg, idx) => {
          const prev = regularMessages[idx - 1];
          const showDayDivider =
            !prev ||
            new Date(prev.timestamp).toDateString() !== new Date(msg.timestamp).toDateString();
          const isOutgoing = msg.direction === 'outgoing';

          const safety = assessMessageSafety(msg.body, msg.senderId, isOutgoing);
          const spans = extractInteractiveSpans(msg.body);
          const unsafeUrlMap = new Map<string, LinkSafetyReport>();
          for (const link of safety.links) {
            if (link.riskLevel !== 'safe') {
              unsafeUrlMap.set(link.rawUrl, link);
              unsafeUrlMap.set(link.normalizedUrl, link);
            }
          }

          const renderInteractiveBody = () => {
            if (spans.length === 0) return msg.body;
            const nodes: React.ReactNode[] = [];
            let cursor = 0;
            spans.forEach((span, spanIdx) => {
              if (span.start > cursor) {
                nodes.push(
                  <React.Fragment key={`t-${spanIdx}`}>
                    {msg.body.slice(cursor, span.start)}
                  </React.Fragment>
                );
              }
              if (span.kind === 'url') {
                const flaggedReport = unsafeUrlMap.get(span.displayText) || unsafeUrlMap.get(span.normalizedTarget);
                if (flaggedReport) {
                  nodes.push(
                    <button
                      key={`u-${spanIdx}`}
                      type="button"
                      onClick={() => setPendingLinkReport(flaggedReport)}
                      className={`inline underline underline-offset-2 font-medium break-all text-left cursor-pointer ${
                        isOutgoing
                          ? 'text-white'
                          : flaggedReport.riskLevel === 'high_risk'
                            ? 'text-rose-600 dark:text-rose-400 hover:text-rose-700'
                            : 'text-amber-700 dark:text-amber-400 hover:text-amber-800'
                      }`}
                    >
                      {span.displayText}
                    </button>
                  );
                } else {
                  const safeHref =
                    span.normalizedTarget.startsWith('https://') ||
                    span.normalizedTarget.startsWith('http://')
                      ? span.normalizedTarget
                      : undefined;
                  nodes.push(
                    safeHref ? (
                      <a
                        key={`u-${spanIdx}`}
                        href={safeHref}
                        target="_blank"
                        rel="noopener noreferrer"
                        className={`underline underline-offset-2 font-medium break-all ${
                          isOutgoing
                            ? 'text-white hover:text-blue-100'
                            : 'text-[#1A73E8] dark:text-[#8AB4F8] hover:opacity-80'
                        }`}
                      >
                        {span.displayText}
                      </a>
                    ) : (
                      <React.Fragment key={`u-${spanIdx}`}>{span.displayText}</React.Fragment>
                    )
                  );
                }
              } else {
                nodes.push(
                  <button
                    key={`p-${spanIdx}`}
                    type="button"
                    onClick={() => setPendingPhone(span.normalizedTarget)}
                    className={`inline underline underline-offset-2 cursor-pointer ${
                      isOutgoing
                        ? 'text-white hover:text-blue-100'
                        : 'text-[#1A73E8] dark:text-[#8AB4F8] hover:opacity-80'
                    }`}
                  >
                    {span.displayText}
                  </button>
                );
              }
              cursor = span.end;
            });
            if (cursor < msg.body.length) {
              nodes.push(<React.Fragment key="t-tail">{msg.body.slice(cursor)}</React.Fragment>);
            }
            return nodes;
          };

          return (
            <React.Fragment key={msg.id}>
              {showDayDivider && (
                <div className="flex items-center justify-center my-2">
                  <span className="text-[11px] font-medium text-slate-400 dark:text-slate-500">
                    {formatDayHeader(msg.timestamp)}
                  </span>
                </div>
              )}

              <div
                className={`flex flex-col ${isOutgoing ? 'items-end' : 'items-start'} group`}
              >
                <div
                  className={`max-w-[88%] sm:max-w-[74%] rounded-2xl px-4 py-3 text-sm leading-relaxed ${
                    isOutgoing
                      ? 'bg-blue-600 text-white dark:bg-blue-600 rounded-br-md'
                      : 'bg-white dark:bg-[#141D27] text-slate-800 dark:text-slate-100 border border-slate-200/80 dark:border-slate-800 rounded-bl-md'
                  }`}
                >
                  {!isOutgoing && safety.riskLevel !== 'safe' && (
                    <div
                      className={`mb-2.5 px-2.5 py-2 rounded-xl flex items-start gap-2 text-xs ${
                        safety.riskLevel === 'high_risk'
                          ? 'bg-rose-50 dark:bg-rose-950/60 text-rose-800 dark:text-rose-200 border border-rose-200/70 dark:border-rose-800/60'
                          : 'bg-amber-50 dark:bg-amber-950/50 text-amber-900 dark:text-amber-200 border border-amber-200/70 dark:border-amber-800/60'
                      }`}
                    >
                      {safety.riskLevel === 'high_risk' ? (
                        <ShieldAlert className="w-4 h-4 shrink-0 mt-0.5 text-rose-600 dark:text-rose-400" />
                      ) : (
                        <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-amber-600 dark:text-amber-400" />
                      )}
                      <div className="min-w-0">
                        <div className="font-semibold leading-snug">
                          {safety.riskLevel === 'high_risk'
                            ? 'Suspicious link / scam detected'
                            : 'Unverified link — inspect before opening'}
                        </div>
                        {safety.reasons[0] && (
                          <div className="text-[11px] opacity-90 mt-0.5 leading-snug">
                            {safety.reasons[0]}
                          </div>
                        )}
                      </div>
                    </div>
                  )}

                  <p className="whitespace-pre-wrap break-words">{renderInteractiveBody()}</p>

                  {/* Extracted OTP Action Bar */}
                  {msg.otp && (
                    <div className="mt-3 pt-2.5 border-t border-slate-200/80 dark:border-slate-700/70 flex items-center justify-between gap-3">
                      <div>
                        <div className="text-[11px] text-slate-500 dark:text-slate-400">
                          One-time password
                        </div>
                        <div className="font-mono text-base font-semibold tracking-wider text-slate-900 dark:text-white tabular-nums">
                          {msg.otp.code}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => onCopyText(msg.otp!.code, `OTP ${msg.otp!.code}`)}
                        className="min-h-[38px] px-3 rounded-xl bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0"
                      >
                        <Copy className="w-3.5 h-3.5" />
                        <span>Copy OTP</span>
                      </button>
                    </div>
                  )}

                  {/* Extracted Financial Transaction Summary */}
                  {msg.transaction && (
                    <div className="mt-3 pt-2.5 border-t border-slate-200/80 dark:border-slate-700/70 flex items-center justify-between gap-3 text-xs">
                      <div className="flex items-center gap-2 min-w-0">
                        <CreditCard className="w-4 h-4 text-slate-400 shrink-0" />
                        <div className="min-w-0">
                          <div className="font-medium text-slate-900 dark:text-slate-100 truncate">
                            {msg.transaction.merchant}
                          </div>
                          <div className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                            {msg.transaction.expenseCategory} · {msg.transaction.paymentMethod} ·{' '}
                            <span className="font-mono">{msg.transaction.accountMask}</span>
                          </div>
                        </div>
                      </div>
                      <div className="text-right shrink-0">
                        <div
                          className={`font-mono font-semibold tabular-nums ${
                            msg.transaction.type === 'credit'
                              ? 'text-emerald-700 dark:text-emerald-400'
                              : 'text-slate-900 dark:text-slate-100'
                          }`}
                        >
                          {msg.transaction.type === 'credit' ? '+' : '-'}
                          {formatCurrency(msg.transaction.amount, msg.transaction.currency)}
                        </div>
                        {msg.transaction.balance !== undefined && (
                          <div className="text-[11px] font-mono tabular-nums text-slate-500 dark:text-slate-400">
                            Bal {formatCurrency(msg.transaction.balance, msg.transaction.currency)}
                          </div>
                        )}
                      </div>
                    </div>
                  )}

                  {/* Extracted Smart Reminder Card */}
                  {msg.reminder && (
                    <div className="mt-3 pt-2.5 border-t border-slate-200/80 dark:border-slate-700/70 flex items-center justify-between gap-3 text-xs">
                      <div className="flex items-center gap-2 min-w-0">
                        {msg.reminder.type === 'flight' ? (
                          <Plane className="w-4 h-4 text-blue-600 dark:text-blue-400 shrink-0" />
                        ) : msg.reminder.type === 'train' ? (
                          <Train className="w-4 h-4 text-blue-600 dark:text-blue-400 shrink-0" />
                        ) : msg.reminder.type === 'delivery' ? (
                          <Package className="w-4 h-4 text-blue-600 dark:text-blue-400 shrink-0" />
                        ) : (
                          <CalendarClock className="w-4 h-4 text-amber-600 dark:text-amber-400 shrink-0" />
                        )}
                        <div className="min-w-0">
                          <div className="font-medium text-slate-900 dark:text-slate-100 truncate">
                            {msg.reminder.title}
                          </div>
                          <div className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                            {msg.reminder.dueDate}
                            {msg.reminder.referenceCode ? ` · ${msg.reminder.referenceCode}` : ''}
                          </div>
                        </div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        {msg.reminder.referenceCode && (
                          <button
                            type="button"
                            onClick={() =>
                              onCopyText(msg.reminder!.referenceCode!, msg.reminder!.referenceCode!)
                            }
                            className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
                          >
                            Copy ID
                          </button>
                        )}
                        {msg.reminder.type === 'bill' && (
                          <button
                            type="button"
                            onClick={() => onMarkReminderDone(msg.reminder!.id)}
                            className={`px-2.5 py-1.5 rounded-lg text-xs font-medium transition-colors ${
                              completedReminderIds.has(msg.reminder.id)
                                ? 'bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-400'
                                : 'bg-slate-100 dark:bg-slate-800 text-slate-800 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700'
                            }`}
                          >
                            {completedReminderIds.has(msg.reminder.id) ? 'Paid' : 'Mark Paid'}
                          </button>
                        )}
                      </div>
                    </div>
                  )}

                  {/* Extracted Offer Coupon Action */}
                  {msg.offer?.code && (
                    <div className="mt-3 pt-2.5 border-t border-slate-200/80 dark:border-slate-700/70 flex items-center justify-between gap-3 text-xs">
                      <div className="flex items-center gap-2 min-w-0">
                        <Tag className="w-4 h-4 text-blue-600 dark:text-blue-400 shrink-0" />
                        <span className="font-mono font-semibold text-slate-900 dark:text-slate-100">
                          {msg.offer.code}
                        </span>
                        <span className="text-slate-500 dark:text-slate-400 truncate">
                          · {msg.offer.expiresText}
                        </span>
                      </div>
                      <button
                        type="button"
                        onClick={() => onCopyText(msg.offer!.code!, `Code ${msg.offer!.code}`)}
                        className="text-xs font-semibold text-blue-600 dark:text-blue-400 hover:underline shrink-0"
                      >
                        Copy code
                      </button>
                    </div>
                  )}
                </div>

                {/* Unboxed Bubble Metadata & Hover Controls */}
                <div className="flex items-center gap-2 mt-1 px-1 text-[11px] text-slate-400 dark:text-slate-500">
                  <span className="tabular-nums">{formatBubbleTime(msg.timestamp)}</span>
                  <span aria-hidden="true">·</span>
                  <span>SIM {msg.simSlot}</span>
                  {isOutgoing && msg.deliveryStatus === 'failed' ? (
                    <button
                      type="button"
                      onClick={() => onRetryFailedMessage(msg.id)}
                      className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-rose-50 dark:bg-rose-950/60 text-rose-600 dark:text-rose-400 font-medium hover:underline"
                    >
                      <AlertCircle className="w-3 h-3" />
                      <span>Failed · Retry</span>
                    </button>
                  ) : isOutgoing && msg.deliveryStatus === 'sending' ? (
                    <Clock className="w-3.5 h-3.5 text-slate-400" aria-label="Sending" />
                  ) : isOutgoing && msg.deliveryStatus === 'sent' ? (
                    <Check className="w-3.5 h-3.5 text-slate-400" aria-label="Sent" />
                  ) : isOutgoing ? (
                    <CheckCheck className="w-3.5 h-3.5 text-blue-600 dark:text-blue-400" aria-label="Delivered" />
                  ) : null}
                  <button
                    type="button"
                    onClick={() => setPartialCopyMsg(msg)}
                    title="Select & copy part of SMS"
                    aria-label="Select and copy part of message"
                    className="p-1 rounded opacity-0 group-hover:opacity-100 focus:opacity-100 hover:text-blue-600 dark:hover:text-blue-400 transition-opacity"
                  >
                    <Scissors className="w-3.5 h-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleStarMessage(msg.id)}
                    aria-label={msg.starred ? 'Unstar message' : 'Star message'}
                    className={`p-1 rounded hover:text-amber-500 transition-colors ${
                      msg.starred ? 'text-amber-500' : 'opacity-60 hover:opacity-100'
                    }`}
                  >
                    <Star className={`w-3.5 h-3.5 ${msg.starred ? 'fill-amber-500' : ''}`} />
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteMessage(msg.id)}
                    aria-label="Delete message"
                    className="p-1 rounded opacity-0 group-hover:opacity-100 focus:opacity-100 hover:text-rose-500 transition-opacity"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            </React.Fragment>
          );
        })}

        {/* Scheduled Outgoing Messages Queue */}
        {scheduledMessages.map((sMsg: SmsMessage) => (
          <div key={sMsg.id} className="flex flex-col items-end">
            <div className="max-w-[86%] sm:max-w-[70%] rounded-2xl px-4 py-3 bg-white dark:bg-[#141D27] border border-dashed border-blue-500/60 dark:border-blue-400/50 text-sm text-slate-800 dark:text-slate-100 space-y-2">
              <div className="flex items-center justify-between gap-3 text-xs text-blue-600 dark:text-blue-400 font-medium">
                <span className="flex items-center gap-1.5">
                  <Clock className="w-3.5 h-3.5" />
                  Scheduled for{' '}
                  {new Date(sMsg.scheduledFor!).toLocaleString([], {
                    month: 'short',
                    day: 'numeric',
                    hour: 'numeric',
                    minute: '2-digit',
                  })}
                </span>
                <span>SIM {sMsg.simSlot}</span>
              </div>
              <p className="whitespace-pre-wrap">{sMsg.body}</p>
              <div className="flex items-center justify-end gap-3 pt-1 text-xs">
                <button
                  type="button"
                  onClick={() => onCancelScheduled(sMsg.id)}
                  className="text-slate-500 hover:text-rose-600 dark:text-slate-400 dark:hover:text-rose-400 font-medium"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={() => onSendScheduledNow(sMsg.id)}
                  className="text-blue-600 dark:text-blue-400 hover:underline font-semibold"
                >
                  Send now
                </button>
              </div>
            </div>
          </div>
        ))}
      </div>

      {/* Composer Footer */}
      <div className="bg-white dark:bg-[#131314] border-t border-[#E0E2E0]/80 dark:border-[#3C4043]/80 px-3 sm:px-5 py-2.5 space-y-2 shrink-0">
        {/* Quick Reply Bar for Personal Conversations */}
        {thread.category === 'personal' && !thread.meta.blocked && (
          <div className="flex items-center gap-2 overflow-x-auto sift-scroll pb-0.5">
            {QUICK_REPLIES.map((reply) => (
              <button
                key={reply}
                type="button"
                onClick={() => onSendMessage(thread.meta.threadId, reply, simSlot)}
                className="min-h-[32px] px-3 rounded-full text-xs font-normal bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:bg-[#EAF1FB] dark:hover:bg-[#0842A0]/35 hover:border-[#1A73E8]/40 transition-colors whitespace-nowrap shrink-0"
              >
                {reply}
              </button>
            ))}
          </div>
        )}

        {/* Schedule Send Tray */}
        {scheduleOpen && (
          <div className="p-3 rounded-2xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] space-y-2.5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-[#1F1F1F] dark:text-[#E3E3E3]">
                Schedule delivery
              </span>
              <button
                type="button"
                onClick={() => setScheduleOpen(false)}
                className="text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]"
              >
                Dismiss
              </button>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={!draft.trim()}
                onClick={() => handleSchedulePreset(30 * 60 * 1000)}
                className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] disabled:opacity-40 whitespace-nowrap"
              >
                In 30m
              </button>
              <button
                type="button"
                disabled={!draft.trim()}
                onClick={() => handleSchedulePreset(60 * 60 * 1000)}
                className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] disabled:opacity-40 whitespace-nowrap"
              >
                In 1 hr
              </button>
              <button
                type="button"
                disabled={!draft.trim()}
                onClick={() => handleSchedulePreset(24 * 60 * 60 * 1000)}
                className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] disabled:opacity-40 whitespace-nowrap"
              >
                Tomorrow
              </button>
              <div className="flex items-center gap-2 flex-1 min-w-[200px]">
                <input
                  type="datetime-local"
                  value={scheduledDateTime}
                  onChange={(e) => setScheduledDateTime(e.target.value)}
                  className="h-8 px-2.5 rounded-lg text-xs bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] flex-1"
                />
                <button
                  type="button"
                  disabled={!draft.trim() || !scheduledDateTime}
                  onClick={handleCustomSchedule}
                  className="h-8 px-3 rounded-lg text-xs font-medium bg-[#1A73E8] dark:bg-[#8AB4F8] text-white dark:text-[#041E49] disabled:opacity-40 whitespace-nowrap"
                >
                  Schedule
                </button>
              </div>
            </div>
          </div>
        )}

        {thread.meta.blocked ? (
          <div className="flex items-center justify-between gap-3 py-1">
            <span className="text-xs text-[#5F6368] dark:text-[#9AA0A6]">
              You blocked {thread.meta.senderName}. Unblock to reply.
            </span>
            <button
              type="button"
              onClick={() => onToggleBlockThread(thread.meta.threadId)}
              className="min-h-[38px] px-3.5 rounded-xl text-xs font-medium bg-[#1F1F1F] dark:bg-[#E3E3E3] text-white dark:text-[#131314]"
            >
              Unblock sender
            </button>
          </div>
        ) : (
          <div className="flex items-end gap-2">
            {/* Unified Google Messages-style Input Capsule */}
            <div className="flex-1 flex items-end gap-2 bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] focus-within:border-[#1A73E8] dark:focus-within:border-[#8AB4F8] rounded-3xl pl-2 pr-1.5 py-1.5 transition-colors">
              {/* Inline SIM Switcher Pill */}
              <button
                type="button"
                onClick={() => {
                  const nextSim: SimSlot = simSlot === 1 ? 2 : 1;
                  setSimSlot(nextSim);
                  onSavePreferredSim(thread.meta.threadId, nextSim);
                }}
                title={`Sending via ${simSlot === 1 ? settings.sim1Label : settings.sim2Label}. Click to switch SIM.`}
                className="h-8 px-2.5 mb-0.5 rounded-full bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[11.5px] font-medium text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] flex items-center gap-1 transition-colors shrink-0 whitespace-nowrap"
              >
                <Smartphone className="w-3.5 h-3.5 text-[#1A73E8] dark:text-[#8AB4F8]" />
                <span>SIM {simSlot}</span>
              </button>

              <textarea
                rows={1}
                value={draft}
                onChange={(e) => {
                  const nextValue = e.target.value;
                  setDraft(nextValue);
                  onSaveDraft(thread.meta.threadId, nextValue);
                }}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    handleSend();
                  }
                }}
                placeholder={`Text ${thread.meta.senderName}`}
                className="w-full max-h-28 bg-transparent text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] placeholder:text-[#5F6368]/70 dark:placeholder:text-[#9AA0A6]/70 resize-none focus:outline-none py-1.5"
              />

              {draft.length >= 80 && (
                <span className="text-[10.5px] text-[#5F6368] dark:text-[#9AA0A6] tabular-nums pb-2 shrink-0">
                  {draft.length <= 160
                    ? `${draft.length}/160`
                    : `${Math.floor((draft.length - 1) / 153) + 1} SMS`}
                </span>
              )}

              <button
                type="button"
                onClick={() => setScheduleOpen((v) => !v)}
                title="Schedule message"
                aria-label="Schedule message"
                className={`h-9 w-9 flex items-center justify-center rounded-full transition-colors shrink-0 ${
                  scheduleOpen
                    ? 'text-[#1A73E8] dark:text-[#D3E3FD] bg-[#D3E3FD] dark:bg-[#0842A0]'
                    : 'text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31]'
                }`}
              >
                <Clock className="w-4 h-4" />
              </button>
            </div>

            {/* Dedicated Tactile Circular Primary Send Button */}
            <button
              type="button"
              onClick={() => handleSend()}
              disabled={!draft.trim()}
              aria-label="Send SMS"
              className="h-11 w-11 flex items-center justify-center rounded-full bg-[#1A73E8] hover:bg-[#1557B0] dark:bg-[#8AB4F8] dark:hover:bg-[#AECBFA] text-white dark:text-[#041E49] disabled:bg-[#E8EAED] dark:disabled:bg-[#282A2C] disabled:text-[#9AA0A6] shadow-xs transition-colors shrink-0"
            >
              <Send className="w-4 h-4" />
            </button>
          </div>
        )}
      </div>

      {/* Partial Text Copy Modal */}
      {partialCopyMsg && (
        <PartialCopyModal
          message={partialCopyMsg}
          onClose={() => setPartialCopyMsg(null)}
          onCopyText={onCopyText}
        />
      )}

      {/* Smishing & Link Safety Guard Modal */}
      {pendingLinkReport && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4"
          onClick={() => setPendingLinkReport(null)}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="link-guard-title"
            className="w-full max-w-md rounded-2xl bg-white dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] shadow-2xl p-5 space-y-4"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start gap-3">
              <div
                className={`w-10 h-10 rounded-full flex items-center justify-center shrink-0 ${
                  pendingLinkReport.riskLevel === 'high_risk'
                    ? 'bg-rose-100 dark:bg-rose-950/70 text-rose-600 dark:text-rose-400'
                    : 'bg-amber-100 dark:bg-amber-950/70 text-amber-600 dark:text-amber-400'
                }`}
              >
                {pendingLinkReport.riskLevel === 'high_risk' ? (
                  <ShieldAlert className="w-5 h-5" />
                ) : (
                  <AlertTriangle className="w-5 h-5" />
                )}
              </div>
              <div className="min-w-0 flex-1">
                <h3
                  id="link-guard-title"
                  className="text-base font-semibold text-[#1F1F1F] dark:text-[#E3E3E3]"
                >
                  {pendingLinkReport.riskLevel === 'high_risk'
                    ? 'Suspicious Link Warning'
                    : 'Check Link Before Opening'}
                </h3>
                <p className="text-xs text-[#5F6368] dark:text-[#9AA0A6] mt-0.5">
                  Destination:{' '}
                  <span className="font-semibold text-[#1F1F1F] dark:text-[#E3E3E3]">
                    {pendingLinkReport.host || 'Unknown'}
                  </span>
                </p>
              </div>
              <button
                type="button"
                onClick={() => setPendingLinkReport(null)}
                aria-label="Close warning"
                className="p-1 text-[#5F6368] hover:text-[#1F1F1F] dark:text-[#9AA0A6] dark:hover:text-[#E3E3E3]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-3 rounded-xl bg-[#F6F8FC] dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] font-mono text-xs text-[#3C4043] dark:text-[#C4C7C5] break-all">
              {pendingLinkReport.normalizedUrl || pendingLinkReport.rawUrl}
            </div>

            <ul className="space-y-1.5 text-xs text-[#3C4043] dark:text-[#C4C7C5]">
              {pendingLinkReport.reasons.map((reason, idx) => (
                <li key={idx} className="flex items-start gap-2">
                  <span className="mt-1 w-1.5 h-1.5 rounded-full bg-rose-500 shrink-0" />
                  <span>{reason}</span>
                </li>
              ))}
            </ul>

            <div className="flex flex-wrap items-center gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  onCopyText(
                    pendingLinkReport.normalizedUrl || pendingLinkReport.rawUrl,
                    'link'
                  );
                  setPendingLinkReport(null);
                }}
                className="h-9 px-3 rounded-lg text-xs font-medium border border-[#DADCE0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C] flex items-center gap-1.5"
              >
                <Copy className="w-3.5 h-3.5" />
                <span>Copy link</span>
              </button>

              {pendingLinkReport.riskLevel === 'high_risk' && !thread.meta.blocked && (
                <button
                  type="button"
                  onClick={() => {
                    setPendingLinkReport(null);
                    onToggleBlockThread(thread.meta.threadId);
                  }}
                  className="h-9 px-3 rounded-lg text-xs font-medium border border-rose-200 dark:border-rose-800/70 text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/40 flex items-center gap-1.5"
                >
                  <ShieldBan className="w-3.5 h-3.5" />
                  <span>Block sender</span>
                </button>
              )}

              <div className="flex items-center gap-2 ml-auto">
                {!pendingLinkReport.isBlockedScheme &&
                  (pendingLinkReport.normalizedUrl.startsWith('https://') ||
                    pendingLinkReport.normalizedUrl.startsWith('http://')) && (
                    <a
                      href={pendingLinkReport.normalizedUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      onClick={() => setPendingLinkReport(null)}
                      className="h-9 px-3 rounded-lg text-xs font-medium text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/30 flex items-center gap-1"
                    >
                      <span>Open anyway</span>
                      <ExternalLink className="w-3.5 h-3.5" />
                    </a>
                  )}
                <button
                  type="button"
                  onClick={() => setPendingLinkReport(null)}
                  className="h-9 px-4 rounded-lg text-xs font-medium bg-[#1A73E8] hover:bg-[#1557B0] dark:bg-[#8AB4F8] dark:hover:bg-[#AECBFA] text-white dark:text-[#041E49]"
                >
                  Stay Safe
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Safe Phone Action Modal */}
      {pendingPhone && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4"
          onClick={() => setPendingPhone(null)}
        >
          <div
            role="dialog"
            aria-modal="true"
            className="w-full max-w-xs rounded-2xl bg-white dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] shadow-2xl p-5 space-y-4"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-full bg-[#EAF1FB] dark:bg-[#0842A0]/40 text-[#1A73E8] dark:text-[#8AB4F8] flex items-center justify-center shrink-0">
                <Phone className="w-4 h-4" />
              </div>
              <div className="min-w-0">
                <div className="font-mono text-base font-semibold text-[#1F1F1F] dark:text-[#E3E3E3]">
                  {pendingPhone}
                </div>
                <p className="text-xs text-[#5F6368] dark:text-[#9AA0A6]">
                  Only call numbers you trust.
                </p>
              </div>
            </div>
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => setPendingPhone(null)}
                className="h-9 px-3 rounded-lg text-xs font-medium text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onCopyText(pendingPhone, 'phone number');
                  setPendingPhone(null);
                }}
                className="h-9 px-3 rounded-lg text-xs font-medium border border-[#DADCE0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3]"
              >
                Copy
              </button>
              <a
                href={`tel:${pendingPhone.replace(/[^\d+]/g, '')}`}
                onClick={() => setPendingPhone(null)}
                className="h-9 px-4 rounded-lg text-xs font-medium bg-[#1A73E8] dark:bg-[#8AB4F8] text-white dark:text-[#041E49] flex items-center"
              >
                Call
              </a>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
