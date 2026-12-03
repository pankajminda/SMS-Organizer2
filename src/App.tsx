import React, { useEffect, useMemo, useState } from 'react';
import {
  CalendarClock,
  Copy,
  MessageSquare,
  Moon,
  Settings,
  Sun,
  Tag,
  Wallet,
  X,
} from 'lucide-react';
import { ComposeModal } from './components/ComposeModal';
import { ConversationView } from './components/ConversationView';
import { FinancePassbook } from './components/FinancePassbook';
import { OffersVault } from './components/OffersVault';
import { RemindersHub } from './components/RemindersHub';
import { SettingsAndRules } from './components/SettingsAndRules';
import { ThreadList } from './components/ThreadList';
import {
  createSeedData,
  DEFAULT_CLEANUP_SETTINGS,
  DEFAULT_CUSTOM_RULES,
} from './data/seedMessages';
import {
  AppSection,
  CleanupSettings,
  CustomRule,
  InboxFilter,
  ParsedReminder,
  SimSlot,
  SmsCategory,
  SmsMessage,
  SmsThread,
  ThreadMeta,
} from './types/sms';
import {
  exportToAndroidXml,
  exportToJson,
  importBackupContent,
  triggerFileDownload,
} from './utils/backupRestore';
import {
  classifySmsMessage,
  normalizeThreadId,
  pickAvatarTone,
} from './utils/smsParser';
import { smsMlClassifier } from './utils/smsMlClassifier';

const STORAGE_KEY = 'sift_sms_state_v1';

interface PersistedState {
  messages: SmsMessage[];
  threadMeta: Record<string, ThreadMeta>;
  settings: CleanupSettings;
  rules: CustomRule[];
  manualReminders: ParsedReminder[];
  completedReminderIds: string[];
  dismissedOfferIds: string[];
  darkMode: boolean;
}

interface HeadsUpNotification {
  id: string;
  threadId: string;
  senderName: string;
  body: string;
  category: SmsCategory;
  otpCode?: string;
}

function loadInitialState(): PersistedState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<PersistedState>;
      if (Array.isArray(parsed.messages) && parsed.messages.length > 0 && parsed.threadMeta) {
        return {
          messages: parsed.messages,
          threadMeta: parsed.threadMeta,
          settings: { ...DEFAULT_CLEANUP_SETTINGS, ...(parsed.settings || {}) },
          rules: Array.isArray(parsed.rules) ? parsed.rules : DEFAULT_CUSTOM_RULES,
          manualReminders: Array.isArray(parsed.manualReminders) ? parsed.manualReminders : [],
          completedReminderIds: Array.isArray(parsed.completedReminderIds)
            ? parsed.completedReminderIds
            : [],
          dismissedOfferIds: Array.isArray(parsed.dismissedOfferIds)
            ? parsed.dismissedOfferIds
            : [],
          darkMode: Boolean(parsed.darkMode),
        };
      }
    }
  } catch {
    // Fall back to seed data
  }

  const seed = createSeedData();
  return {
    messages: seed.messages,
    threadMeta: seed.threadMeta,
    settings: DEFAULT_CLEANUP_SETTINGS,
    rules: DEFAULT_CUSTOM_RULES,
    manualReminders: [],
    completedReminderIds: [],
    dismissedOfferIds: [],
    darkMode: false,
  };
}

