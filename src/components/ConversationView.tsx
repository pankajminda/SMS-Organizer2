import React, { useEffect, useRef, useState } from 'react';
import {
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
  Mail,
  MoreVertical,
  Package,
  Pin,
  Plane,
  Scissors,
  Send,
  ShieldBan,
  Star,
  Tag,
  Train,
  Trash2,
  X,
} from 'lucide-react';
import { CleanupSettings, SimSlot, SmsCategory, SmsMessage, SmsThread } from '../types/sms';
import { formatCurrency } from '../utils/smsParser';
import { PartialCopyModal } from './PartialCopyModal';

interface ConversationViewProps {
  thread: SmsThread | null;
  settings: CleanupSettings;
  onBack: () => void;
  onSendMessage: (threadId: string, body: string, simSlot: SimSlot, scheduledFor?: number) => void;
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
  const [draft, setDraft] = useState('');
  const [simSlot, setSimSlot] = useState<SimSlot>(settings.defaultSim);
  const [menuOpen, setMenuOpen] = useState(false);
  const [scheduleOpen, setScheduleOpen] = useState(false);
  const [scheduledDateTime, setScheduledDateTime] = useState('');
  const [partialCopyMsg, setPartialCopyMsg] = useState<SmsMessage | null>(null);
  const scrollRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    setSimSlot(settings.defaultSim);
  }, [settings.defaultSim]);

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
                  <p className="whitespace-pre-wrap break-words">{msg.body}</p>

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
                  {isOutgoing && (
                    <CheckCheck className="w-3.5 h-3.5 text-blue-600 dark:text-blue-400" />
                  )}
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
      <div className="bg-white dark:bg-[#0F161E] border-t border-slate-200 dark:border-slate-800 px-3 sm:px-5 py-3 space-y-2.5 shrink-0">
        {/* Quick Reply Bar for Personal Conversations */}
        {thread.category === 'personal' && !thread.meta.blocked && (
          <div className="flex items-center gap-2 overflow-x-auto sift-scroll pb-0.5">
            {QUICK_REPLIES.map((reply) => (
              <button
                key={reply}
                type="button"
                onClick={() => onSendMessage(thread.meta.threadId, reply, simSlot)}
                className="min-h-[34px] px-3 rounded-xl text-xs font-medium bg-slate-100 dark:bg-slate-800/90 text-slate-700 dark:text-slate-200 hover:bg-blue-50 dark:hover:bg-blue-950/60 hover:text-blue-700 dark:hover:text-blue-300 transition-colors whitespace-nowrap shrink-0"
              >
                {reply}
              </button>
            ))}
          </div>
        )}

        {/* Schedule Send Popover */}
        {scheduleOpen && (
          <div className="p-3.5 rounded-2xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-800 space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                Schedule SMS delivery
              </span>
              <button
                type="button"
                onClick={() => setScheduleOpen(false)}
                className="p-1 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={!draft.trim()}
                onClick={() => handleSchedulePreset(60 * 60 * 1000)}
                className="min-h-[36px] px-3 rounded-lg text-xs font-medium bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:border-blue-600 disabled:opacity-40"
              >
                In 1 hour
              </button>
              <button
                type="button"
                disabled={!draft.trim()}
                onClick={() => handleSchedulePreset(24 * 60 * 60 * 1000)}
                className="min-h-[36px] px-3 rounded-lg text-xs font-medium bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:border-blue-600 disabled:opacity-40"
              >
                Tomorrow same time
              </button>
              <div className="flex items-center gap-2 flex-1 min-w-[200px]">
                <input
                  type="datetime-local"
                  value={scheduledDateTime}
                  onChange={(e) => setScheduledDateTime(e.target.value)}
                  className="h-9 px-2.5 rounded-lg text-xs bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-800 dark:text-slate-100 flex-1"
                />
                <button
                  type="button"
                  disabled={!draft.trim() || !scheduledDateTime}
                  onClick={handleCustomSchedule}
                  className="h-9 px-3 rounded-lg text-xs font-semibold bg-blue-600 text-white hover:bg-blue-700 disabled:opacity-40 whitespace-nowrap"
                >
                  Schedule
                </button>
              </div>
            </div>
          </div>
        )}

        {thread.meta.blocked ? (
          <div className="flex items-center justify-between gap-3 py-1">
            <span className="text-xs text-slate-500 dark:text-slate-400">
              You blocked {thread.meta.senderName}. Unblock to reply.
            </span>
            <button
              type="button"
              onClick={() => onToggleBlockThread(thread.meta.threadId)}
              className="min-h-[40px] px-3.5 rounded-xl text-xs font-semibold bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-900"
            >
              Unblock sender
            </button>
          </div>
        ) : (
          <div className="flex items-end gap-2">
            {/* Dual-SIM Switcher */}
            <button
              type="button"
              onClick={() => setSimSlot((s) => (s === 1 ? 2 : 1))}
              title={`Sending via ${simSlot === 1 ? settings.sim1Label : settings.sim2Label}. Click to switch SIM.`}
              className="min-h-[44px] px-2.5 rounded-xl bg-slate-100 dark:bg-slate-800 text-xs font-semibold text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors shrink-0 whitespace-nowrap"
            >
              SIM {simSlot}
            </button>

            <div className="flex-1 flex items-center bg-slate-100 dark:bg-slate-800/90 rounded-2xl px-3.5 py-1.5">
              <textarea
                rows={1}
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    handleSend();
                  }
                }}
                placeholder={`Text ${thread.meta.senderName}...`}
                className="w-full max-h-28 bg-transparent text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-500 dark:placeholder:text-slate-400 resize-none focus:outline-none py-1.5"
              />
              <button
                type="button"
                onClick={() => setScheduleOpen((v) => !v)}
                title="Schedule message"
                className={`min-h-[36px] min-w-[36px] flex items-center justify-center rounded-xl transition-colors ${
                  scheduleOpen
                    ? 'text-blue-600 dark:text-blue-400 bg-blue-50 dark:bg-blue-950/60'
                    : 'text-slate-500 dark:text-slate-400 hover:text-slate-800 dark:hover:text-slate-200'
                }`}
              >
                <Clock className="w-4 h-4" />
              </button>
            </div>

            <button
              type="button"
              onClick={() => handleSend()}
              disabled={!draft.trim()}
              aria-label="Send SMS"
              className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-2xl bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white disabled:opacity-40 transition-colors shrink-0"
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
    </div>
  );
};
