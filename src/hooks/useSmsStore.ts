import { useEffect, useMemo, useRef, useState } from 'react';
import {
  createSeedData,
  DEFAULT_CLEANUP_SETTINGS,
  DEFAULT_CUSTOM_RULES,
} from '../data/seedMessages';
import {
  AppSection,
  CleanupSettings,
  CustomRule,
  InboxFilter,
  ParsedReminder,
  QuickSearchFilter,
  SimSlot,
  SmsCategory,
  SmsMessage,
  SmsThread,
  ThreadMeta,
} from '../types/sms';
import {
  exportToAndroidXml,
  exportToJson,
  importBackupContent,
  triggerFileDownload,
} from '../utils/backupRestore';
import {
  classifySmsMessage,
  normalizeThreadId,
  pickAvatarTone,
} from '../utils/smsParser';
import { smsMlClassifier } from '../utils/smsMlClassifier';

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

export interface HeadsUpNotification {
  id: string;
  threadId: string;
  senderName: string;
  body: string;
  category: SmsCategory;
  otpCode?: string;
}

export interface DeviceBatteryStatus {
  levelPercent: number | null;
  charging: boolean;
}

interface BatteryManagerLike extends EventTarget {
  level: number;
  charging: boolean;
}

interface NavigatorWithBattery extends Navigator {
  getBattery?: () => Promise<BatteryManagerLike>;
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

export function useSmsStore() {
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
  const [quickFilters, setQuickFilters] = useState<Set<QuickSearchFilter>>(() => new Set());
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [selectedThreadId, setSelectedThreadId] = useState<string | null>(null);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [modalMode, setModalMode] = useState<'compose' | 'simulate' | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [headsUp, setHeadsUp] = useState<HeadsUpNotification | null>(null);
  const [batteryStatus, setBatteryStatus] = useState<DeviceBatteryStatus>({
    levelPercent: null,
    charging: false,
  });

  // Observe real device battery state via the standard Web Battery Status API when available
  useEffect(() => {
    const nav = navigator as NavigatorWithBattery;
    if (typeof nav.getBattery !== 'function') return;

    let mounted = true;
    let manager: BatteryManagerLike | null = null;
    const syncBattery = () => {
      if (!mounted || !manager) return;
      setBatteryStatus({
        levelPercent: Math.round(manager.level * 100),
        charging: Boolean(manager.charging),
      });
    };

    nav
      .getBattery()
      .then((bat) => {
        if (!mounted) return;
        manager = bat;
        syncBattery();
        bat.addEventListener('levelchange', syncBattery);
        bat.addEventListener('chargingchange', syncBattery);
      })
      .catch(() => {
        // Battery API unavailable or restricted in current browser context
      });

    return () => {
      mounted = false;
      if (manager) {
        manager.removeEventListener('levelchange', syncBattery);
        manager.removeEventListener('chargingchange', syncBattery);
      }
    };
  }, []);

  const isBatterySaverActive =
    settings.batterySaverMode &&
    batteryStatus.levelPercent !== null &&
    batteryStatus.levelPercent < 20 &&
    !batteryStatus.charging;

  // Sync dark class on <html>
  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) root.classList.add('dark');
    else root.classList.remove('dark');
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