export default function App() {
  const initial = useMemo(() => loadInitialState(), []);

  const [messages, setMessages] = useState<SmsMessage[]>(initial.messages);
  const [threadMeta, setThreadMeta] = useState<Record<string, ThreadMeta>>(initial.threadMeta);
  const [settings, setSettings] = useState<CleanupSettings>(initial.settings);
  const [rules, setRules] = useState<CustomRule[]>(initial.rules);
  const [manualReminders, setManualReminders] = useState<ParsedReminder[]>(initial.manualReminders);
  const [completedReminderIds, setCompletedReminderIds] = useState<Set<string>>(
    () => new Set(initial.completedReminderIds)
  );
  const [dismissedOfferIds, setDismissedOfferIds] = useState<Set<string>>(
    () => new Set(initial.dismissedOfferIds)
  );
  const [darkMode, setDarkMode] = useState<boolean>(initial.darkMode);

  const [activeSection, setActiveSection] = useState<AppSection>('messages');
  const [activeFilter, setActiveFilter] = useState<InboxFilter>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [selectedThreadId, setSelectedThreadId] = useState<string | null>(null);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [modalMode, setModalMode] = useState<'compose' | 'simulate' | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [headsUp, setHeadsUp] = useState<HeadsUpNotification | null>(null);

  // Sync dark class on <html>
  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [darkMode]);

  // Persist to localStorage
  useEffect(() => {
    try {
      const payload: PersistedState = {
        messages,
        threadMeta,
        settings,
        rules,
        manualReminders,
        completedReminderIds: Array.from(completedReminderIds),
        dismissedOfferIds: Array.from(dismissedOfferIds),
        darkMode,
      };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Ignore storage quota errors
    }
  }, [
    messages,
    threadMeta,
    settings,
    rules,
    manualReminders,
    completedReminderIds,
    dismissedOfferIds,
    darkMode,
  ]);

  // Auto-deliver any scheduled messages whose scheduledFor time has arrived
  useEffect(() => {
    const interval = window.setInterval(() => {
      const now = Date.now();
      setMessages((prev) => {
        let changed = false;
        const next = prev.map((m) => {
          if (m.deliveryStatus === 'scheduled' && m.scheduledFor && m.scheduledFor <= now) {
            changed = true;
            return {
              ...m,
              timestamp: now,
              deliveryStatus: 'delivered' as const,
              scheduledFor: undefined,
            };
          }
          return m;
        });
        return changed ? next : prev;
      });
    }, 15000);
    return () => window.clearInterval(interval);
  }, []);

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => {
      setToast((curr) => (curr === msg ? null : curr));
    }, 2600);
  };

  const copyToClipboard = (text: string, label: string) => {
    if (navigator.clipboard?.writeText) {
      navigator.clipboard.writeText(text).catch(() => {});
    }
    showToast(`Copied ${label}`);
  };

  // Build sorted threads from messages + threadMeta
  const allThreads = useMemo<SmsThread[]>(() => {
    const grouped = new Map<string, SmsMessage[]>();
    for (const msg of messages) {
      const list = grouped.get(msg.threadId) || [];
      list.push(msg);
      grouped.set(msg.threadId, list);
    }

    const result: SmsThread[] = [];
    for (const [tid, list] of grouped.entries()) {
      const sorted = [...list].sort((a, b) => a.timestamp - b.timestamp);
      const lastMessage = sorted[sorted.length - 1];
      const existingMeta = threadMeta[tid];
      const meta: ThreadMeta = existingMeta || {
        threadId: tid,
        senderId: lastMessage.senderId,
        senderName: lastMessage.senderName,
        pinned: false,
        archived: false,
        muted: false,
        blocked: false,
        avatarTone: pickAvatarTone(lastMessage.senderName),
      };

      // Thread category uses override if present, else blocked -> spam, else last incoming message category
      const lastIncoming = [...sorted].reverse().find((m) => m.direction === 'incoming');
      const category: SmsCategory = meta.blocked
        ? 'spam'
        : meta.categoryOverride || (lastIncoming ? lastIncoming.detectedCategory : lastMessage.detectedCategory);

      const unreadCount = sorted.filter((m) => m.direction === 'incoming' && !m.read).length;
      const hasStarred = sorted.some((m) => m.starred);
      const latestOtp = [...sorted].reverse().find((m) => m.otp)?.otp;

      result.push({
        meta,
        category,
        messages: sorted,
        lastMessage,
        unreadCount,
        hasStarred,
        latestOtp,
      });
    }

    // Sort: Pinned first, then newest message first
    result.sort((a, b) => {
      if (a.meta.pinned !== b.meta.pinned) return a.meta.pinned ? -1 : 1;
      return b.lastMessage.timestamp - a.lastMessage.timestamp;
    });

    return result;
  }, [messages, threadMeta]);

  // Select first thread automatically on large desktop viewport if none selected
  useEffect(() => {
    if (!selectedThreadId && allThreads.length > 0 && window.innerWidth >= 1024) {
      const firstActive = allThreads.find((t) => !t.meta.archived && t.category !== 'spam');
      if (firstActive) setSelectedThreadId(firstActive.meta.threadId);
    }
  }, [allThreads, selectedThreadId]);

  const categoryCounts = useMemo<Record<InboxFilter, number>>(() => {
    const counts: Record<InboxFilter, number> = {
      all: 0,
      personal: 0,
      transactions: 0,
      promotions: 0,
      starred: 0,
      archived: 0,
      spam: 0,
    };
    for (const t of allThreads) {
      if (t.meta.archived) {
        counts.archived++;
        continue;
      }
      if (t.category === 'spam') {
        counts.spam++;
        continue;
      }
      counts.all++;
      if (t.category === 'personal') counts.personal++;
      if (t.category === 'transactions') counts.transactions++;
      if (t.category === 'promotions') counts.promotions++;
      if (t.hasStarred) counts.starred++;
    }
    return counts;
  }, [allThreads]);

  const filteredThreads = useMemo(() => {
    const terms = searchQuery.trim().toLowerCase().split(/\s+/).filter(Boolean);
    return allThreads.filter((t) => {
      if (activeFilter === 'archived') {
        if (!t.meta.archived) return false;
      } else if (activeFilter === 'spam') {
        if (t.meta.archived || t.category !== 'spam') return false;
      } else if (activeFilter === 'starred') {
        if (t.meta.archived || !t.hasStarred) return false;
      } else {
        if (t.meta.archived || t.category === 'spam') return false;
        if (activeFilter !== 'all' && t.category !== activeFilter) return false;
      }

      if (unreadOnly && t.unreadCount === 0) return false;

      if (terms.length > 0) {
        const senderText = `${t.meta.senderName} ${t.meta.senderId}`.toLowerCase();
        const hitSender = terms.every((term) => senderText.includes(term));
        const hitMsg = t.messages.some((m) => {
          const bodyLower = m.body.toLowerCase();
          return terms.every((term) => bodyLower.includes(term));
        });
        if (!hitSender && !hitMsg) return false;
      }

      return true;
    });
  }, [allThreads, activeFilter, unreadOnly, searchQuery]);

  // Most recent fresh OTP (within last 60 minutes)
  const freshOtp = useMemo(() => {
    const cutoff = Date.now() - 60 * 60 * 1000;
    const recent = [...messages]
      .filter((m) => m.otp && m.timestamp >= cutoff)
      .sort((a, b) => b.timestamp - a.timestamp)[0];
    if (!recent || !recent.otp) return undefined;
    return {
      code: recent.otp.code,
      service: recent.otp.service,
      threadId: recent.threadId,
      expiresAt: recent.otp.expiresAt,
    };
  }, [messages]);

  const totalUnreadCount = useMemo(
    () =>
      allThreads
        .filter((t) => !t.meta.archived && t.category !== 'spam')
        .reduce((acc, t) => acc + t.unreadCount, 0),
    [allThreads]
  );

  const pendingRemindersCount = useMemo(() => {
    const fromSms = messages.filter((m) => m.reminder && !completedReminderIds.has(m.reminder.id)).length;
    const fromManual = manualReminders.filter((r) => !completedReminderIds.has(r.id)).length;
    return fromSms + fromManual;
  }, [messages, manualReminders, completedReminderIds]);

  const activeThread = useMemo(
    () => allThreads.find((t) => t.meta.threadId === selectedThreadId) || null,
    [allThreads, selectedThreadId]
  );

  // Handlers
  const handleSelectThread = (threadId: string) => {
    setSelectedThreadId(threadId);
    setMessages((prev) =>
      prev.map((m) => (m.threadId === threadId && !m.read ? { ...m, read: true } : m))
    );
  };

  const handleOpenThreadFromOtherTab = (threadId: string) => {
    setActiveSection('messages');
    setActiveFilter('all');
    handleSelectThread(threadId);
  };

  const handleSendMessage = (
    threadId: string,
    body: string,
    simSlot: SimSlot,
    scheduledFor?: number
  ) => {
    const meta = threadMeta[threadId];
    const isScheduled = Boolean(scheduledFor && scheduledFor > Date.now());
    const newMsg = classifySmsMessage(
      {
        id: `m-out-${Date.now()}`,
        senderId: meta?.senderId || threadId,
        senderName: meta?.senderName || threadId,
        body,
        timestamp: Date.now(),
        direction: 'outgoing',
        read: true,
        simSlot,
        scheduledFor: isScheduled ? scheduledFor : undefined,
        deliveryStatus: isScheduled ? 'scheduled' : 'delivered',
      },
      rules,
      {
        autoExtractFinance: settings.autoExtractFinance,
        autoExtractReminders: settings.autoExtractReminders,
      }
    );

    setMessages((prev) => [...prev, newMsg]);
    if (isScheduled) {
      showToast('SMS scheduled for delivery');
    }
  };

  const handleSendNewMessage = (
    senderId: string,
    senderName: string,
    body: string,
    simSlot: SimSlot,
    scheduledFor?: number
  ) => {
    const tid = normalizeThreadId(senderId);
    setThreadMeta((prev) => {
      if (prev[tid]) return prev;
      return {
        ...prev,
        [tid]: {
          threadId: tid,
          senderId,
          senderName: senderName || senderId,
          pinned: false,
          archived: false,
          muted: false,
          blocked: false,
          avatarTone: pickAvatarTone(senderName || senderId),
        },
      };
    });

    const isScheduled = Boolean(scheduledFor && scheduledFor > Date.now());
    const newMsg = classifySmsMessage(
      {
        id: `m-new-${Date.now()}`,
        senderId,
        senderName,
        body,
        timestamp: Date.now(),
        direction: 'outgoing',
        read: true,
        simSlot,
        scheduledFor: isScheduled ? scheduledFor : undefined,
        deliveryStatus: isScheduled ? 'scheduled' : 'delivered',
      },
      rules,
      {
        autoExtractFinance: settings.autoExtractFinance,
        autoExtractReminders: settings.autoExtractReminders,
      }
    );

    setMessages((prev) => [...prev, newMsg]);
    setActiveSection('messages');
    setSelectedThreadId(tid);
    showToast(isScheduled ? 'Scheduled SMS created' : `Sent to ${senderName || senderId}`);
  };

  const handleSimulateIncoming = (
    senderId: string,
    senderName: string,
    body: string,
    simSlot: SimSlot
  ) => {
    const parsed = classifySmsMessage(
      {
        id: `m-sim-${Date.now()}`,
        senderId,
        senderName: senderName || undefined,
        body,
        timestamp: Date.now(),
        direction: 'incoming',
        read: false,
        simSlot,
      },
      rules,
      {
        autoExtractFinance: settings.autoExtractFinance,
        autoExtractReminders: settings.autoExtractReminders,
      }
    );

    setThreadMeta((prev) => {
      if (prev[parsed.threadId]) return prev;
      return {
        ...prev,
        [parsed.threadId]: {
          threadId: parsed.threadId,
          senderId: parsed.senderId,
          senderName: parsed.senderName,
          pinned: false,
          archived: false,
          muted: false,
          blocked: false,
          avatarTone: pickAvatarTone(parsed.senderName),
        },
      };
    });

    setMessages((prev) => [...prev, parsed]);

    // Trigger Android-style Heads-Up notification banner
    const notif: HeadsUpNotification = {
      id: parsed.id,
      threadId: parsed.threadId,
      senderName: parsed.senderName,
      body: parsed.body,
      category: parsed.detectedCategory,
      otpCode: parsed.otp?.code,
    };
    setHeadsUp(notif);
    window.setTimeout(() => {
      setHeadsUp((curr) => (curr?.id === notif.id ? null : curr));
    }, 7000);
  };

  const handleSendScheduledNow = (messageId: string) => {
    setMessages((prev) =>
      prev.map((m) =>
        m.id === messageId
          ? { ...m, timestamp: Date.now(), scheduledFor: undefined, deliveryStatus: 'delivered' }
          : m
      )
    );
    showToast('Scheduled SMS sent');
  };

  const handleCancelScheduled = (messageId: string) => {
    setMessages((prev) => prev.filter((m) => m.id !== messageId));
    showToast('Scheduled SMS cancelled');
  };

  const handleToggleStarMessage = (messageId: string) => {
    setMessages((prev) =>
      prev.map((m) => (m.id === messageId ? { ...m, starred: !m.starred } : m))
    );
  };

  const handleDeleteMessage = (messageId: string) => {
    setMessages((prev) => prev.filter((m) => m.id !== messageId));
  };

  const patchThreadMeta = (threadId: string, updater: (meta: ThreadMeta) => ThreadMeta) => {
    setThreadMeta((prev) => {
      const current = prev[threadId];
      if (!current) return prev;
      return { ...prev, [threadId]: updater(current) };
    });
  };

  const handleTogglePinThread = (threadId: string) => {
    patchThreadMeta(threadId, (m) => ({ ...m, pinned: !m.pinned }));
  };

  const handleToggleMuteThread = (threadId: string) => {
    patchThreadMeta(threadId, (m) => ({ ...m, muted: !m.muted }));
  };

  const handleToggleArchiveThread = (threadId: string) => {
    patchThreadMeta(threadId, (m) => ({ ...m, archived: !m.archived }));
    showToast('Updated archive status');
  };

  const handleToggleBlockThread = (threadId: string) => {
    const currentlyBlocked = Boolean(threadMeta[threadId]?.blocked);
    patchThreadMeta(threadId, (m) => ({
      ...m,
      blocked: !m.blocked,
      categoryOverride: !m.blocked ? 'spam' : undefined,
    }));
    if (!currentlyBlocked) {
      messages
        .filter((m) => m.threadId === threadId && m.direction === 'incoming')
        .slice(-5)
        .forEach((m) => smsMlClassifier.trainOnExample(threadId, m.body, 'spam', 3.5));
    }
  };

  const handleMarkThreadUnread = (threadId: string) => {
    setMessages((prev) => {
      const idx = [...prev].reverse().findIndex((m) => m.threadId === threadId && m.direction === 'incoming');
      if (idx === -1) return prev;
      const actualIdx = prev.length - 1 - idx;
      return prev.map((m, i) => (i === actualIdx ? { ...m, read: false } : m));
    });
    setSelectedThreadId(null);
  };

  const handleDeleteThread = (threadId: string) => {
    setMessages((prev) => prev.filter((m) => m.threadId !== threadId));
    setSelectedThreadId((curr) => (curr === threadId ? null : curr));
    showToast('Conversation deleted');
  };

  const handleChangeThreadCategory = (threadId: string, category: SmsCategory) => {
    patchThreadMeta(threadId, (m) => ({
      ...m,
      categoryOverride: category,
      blocked: category === 'spam' ? m.blocked : false,
    }));
    messages
      .filter((m) => m.threadId === threadId && m.direction === 'incoming')
      .slice(-5)
      .forEach((m) => smsMlClassifier.trainOnExample(threadId, m.body, category, 3.0));
    showToast(`Moved sender to ${category} & trained ML model`);
  };

  // Multi-select batch actions
  const handleToggleSelectId = (threadId: string) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(threadId)) next.delete(threadId);
      else next.add(threadId);
      return next;
    });
  };

  const handleBatchMarkRead = () => {
    setMessages((prev) =>
      prev.map((m) => (selectedIds.has(m.threadId) ? { ...m, read: true } : m))
    );
    setSelectedIds(new Set());
    showToast('Marked selected as read');
  };

  const handleBatchArchive = () => {
    setThreadMeta((prev) => {
      const next = { ...prev };
      for (const tid of selectedIds) {
        if (next[tid]) next[tid] = { ...next[tid], archived: true };
      }
      return next;
    });
    setSelectedIds(new Set());
    showToast('Archived selected threads');
  };

  const handleBatchDelete = () => {
    setMessages((prev) => prev.filter((m) => !selectedIds.has(m.threadId)));
    if (selectedThreadId && selectedIds.has(selectedThreadId)) {
      setSelectedThreadId(null);
    }
    setSelectedIds(new Set());
    showToast('Deleted selected conversations');
  };

  const handleBatchMoveCategory = (category: SmsCategory) => {
    setThreadMeta((prev) => {
      const next = { ...prev };
      for (const tid of selectedIds) {
        if (next[tid]) next[tid] = { ...next[tid], categoryOverride: category };
      }
      return next;
    });
    setSelectedIds(new Set());
    showToast(`Moved selected to ${category}`);
  };

  // Reminders & Offers
  const handleToggleReminderComplete = (reminderId: string) => {
    setCompletedReminderIds((prev) => {
      const next = new Set(prev);
      if (next.has(reminderId)) next.delete(reminderId);
      else next.add(reminderId);
      return next;
    });
  };

  const handleAddManualReminder = (
    reminder: Omit<ParsedReminder, 'id' | 'messageId' | 'completed'>
  ) => {
    const newRem: ParsedReminder = {
      ...reminder,
      id: `rem-man-${Date.now()}`,
      messageId: 'manual',
      completed: false,
      isManual: true,
    };
    setManualReminders((prev) => [newRem, ...prev]);
    showToast('Reminder saved');
  };

  const handleDismissOffer = (offerId: string) => {
    setDismissedOfferIds((prev) => new Set(prev).add(offerId));
  };

  // Cleanup & Rules & Backup
  const handleRunCleanupNow = () => {
    const now = Date.now();
    const DAY_MS = 24 * 60 * 60 * 1000;
    let removed = 0;

    setMessages((prev) =>
      prev.filter((m) => {
        if (m.starred) return true;
        const ageMs = now - m.timestamp;
        if (settings.otpRetentionDays > 0 && m.otp && ageMs > settings.otpRetentionDays * DAY_MS) {
          removed++;
          return false;
        }
        if (
          settings.promoRetentionDays > 0 &&
          m.detectedCategory === 'promotions' &&
          ageMs > settings.promoRetentionDays * DAY_MS
        ) {
          removed++;
          return false;
        }
        if (
          settings.spamRetentionDays > 0 &&
          m.detectedCategory === 'spam' &&
          ageMs > settings.spamRetentionDays * DAY_MS
        ) {
          removed++;
          return false;
        }
        return true;
      })
    );

    setSettings((prev) => ({ ...prev, lastCleanupAt: now, lastCleanedCount: removed }));
    showToast(`Cleaned up ${removed} expired SMS`);
  };

  const handleAddRule = (rule: Omit<CustomRule, 'id'>) => {
    const created: CustomRule = { ...rule, id: `rule-${Date.now()}` };
    const nextRules = [created, ...rules];
    setRules(nextRules);
    // Re-classify existing messages with the new rule
    setMessages((prev) =>
      prev.map((m) =>
        classifySmsMessage(
          {
            id: m.id,
            senderId: m.senderId,
            senderName: m.senderName,
            body: m.body,
            timestamp: m.timestamp,
            direction: m.direction,
            read: m.read,
            starred: m.starred,
            simSlot: m.simSlot,
            scheduledFor: m.scheduledFor,
            deliveryStatus: m.deliveryStatus,
          },
          nextRules
        )
      )
    );
    showToast('Rule added and applied');
  };

  const handleToggleRule = (ruleId: string) => {
    setRules((prev) => prev.map((r) => (r.id === ruleId ? { ...r, enabled: !r.enabled } : r)));
  };

  const handleDeleteRule = (ruleId: string) => {
    setRules((prev) => prev.filter((r) => r.id !== ruleId));
  };

  const handleExportXml = () => {
    const xml = exportToAndroidXml(messages);
    triggerFileDownload(`sms-organizer2-backup-${new Date().toISOString().slice(0, 10)}.xml`, xml, 'application/xml');
    showToast('Exported Android SMS XML backup');
  };

  const handleExportJson = () => {
    const json = exportToJson(messages, threadMeta, rules);
    triggerFileDownload(`sms-organizer2-backup-${new Date().toISOString().slice(0, 10)}.json`, json, 'application/json');
    showToast('Exported JSON backup');
  };

  const handleImportBackup = (rawContent: string) => {
    try {
      const { messages: imported, format, count } = importBackupContent(rawContent, rules);
      setThreadMeta((prev) => {
        const next = { ...prev };
        for (const msg of imported) {
          if (!next[msg.threadId]) {
            next[msg.threadId] = {
              threadId: msg.threadId,
              senderId: msg.senderId,
              senderName: msg.senderName,
              pinned: false,
              archived: false,
              muted: false,
              blocked: false,
              avatarTone: pickAvatarTone(msg.senderName),
            };
          }
        }
        return next;
      });
      setMessages((prev) => {
        const existingIds = new Set(prev.map((m) => m.id));
        const unique = imported.filter((m) => !existingIds.has(m.id));
        return [...prev, ...unique];
      });
      showToast(`Imported ${count} messages from ${format.toUpperCase()}`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Failed to parse backup file');
    }
  };

  const handleResetDemoData = () => {
    const fresh = createSeedData();
    setMessages(fresh.messages);
    setThreadMeta(fresh.threadMeta);
    setSettings(DEFAULT_CLEANUP_SETTINGS);
    setRules(DEFAULT_CUSTOM_RULES);
    setManualReminders([]);
    setCompletedReminderIds(new Set());
    setDismissedOfferIds(new Set());
    setSelectedThreadId(null);
    showToast('Restored sample inbox');
  };

  const NAV_ITEMS: Array<{
    id: AppSection;
    label: string;
    icon: React.ComponentType<{ className?: string }>;
    count?: number;
  }> = [
    { id: 'messages', label: 'Messages', icon: MessageSquare, count: totalUnreadCount },
    { id: 'finance', label: 'Finance', icon: Wallet },
    { id: 'reminders', label: 'Reminders', icon: CalendarClock, count: pendingRemindersCount },
    { id: 'offers', label: 'Offers', icon: Tag },
    { id: 'settings', label: 'Rules', icon: Settings },
  ];

  const isMobileConversationOpen = activeSection === 'messages' && selectedThreadId !== null;

  return (
    <div className="h-[100dvh] w-full flex flex-col lg:flex-row overflow-hidden bg-slate-50 dark:bg-[#0B1117] text-slate-900 dark:text-slate-100">
      {/* Desktop Left Navigation Rail */}
      <aside className="hidden lg:flex flex-col justify-between w-60 shrink-0 bg-white dark:bg-[#0F161E] border-r border-slate-200 dark:border-slate-800/90 px-3.5 py-5">
        <div className="space-y-6">
          {/* Brand Wordmark */}
          <div className="px-2.5 flex items-center justify-between">
            <span className="font-display text-lg font-bold tracking-tight text-slate-950 dark:text-white whitespace-nowrap">
              SMS Organizer2
            </span>
          </div>

          {/* Primary Nav */}
          <nav className="space-y-1" aria-label="Main navigation">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveSection(item.id)}
                  className={`w-full min-h-[44px] px-3 rounded-xl flex items-center justify-between gap-3 text-sm font-medium transition-colors whitespace-nowrap ${
                    active
                      ? 'bg-blue-50 dark:bg-blue-950/60 text-blue-700 dark:text-blue-300 font-semibold'
                      : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800/70 hover:text-slate-900 dark:hover:text-slate-100'
                  }`}
                >
                  <span className="flex items-center gap-3">
                    <Icon className="w-[18px] h-[18px]" />
                    <span>{item.label}</span>
                  </span>
                  {item.count !== undefined && item.count > 0 && (
                    <span className="text-xs font-mono tabular-nums text-blue-600 dark:text-blue-400 font-semibold">
                      {item.count}
                    </span>
                  )}
                </button>
              );
            })}
          </nav>
        </div>

        {/* Bottom Theme Toggle */}
        <div className="pt-4 border-t border-slate-100 dark:border-slate-800/80">
          <button
            type="button"
            onClick={() => setDarkMode((d) => !d)}
            className="w-full min-h-[42px] px-3 rounded-xl flex items-center gap-3 text-xs font-medium text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800/70 hover:text-slate-900 dark:hover:text-slate-100 transition-colors"
          >
            {darkMode ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4" />}
            <span>{darkMode ? 'Light mode' : 'Dark mode'}</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 min-w-0 min-h-0 flex flex-col overflow-hidden relative">
        {activeSection === 'messages' && (
          <div className="flex-1 min-h-0 flex overflow-hidden">
            {/* Thread List Pane */}
            <div
              className={`${
                isMobileConversationOpen ? 'hidden lg:flex' : 'flex'
              } flex-col w-full lg:w-[390px] xl:w-[420px] shrink-0 h-full pb-16 lg:pb-0`}
            >
              <ThreadList
                threads={filteredThreads}
                activeFilter={activeFilter}
                onFilterChange={setActiveFilter}
                searchQuery={searchQuery}
                onSearchChange={setSearchQuery}
                unreadOnly={unreadOnly}
                onToggleUnreadOnly={() => setUnreadOnly((v) => !v)}
                selectedThreadId={selectedThreadId}
                onSelectThread={handleSelectThread}
                categoryCounts={categoryCounts}
                selectedIds={selectedIds}
                onToggleSelectId={handleToggleSelectId}
                onClearSelection={() => setSelectedIds(new Set())}
                onBatchMarkRead={handleBatchMarkRead}
                onBatchArchive={handleBatchArchive}
                onBatchDelete={handleBatchDelete}
                onBatchMoveCategory={handleBatchMoveCategory}
                onCopyOtp={(code, service) => copyToClipboard(code, `${service} OTP ${code}`)}
                onOpenCompose={() => setModalMode('compose')}
                onOpenSimulator={() => setModalMode('simulate')}
                showOtpBanner={settings.showOtpBanner}
                freshOtp={freshOtp}
              />
            </div>

            {/* Active Conversation Pane */}
            <div
              className={`${
                isMobileConversationOpen ? 'flex' : 'hidden lg:flex'
              } flex-col flex-1 min-w-0 h-full`}
            >
              <ConversationView
                thread={activeThread}
                settings={settings}
                onBack={() => setSelectedThreadId(null)}
                onSendMessage={handleSendMessage}
                onSendScheduledNow={handleSendScheduledNow}
                onCancelScheduled={handleCancelScheduled}
                onToggleStarMessage={handleToggleStarMessage}
                onDeleteMessage={handleDeleteMessage}
                onTogglePinThread={handleTogglePinThread}
                onToggleMuteThread={handleToggleMuteThread}
                onToggleArchiveThread={handleToggleArchiveThread}
                onToggleBlockThread={handleToggleBlockThread}
                onMarkThreadUnread={handleMarkThreadUnread}
                onDeleteThread={handleDeleteThread}
                onChangeThreadCategory={handleChangeThreadCategory}
                onCopyText={copyToClipboard}
                onMarkReminderDone={handleToggleReminderComplete}
                completedReminderIds={completedReminderIds}
              />
            </div>
          </div>
        )}

        {activeSection === 'finance' && (
          <FinancePassbook messages={messages} onOpenThread={handleOpenThreadFromOtherTab} />
        )}

        {activeSection === 'reminders' && (
          <RemindersHub
            messages={messages}
            manualReminders={manualReminders}
            completedIds={completedReminderIds}
            onToggleComplete={handleToggleReminderComplete}
            onAddManualReminder={handleAddManualReminder}
            onOpenThread={handleOpenThreadFromOtherTab}
            onCopyText={copyToClipboard}
          />
        )}

        {activeSection === 'offers' && (
          <OffersVault
            messages={messages}
            dismissedOfferIds={dismissedOfferIds}
            onDismissOffer={handleDismissOffer}
            onOpenThread={handleOpenThreadFromOtherTab}
            onCopyCode={(code, brand) => copyToClipboard(code, `${brand} code ${code}`)}
          />
        )}

        {activeSection === 'settings' && (
          <SettingsAndRules
            messages={messages}
            threadMeta={threadMeta}
            settings={settings}
            onUpdateSettings={(patch) => setSettings((prev) => ({ ...prev, ...patch }))}
            rules={rules}
            onAddRule={handleAddRule}
            onToggleRule={handleToggleRule}
            onDeleteRule={handleDeleteRule}
            onRunCleanupNow={handleRunCleanupNow}
            onUnblockThread={handleToggleBlockThread}
            onExportXml={handleExportXml}
            onExportJson={handleExportJson}
            onImportBackup={handleImportBackup}
            onResetDemoData={handleResetDemoData}
            darkMode={darkMode}
            onToggleDarkMode={() => setDarkMode((d) => !d)}
          />
        )}
      </main>

      {/* Mobile Fixed Bottom Navigation Bar (hidden when inside active chat conversation) */}
      {!isMobileConversationOpen && (
        <nav
          aria-label="Mobile navigation"
          className="lg:hidden fixed bottom-0 left-0 right-0 z-30 bg-white/95 dark:bg-[#0F161E]/95 backdrop-blur-md border-t border-slate-200 dark:border-slate-800 pb-safe"
        >
          <div className="grid grid-cols-5 h-16">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveSection(item.id)}
                  className={`flex flex-col items-center justify-center gap-1 transition-colors relative ${
                    active
                      ? 'text-blue-600 dark:text-blue-400'
                      : 'text-slate-500 dark:text-slate-400'
                  }`}
                >
                  <Icon className="w-5 h-5" />
                  <span className="text-[10px] font-semibold tracking-tight">{item.label}</span>
                  {item.count !== undefined && item.count > 0 && (
                    <span className="absolute top-1.5 right-1/2 translate-x-4 text-[10px] font-mono font-bold text-blue-600 dark:text-blue-400 tabular-nums">
                      {item.count}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </nav>
      )}

      {/* Android-style Heads-Up Incoming SMS Notification Banner */}
      {headsUp && (
        <div className="fixed top-4 right-4 left-4 sm:left-auto sm:w-96 z-50 rounded-2xl bg-slate-900 dark:bg-slate-800 text-white p-4 shadow-2xl border border-slate-700/80 space-y-3">
          <div className="flex items-start justify-between gap-3">
            <div className="min-w-0">
              <div className="text-xs text-blue-300 font-medium capitalize">
                New SMS · Sorted into {headsUp.category}
              </div>
              <div className="text-sm font-bold truncate mt-0.5">{headsUp.senderName}</div>
            </div>
            <button
              type="button"
              onClick={() => setHeadsUp(null)}
              className="p-1 text-slate-400 hover:text-white"
              aria-label="Dismiss notification"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
          <p className="text-xs text-slate-200 line-clamp-2 leading-relaxed">{headsUp.body}</p>
          <div className="flex items-center justify-end gap-2 pt-0.5">
            {headsUp.otpCode && (
              <button
                type="button"
                onClick={() => {
                  copyToClipboard(headsUp.otpCode!, `OTP ${headsUp.otpCode}`);
                  setHeadsUp(null);
                }}
                className="min-h-[34px] px-3 rounded-lg bg-blue-500 hover:bg-blue-400 text-white text-xs font-bold flex items-center gap-1.5"
              >
                <Copy className="w-3.5 h-3.5" />
                <span className="font-mono">Copy {headsUp.otpCode}</span>
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                handleOpenThreadFromOtherTab(headsUp.threadId);
                setHeadsUp(null);
              }}
              className="min-h-[34px] px-3 rounded-lg bg-slate-800 dark:bg-slate-700 hover:bg-slate-700 text-white text-xs font-semibold"
            >
              Open
            </button>
          </div>
        </div>
      )}

      {/* Compose / Incoming SMS Simulator Modal */}
      {modalMode && (
        <ComposeModal
          mode={modalMode}
          defaultSim={settings.defaultSim}
          customRules={rules}
          onClose={() => setModalMode(null)}
          onSendNewMessage={handleSendNewMessage}
          onSimulateIncoming={handleSimulateIncoming}
        />
      )}

      {/* Subtle Toast Confirmation */}
      {toast && (
        <div
          role="status"
          className="fixed bottom-20 lg:bottom-6 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-xl bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-950 text-xs font-semibold shadow-lg whitespace-nowrap"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
