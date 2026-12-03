import React, { useMemo, useState } from 'react';
import {
  CalendarClock,
  Check,
  CheckCircle2,
  Copy,
  MessageSquare,
  Package,
  Plane,
  Plus,
  Train,
  X,
} from 'lucide-react';
import { ParsedReminder, ReminderType, SmsMessage } from '../types/sms';
import { formatCurrency } from '../utils/smsParser';

interface RemindersHubProps {
  messages: SmsMessage[];
  manualReminders: ParsedReminder[];
  completedIds: Set<string>;
  onToggleComplete: (reminderId: string) => void;
  onAddManualReminder: (reminder: Omit<ParsedReminder, 'id' | 'messageId' | 'completed'>) => void;
  onOpenThread: (threadId: string) => void;
  onCopyText: (text: string, label: string) => void;
}

type ReminderTab = 'upcoming' | 'bill' | 'travel' | 'delivery' | 'completed';

export const RemindersHub: React.FC<RemindersHubProps> = ({
  messages,
  manualReminders,
  completedIds,
  onToggleComplete,
  onAddManualReminder,
  onOpenThread,
  onCopyText,
}) => {
  const [tab, setTab] = useState<ReminderTab>('upcoming');
  const [adding, setAdding] = useState(false);
  const [title, setTitle] = useState('');
  const [type, setType] = useState<ReminderType>('bill');
  const [dueDate, setDueDate] = useState('');
  const [amount, setAmount] = useState('');
  const [note, setNote] = useState('');

  const allReminders = useMemo(() => {
    const fromSms: Array<ParsedReminder & { threadId?: string }> = [];
    for (const m of messages) {
      if (m.reminder) {
        fromSms.push({
          ...m.reminder,
          completed: completedIds.has(m.reminder.id),
          threadId: m.threadId,
        });
      }
    }
    const manuals = manualReminders.map((r) => ({
      ...r,
      completed: completedIds.has(r.id),
      threadId: undefined,
    }));

    return [...fromSms, ...manuals].sort((a, b) => a.dueTimestamp - b.dueTimestamp);
  }, [messages, manualReminders, completedIds]);

  const filtered = useMemo(() => {
    return allReminders.filter((r) => {
      if (tab === 'completed') return r.completed;
      if (r.completed) return false;
      if (tab === 'upcoming') return true;
      if (tab === 'travel') return r.type === 'flight' || r.type === 'train';
      return r.type === tab;
    });
  }, [allReminders, tab]);

  const pendingBillsTotal = useMemo(() => {
    return allReminders
      .filter((r) => !r.completed && r.type === 'bill' && r.amount)
      .reduce((acc, r) => acc + (r.amount || 0), 0);
  }, [allReminders]);

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    const parsedAmt = parseFloat(amount);
    onAddManualReminder({
      type,
      title: title.trim(),
      subtitle: note.trim() || 'Manual reminder',
      dueDate: dueDate || 'Upcoming',
      dueTimestamp: dueDate ? new Date(dueDate).getTime() : Date.now() + 2 * 86400000,
      amount: Number.isFinite(parsedAmt) && parsedAmt > 0 ? parsedAmt : undefined,
      currency: '₹',
      metaLine: 'Added manually',
      isManual: true,
    });
    setTitle('');
    setDueDate('');
    setAmount('');
    setNote('');
    setAdding(false);
  };

  const renderIcon = (rType: ReminderType) => {
    switch (rType) {
      case 'flight':
        return <Plane className="w-5 h-5 text-blue-600 dark:text-blue-400" />;
      case 'train':
        return <Train className="w-5 h-5 text-blue-600 dark:text-blue-400" />;
      case 'delivery':
        return <Package className="w-5 h-5 text-sky-700 dark:text-sky-400" />;
      default:
        return <CalendarClock className="w-5 h-5 text-amber-700 dark:text-amber-400" />;
    }
  };

  return (
    <div className="h-full overflow-y-auto sift-scroll bg-slate-50 dark:bg-[#0B1117]">
      <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-6 pb-24 lg:pb-10">
        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
              Smart Reminders
            </h1>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
              Upcoming bills, flights, train PNRs, and package deliveries extracted from your SMS.
            </p>
          </div>
          <button
            type="button"
            onClick={() => setAdding((v) => !v)}
            className="self-start sm:self-auto min-h-[42px] px-4 rounded-xl text-xs font-semibold text-white bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 flex items-center gap-1.5 transition-colors whitespace-nowrap"
          >
            {adding ? <X className="w-4 h-4" /> : <Plus className="w-4 h-4" />}
            <span>{adding ? 'Close form' : 'Add reminder'}</span>
          </button>
        </div>

        {/* Summary Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="p-4 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800">
            <div className="text-xs text-slate-500 dark:text-slate-400">Pending bills due</div>
            <div className="font-mono text-2xl font-bold text-slate-950 dark:text-white tabular-nums mt-1">
              {formatCurrency(pendingBillsTotal, '₹')}
            </div>
          </div>
          <div className="p-4 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800">
            <div className="text-xs text-slate-500 dark:text-slate-400">Active travel & deliveries</div>
            <div className="font-mono text-2xl font-bold text-slate-950 dark:text-white tabular-nums mt-1">
              {
                allReminders.filter(
                  (r) => !r.completed && (r.type === 'flight' || r.type === 'train' || r.type === 'delivery')
                ).length
              }
            </div>
          </div>
          <div className="p-4 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800">
            <div className="text-xs text-slate-500 dark:text-slate-400">Completed</div>
            <div className="font-mono text-2xl font-bold text-emerald-700 dark:text-emerald-400 tabular-nums mt-1">
              {allReminders.filter((r) => r.completed).length}
            </div>
          </div>
        </div>

        {/* Add Manual Reminder Form */}
        {adding && (
          <form
            onSubmit={handleCreate}
            className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-4"
          >
            <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Create custom reminder
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              <input
                type="text"
                required
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="Reminder title (e.g. Society Rent)"
                className="h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              />
              <select
                value={type}
                onChange={(e) => setType(e.target.value as ReminderType)}
                className="h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              >
                <option value="bill">Bill Payment</option>
                <option value="flight">Flight</option>
                <option value="train">Train</option>
                <option value="delivery">Delivery</option>
                <option value="appointment">Appointment</option>
              </select>
              <input
                type="date"
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              />
              <input
                type="number"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                placeholder="Amount (optional)"
                className="h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              />
            </div>
            <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
              <input
                type="text"
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="Details, PNR, or account reference (optional)"
                className="flex-1 h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              />
              <button
                type="submit"
                className="min-h-[44px] px-5 rounded-xl text-sm font-semibold text-white bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400"
              >
                Save reminder
              </button>
            </div>
          </form>
        )}

        {/* Filter Tabs */}
        <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-200/60 dark:bg-slate-900 w-fit max-w-full overflow-x-auto sift-scroll">
          {(
            [
              { id: 'upcoming', label: 'Upcoming' },
              { id: 'bill', label: 'Bills' },
              { id: 'travel', label: 'Travel' },
              { id: 'delivery', label: 'Deliveries' },
              { id: 'completed', label: 'Completed' },
            ] as Array<{ id: ReminderTab; label: string }>
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id)}
              className={`min-h-[36px] px-3.5 rounded-lg text-xs font-semibold transition-colors whitespace-nowrap ${
                tab === t.id
                  ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-xs'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>

        {/* Cards Grid */}
        {filtered.length === 0 ? (
          <div className="p-12 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 text-center space-y-2">
            <CheckCircle2 className="w-6 h-6 text-blue-600 dark:text-blue-400 mx-auto" />
            <p className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              All caught up
            </p>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              No reminders in this view right now.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {filtered.map((rem) => (
              <div
                key={rem.id}
                className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 flex flex-col justify-between gap-4"
              >
                <div className="space-y-3">
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-start gap-3 min-w-0">
                      <div className="w-11 h-11 rounded-2xl bg-slate-100 dark:bg-slate-800 flex items-center justify-center shrink-0">
                        {renderIcon(rem.type)}
                      </div>
                      <div className="min-w-0">
                        <h3
                          className={`text-base font-bold leading-snug ${
                            rem.completed
                              ? 'line-through text-slate-400 dark:text-slate-500'
                              : 'text-slate-900 dark:text-slate-50'
                          }`}
                        >
                          {rem.title}
                        </h3>
                        <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                          {rem.subtitle}
                        </p>
                      </div>
                    </div>

                    {rem.amount !== undefined && (
                      <div className="font-mono text-lg font-bold text-slate-950 dark:text-white tabular-nums shrink-0">
                        {formatCurrency(rem.amount, rem.currency)}
                      </div>
                    )}
                  </div>

                  {/* Clean unboxed metadata row */}
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-600 dark:text-slate-300">
                    <span className="font-medium text-amber-700 dark:text-amber-400">
                      {rem.dueDate}
                    </span>
                    {rem.referenceCode && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="font-mono">{rem.referenceCode}</span>
                      </>
                    )}
                    {rem.metaLine && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="text-slate-500 dark:text-slate-400">{rem.metaLine}</span>
                      </>
                    )}
                  </div>
                </div>

                {/* Card Actions */}
                <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-slate-100 dark:border-slate-800/80">
                  <div className="flex items-center gap-2">
                    {rem.referenceCode && (
                      <button
                        type="button"
                        onClick={() => onCopyText(rem.referenceCode!, rem.referenceCode!)}
                        className="min-h-[38px] px-3 rounded-xl text-xs font-medium text-slate-700 dark:text-slate-200 bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 flex items-center gap-1.5 transition-colors"
                      >
                        <Copy className="w-3.5 h-3.5" />
                        <span>Copy Ref</span>
                      </button>
                    )}
                    {rem.threadId && (
                      <button
                        type="button"
                        onClick={() => onOpenThread(rem.threadId!)}
                        className="min-h-[38px] px-3 rounded-xl text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1.5 transition-colors"
                      >
                        <MessageSquare className="w-3.5 h-3.5" />
                        <span>View SMS</span>
                      </button>
                    )}
                  </div>

                  <button
                    type="button"
                    onClick={() => onToggleComplete(rem.id)}
                    className={`min-h-[38px] px-3.5 rounded-xl text-xs font-semibold flex items-center gap-1.5 transition-colors ${
                      rem.completed
                        ? 'bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-400'
                        : 'bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white'
                    }`}
                  >
                    <Check className="w-3.5 h-3.5" />
                    <span>
                      {rem.completed
                        ? 'Completed'
                        : rem.type === 'bill'
                          ? 'Mark Paid'
                          : 'Mark Done'}
                    </span>
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