  const messagesRef = useRef<SmsMessage[]>(messages);
  messagesRef.current = messages;

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => {
      setToast((curr) => (curr === msg ? null : curr));
    }, 2600);
  };

  // Automatically purge expired non-starred OTP messages older than 24 hours when enabled
  useEffect(() => {
    if (!settings.autoDeleteOtpAfter24h) return;

    const DAY_MS = 24 * 60 * 60 * 1000;
    const purgeExpiredOtps = () => {
      const now = Date.now();
      const expiredIds = new Set(
        messagesRef.current
          .filter((m) => !m.starred && Boolean(m.otp) && now - m.timestamp >= DAY_MS)
          .map((m) => m.id)
      );
      if (expiredIds.size === 0) return;

      setMessages((prev) => prev.filter((m) => !expiredIds.has(m.id)));
      setSettings((prev) => ({
        ...prev,
        lastCleanupAt: now,
        lastCleanedCount: expiredIds.size,
      }));
      showToast(
        `Auto-deleted ${expiredIds.size} expired OTP ${expiredIds.size === 1 ? 'SMS' : 'messages'}`
      );
    };

    purgeExpiredOtps();
    const interval = window.setInterval(purgeExpiredOtps, 60_000);
    return () => window.clearInterval(interval);
  }, [settings.autoDeleteOtpAfter24h]);

  // Background non-urgent category sync & retention cadence (Promotions & Spam):
  // Runs every 60s normally, reduced 10x to every 10 minutes when Battery-Saving Mode is active (<20%)
  useEffect(() => {
    const cadenceMs = isBatterySaverActive ? 10 * 60_000 : 60_000;
    const interval = window.setInterval(() => {
      const now = Date.now();
      const DAY_MS = 24 * 60 * 60 * 1000;
      const expiredNonUrgentIds = new Set(
        messagesRef.current
          .filter((m) => {
            if (m.starred) return false;
            const ageMs = now - m.timestamp;
            if (
              settings.promoRetentionDays > 0 &&
              m.detectedCategory === 'promotions' &&
              ageMs > settings.promoRetentionDays * DAY_MS
            ) {
              return true;
            }
            if (
              settings.spamRetentionDays > 0 &&
              m.detectedCategory === 'spam' &&
              ageMs > settings.spamRetentionDays * DAY_MS
            ) {
              return true;
            }
            return false;
          })
          .map((m) => m.id)
      );
      if (expiredNonUrgentIds.size > 0) {
        setMessages((prev) => prev.filter((m) => !expiredNonUrgentIds.has(m.id)));
      }
    }, cadenceMs);

    return () => window.clearInterval(interval);
  }, [isBatterySaverActive, settings.promoRetentionDays, settings.spamRetentionDays]);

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

      const lastIncoming = [...sorted].reverse().find((m) => m.direction === 'incoming');
      const category: SmsCategory = meta.blocked
        ? 'spam'
        : meta.categoryOverride || (lastIncoming ? lastIncoming.detectedCategory : lastMessage.detectedCategory);

      const unreadCount = sorted.filter((m) => m.direction === 'incoming' && !m.read).length;
      const hasStarred = sorted.some((m) => m.starred);
      const latestOtp = lastMessage.otp;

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

  const toggleQuickFilter = (filter: QuickSearchFilter) => {
    setQuickFilters((prev) => {
      const next = new Set(prev);
      if (next.has(filter)) next.delete(filter);
      else next.add(filter);
      return next;
    });
  };

  const clearQuickFilters = () => setQuickFilters(new Set());

  const filteredThreads = useMemo(() => {
    const terms = searchQuery.trim().toLowerCase().split(/\s+/).filter(Boolean);
    const linkRegex = /(https?:\/\/|www\.)/i;
    const matchesQuick = (m: SmsMessage, filter: QuickSearchFilter): boolean => {
      switch (filter) {
        case 'otp':
          return Boolean(m.otp);
        case 'links':
          return linkRegex.test(m.body);
        case 'bills':
          return m.reminder?.type === 'bill';
        case 'starred':
          return m.starred;
        case 'unread':
          return m.direction === 'incoming' && !m.read;
      }
    };
    const activeQuickList = Array.from(quickFilters);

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

      if (activeQuickList.length > 0) {
        const hasAllQuick = activeQuickList.every((qf) =>
          t.messages.some((m) => matchesQuick(m, qf))
        );
        if (!hasAllQuick) return false;
      }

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
  }, [allThreads, activeFilter, unreadOnly, searchQuery, quickFilters]);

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
    setThreadMeta((prev) => {
      const current = prev[threadId];
      if (!current) return prev;
      return {
        ...prev,
        [threadId]: {
          ...current,
          draftText: '',
          preferredSimSlot: simSlot,
        },
      };
    });
    if (isScheduled) showToast('SMS scheduled for delivery');
  };

  const handleSaveDraft = (threadId: string, draftText: string) => {
    setThreadMeta((prev) => {
      const current = prev[threadId];
      if (!current || (current.draftText || '') === draftText) return prev;
      return {
        ...prev,
        [threadId]: {
          ...current,
          draftText,
        },
      };
    });
  };

  const handleSavePreferredSim = (threadId: string, simSlot: SimSlot) => {
    setThreadMeta((prev) => {
      const current = prev[threadId];
      if (!current || current.preferredSimSlot === simSlot) return prev;
      return {
        ...prev,
        [threadId]: {
          ...current,
          preferredSimSlot: simSlot,
        },
      };
    });
  };

  const handleRetryFailedMessage = (messageId: string) => {
    setMessages((prev) =>
      prev.map((m) =>
        m.id === messageId
          ? { ...m, deliveryStatus: 'delivered', timestamp: Date.now() }
          : m
      )
    );
    showToast('Retrying SMS delivery');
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

    const isNonUrgent =
      !parsed.otp &&
      (parsed.detectedCategory === 'promotions' || parsed.detectedCategory === 'spam');
    if (isBatterySaverActive && isNonUrgent) {
      return;
    }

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

  const handleMarkAllRead = () => {
    const unreadThreadIds = new Set(
      filteredThreads.filter((t) => t.unreadCount > 0).map((t) => t.meta.threadId)
    );
    if (unreadThreadIds.size === 0) return;
    setMessages((prev) =>
      prev.map((m) => (unreadThreadIds.has(m.threadId) && !m.read ? { ...m, read: true } : m))
    );
    setSelectedIds(new Set());
    showToast(
      `Marked ${unreadThreadIds.size} ${unreadThreadIds.size === 1 ? 'thread' : 'threads'} as read`
    );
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

  const handleRunCleanupNow = () => {
    const now = Date.now();
    const DAY_MS = 24 * 60 * 60 * 1000;
    const effectiveOtpDays = settings.autoDeleteOtpAfter24h ? 1 : settings.otpRetentionDays;
    const removedIds = new Set<string>();

    for (const m of messagesRef.current) {
      if (m.starred) continue;
      const ageMs = now - m.timestamp;
      if (effectiveOtpDays > 0 && m.otp && ageMs >= effectiveOtpDays * DAY_MS) {
        removedIds.add(m.id);
      } else if (
        settings.promoRetentionDays > 0 &&
        m.detectedCategory === 'promotions' &&
        ageMs > settings.promoRetentionDays * DAY_MS
      ) {
        removedIds.add(m.id);
      } else if (
        settings.spamRetentionDays > 0 &&
        m.detectedCategory === 'spam' &&
        ageMs > settings.spamRetentionDays * DAY_MS
      ) {
        removedIds.add(m.id);
      }
    }

    if (removedIds.size > 0) {
      setMessages((prev) => prev.filter((m) => !removedIds.has(m.id)));
    }

    setSettings((prev) => ({ ...prev, lastCleanupAt: now, lastCleanedCount: removedIds.size }));
    showToast(`Cleaned up ${removedIds.size} expired SMS`);
  };

  const handleAddRule = (rule: Omit<CustomRule, 'id'>) => {
    const created: CustomRule = { ...rule, id: `rule-${Date.now()}` };
    const nextRules = [created, ...rules];
    setRules(nextRules);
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

  return {
    messages,
    threadMeta,
    settings,
    setSettings,
    rules,
    manualReminders,
    completedReminderIds,
    dismissedOfferIds,
    darkMode,
    setDarkMode,
    activeSection,
    setActiveSection,
    activeFilter,
    setActiveFilter,
    searchQuery,
    setSearchQuery,
    quickFilters,
    toggleQuickFilter,
    clearQuickFilters,
    unreadOnly,
    setUnreadOnly,
    selectedThreadId,
    setSelectedThreadId,
    selectedIds,
    setSelectedIds,
    modalMode,
    setModalMode,
    toast,
    headsUp,
    setHeadsUp,
    batteryStatus,
    isBatterySaverActive,
    categoryCounts,
    filteredThreads,
    freshOtp,
    totalUnreadCount,
    pendingRemindersCount,
    activeThread,
    copyToClipboard,
    handleSelectThread,
    handleOpenThreadFromOtherTab,
    handleSendMessage,
    handleSaveDraft,
    handleSavePreferredSim,
    handleRetryFailedMessage,
    handleSendNewMessage,
    handleSimulateIncoming,
    handleSendScheduledNow,
    handleCancelScheduled,
    handleToggleStarMessage,
    handleDeleteMessage,
    handleTogglePinThread,
    handleToggleMuteThread,
    handleToggleArchiveThread,
    handleToggleBlockThread,
    handleMarkThreadUnread,
    handleDeleteThread,
    handleChangeThreadCategory,
    handleToggleSelectId,
    handleBatchMarkRead,
    handleMarkAllRead,
    handleBatchArchive,
    handleBatchDelete,
    handleBatchMoveCategory,
    handleToggleReminderComplete,
    handleAddManualReminder,
    handleDismissOffer,
    handleRunCleanupNow,
    handleAddRule,
    handleToggleRule,
    handleDeleteRule,
    handleExportXml,
    handleExportJson,
    handleImportBackup,
    handleResetDemoData,
  };
}
