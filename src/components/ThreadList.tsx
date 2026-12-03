import React, { useEffect, useRef, useState } from 'react';
import {
  Archive,
  BellOff,
  Check,
  CheckCheck,
  CheckSquare,
  Copy,
  MailOpen,
  MoreVertical,
  Pin,
  Plus,
  Search,
  ShieldAlert,
  SlidersHorizontal,
  Sparkles,
  Star,
  Trash2,
  X,
} from 'lucide-react';
import { InboxFilter, QuickSearchFilter, SmsCategory, SmsThread } from '../types/sms';
import { formatCurrency, formatRelativeTime } from '../utils/smsParser';

interface ThreadListProps {
  threads: SmsThread[];
  activeFilter: InboxFilter;
  onFilterChange: (filter: InboxFilter) => void;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  quickFilters: Set<QuickSearchFilter>;
  onToggleQuickFilter: (filter: QuickSearchFilter) => void;
  onClearQuickFilters: () => void;
  unreadOnly: boolean;
  onToggleUnreadOnly: () => void;
  selectedThreadId: string | null;
  onSelectThread: (threadId: string) => void;
  categoryCounts: Record<InboxFilter, number>;
  selectedIds: Set<string>;
  onToggleSelectId: (threadId: string) => void;
  onClearSelection: () => void;
  onBatchMarkRead: () => void;
  onMarkAllRead: () => void;
  onBatchArchive: () => void;
  onBatchDelete: () => void;
  onBatchMoveCategory: (cat: SmsCategory) => void;
  onCopyOtp: (code: string, service: string) => void;
  onOpenCompose: () => void;
  onOpenSimulator: () => void;
  showOtpBanner: boolean;
  freshOtp?: { code: string; service: string; threadId: string; expiresAt: number };
}

const FILTER_TABS: Array<{ id: InboxFilter; label: string }> = [
  { id: 'all', label: 'All' },
  { id: 'personal', label: 'Personal' },
  { id: 'transactions', label: 'Transactions' },
  { id: 'promotions', label: 'Promotions' },
  { id: 'starred', label: 'Starred' },
  { id: 'archived', label: 'Archived' },
  { id: 'spam', label: 'Spam' },
];

const QUICK_FILTER_CHIPS: Array<{ id: QuickSearchFilter; label: string }> = [
  { id: 'otp', label: 'OTPs' },
  { id: 'links', label: 'Links' },
  { id: 'bills', label: 'Bills' },
  { id: 'starred', label: 'Starred' },
  { id: 'unread', label: 'Unread' },
];

function getInitials(name: string): string {
  const cleaned = name.replace(/[^a-zA-Z0-9\s]/g, '').trim();
  const parts = cleaned.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return cleaned.slice(0, 2).toUpperCase() || 'SM';
}

function categoryLabel(cat: SmsCategory): string {
  switch (cat) {
    case 'personal':
      return 'Personal';
    case 'transactions':
      return 'Transactions';
    case 'promotions':
      return 'Promotions';
    case 'spam':
      return 'Spam';
  }
}

function getSearchTerms(query: string): string[] {
  return query
    .trim()
    .split(/\s+/)
    .filter(Boolean);
}

function buildMatchSnippet(body: string, terms: string[]): string {
  if (terms.length === 0 || body.length <= 90) return body;
  const lower = body.toLowerCase();
  let earliest = -1;
  for (const term of terms) {
    const idx = lower.indexOf(term.toLowerCase());
    if (idx !== -1 && (earliest === -1 || idx < earliest)) {
      earliest = idx;
    }
  }
  if (earliest <= 42) return body;
  const start = Math.max(0, earliest - 26);
  const spaceAfter = body.indexOf(' ', start);
  const cleanStart = spaceAfter !== -1 && spaceAfter < earliest ? spaceAfter + 1 : start;
  return `…${body.slice(cleanStart)}`;
}

function renderHighlightedText(text: string, terms: string[]): React.ReactNode {
  if (terms.length === 0 || !text) return text;
  const escaped = terms
    .slice()
    .sort((a, b) => b.length - a.length)
    .map((t) => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
  const regex = new RegExp(`(${escaped.join('|')})`, 'gi');
  const parts = text.split(regex);
  if (parts.length === 1) return text;

  const lowerSet = new Set(terms.map((t) => t.toLowerCase()));
  return parts.map((part, idx) =>
    lowerSet.has(part.toLowerCase()) ? (
      <mark
        key={idx}
        className="bg-blue-100 dark:bg-blue-500/30 text-blue-950 dark:text-blue-100 font-semibold rounded px-0.5"
      >
        {part}
      </mark>
    ) : (
      <React.Fragment key={idx}>{part}</React.Fragment>
    )
  );
}

export const ThreadList: React.FC<ThreadListProps> = ({
  threads,
  activeFilter,
  onFilterChange,
  searchQuery,
  onSearchChange,
  quickFilters,
  onToggleQuickFilter,
  onClearQuickFilters,
  unreadOnly,
  onToggleUnreadOnly,
  selectedThreadId,
  onSelectThread,
  categoryCounts,
  selectedIds,
  onToggleSelectId,
  onClearSelection,
  onBatchMarkRead,
  onMarkAllRead,
  onBatchArchive,
  onBatchDelete,
  onBatchMoveCategory,
  onCopyOtp,
  onOpenCompose,
  onOpenSimulator,
  showOtpBanner,
  freshOtp,
}) => {
  const isSelecting = selectedIds.size > 0;
  const searchTerms = getSearchTerms(searchQuery);
  const unreadThreadsCount = threads.filter((t) => t.unreadCount > 0).length;
  const [showHeaderMenu, setShowHeaderMenu] = useState(false);
  const [showQuickFilters, setShowQuickFilters] = useState(false);
  const headerMenuRef = useRef<HTMLDivElement | null>(null);
  const hasQuickFilters = quickFilters.size > 0;

  useEffect(() => {
    if (!showHeaderMenu) return;
    const handlePointerDown = (e: MouseEvent) => {
      if (headerMenuRef.current && !headerMenuRef.current.contains(e.target as Node)) {
        setShowHeaderMenu(false);
      }
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setShowHeaderMenu(false);
    };
    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [showHeaderMenu]);

  return (
    <div className="flex flex-col h-full bg-white dark:bg-[#131314] border-r border-[#E0E2E0] dark:border-[#3C4043]">
      {/* Top Search & Action Header */}
      <div className="px-4 pt-4 pb-3 border-b border-[#E0E2E0] dark:border-[#3C4043] bg-[#F6F8FC] dark:bg-[#1E1F20] space-y-3">
        {isSelecting ? (
          <div className="space-y-2">
            <div className="flex items-center justify-between gap-2 min-h-[44px]">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={onClearSelection}
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
                  aria-label="Clear selection"
                >
                  <X className="w-5 h-5" />
                </button>
                <span className="text-sm font-medium tabular-nums text-[#1F1F1F] dark:text-[#E3E3E3]">
                  {selectedIds.size} selected
                </span>
              </div>
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={onBatchMarkRead}
                  title="Mark selected as read"
                  aria-label="Mark selected as read"
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
                >
                  <MailOpen className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={onBatchArchive}
                  title="Archive selected"
                  aria-label="Archive selected"
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
                >
                  <Archive className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() => onBatchMoveCategory('spam')}
                  title="Move to Spam"
                  aria-label="Move to Spam"
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
                >
                  <ShieldAlert className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={onBatchDelete}
                  title="Delete selected"
                  aria-label="Delete selected"
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#D93025] dark:text-[#F28B82] hover:bg-[#FCE8E6] dark:hover:bg-[#8C1D18]/40 transition-colors"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            </div>

            {unreadThreadsCount > 0 && (
              <div className="flex items-center justify-between gap-2 px-2.5 py-1.5 rounded-xl bg-[#EAF1FB] dark:bg-[#282A2C] border border-[#D3E3FD] dark:border-[#3C4043]">
                <span className="text-xs text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                  {unreadThreadsCount} unread {unreadThreadsCount === 1 ? 'thread' : 'threads'} in view
                </span>
                <button
                  type="button"
                  onClick={onMarkAllRead}
                  className="min-h-[32px] px-2.5 rounded-lg text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8] hover:bg-[#D3E3FD]/70 dark:hover:bg-[#3C4043] transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                >
                  <CheckCheck className="w-3.5 h-3.5" />
                  <span>Mark all as read</span>
                </button>
              </div>
            )}
          </div>
        ) : (
          <div className="flex items-center justify-between gap-2">
            <div>
              <h1 className="text-xl font-medium tracking-tight text-[#1F1F1F] dark:text-[#E3E3E3]">
                Messages
              </h1>
            </div>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                onClick={onOpenSimulator}
                className="min-h-[38px] px-3 rounded-xl text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8] bg-[#EAF1FB] dark:bg-[#282A2C] hover:bg-[#D3E3FD] dark:hover:bg-[#3C4043] transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                <Sparkles className="w-3.5 h-3.5" />
                <span>Test SMS</span>
              </button>
              <button
                type="button"
                onClick={onOpenCompose}
                className="min-h-[38px] px-3.5 rounded-xl text-xs font-medium text-[#5F6368] dark:text-[#C4C7C5] bg-[#E8EAED] hover:bg-[#DADCE0] dark:bg-[#2D2F31] dark:hover:bg-[#3C4043] transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                <Plus className="w-4 h-4" />
                <span>New</span>
              </button>
              <div className="relative" ref={headerMenuRef}>
                <button
                  type="button"
                  onClick={() => setShowHeaderMenu((open) => !open)}
                  aria-label="More inbox actions"
                  aria-expanded={showHeaderMenu}
                  aria-haspopup="menu"
                  title="More actions"
                  className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
                >
                  <MoreVertical className="w-4 h-4" />
                </button>
                {showHeaderMenu && (
                  <div
                    role="menu"
                    className="absolute right-0 top-full mt-1.5 w-52 rounded-xl bg-white dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] shadow-lg py-1.5 z-40"
                  >
                    <button
                      type="button"
                      role="menuitem"
                      disabled={unreadThreadsCount === 0}
                      onClick={() => {
                        onMarkAllRead();
                        setShowHeaderMenu(false);
                      }}
                      className="w-full px-3.5 py-2.5 text-left text-xs font-normal flex items-center justify-between gap-2 text-[#1F1F1F] dark:text-[#E3E3E3] hover:bg-[#F1F3F4] dark:hover:bg-[#2D2F31] disabled:opacity-45 disabled:pointer-events-none transition-colors"
                    >
                      <span className="flex items-center gap-2">
                        <CheckCheck className="w-4 h-4 text-[#1A73E8] dark:text-[#8AB4F8]" />
                        <span>Mark all as read</span>
                      </span>
                      {unreadThreadsCount > 0 && (
                        <span className="w-[19px] h-[19px] rounded-full bg-[#1A73E8] dark:bg-[#8AB4F8] text-white dark:text-[#041E49] text-[10px] font-normal tabular-nums flex items-center justify-center">
                          {unreadThreadsCount > 99 ? '99+' : unreadThreadsCount}
                        </span>
                      )}
                    </button>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* Search Input + Unread Toggle */}
        <div className="flex items-center gap-2.5">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-[#5F6368] dark:text-[#9AA0A6] absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => onSearchChange(e.target.value)}
              placeholder="Search senders, OTPs, PNRs, amounts..."
              className="w-full h-10 pl-10 pr-16 rounded-full bg-[#EAF1FB] dark:bg-[#282A2C] text-sm text-[#1F1F1F] dark:text-[#E3E3E3] placeholder:text-[#5F6368] dark:placeholder:text-[#9AA0A6] focus:outline-none focus:ring-2 focus:ring-[#1A73E8]/35 transition-shadow"
            />
            <div className="absolute right-1.5 top-1/2 -translate-y-1/2 flex items-center gap-0.5">
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => onSearchChange('')}
                  className="p-1.5 text-[#5F6368] hover:text-[#1F1F1F] dark:text-[#9AA0A6] dark:hover:text-[#E3E3E3]"
                  aria-label="Clear search"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
              <button
                type="button"
                onClick={() => setShowQuickFilters((v) => !v)}
                aria-label="Toggle smart search filters"
                aria-expanded={showQuickFilters || hasQuickFilters}
                title="Smart search filters (OTPs, Links, Bills, Starred, Unread)"
                className={`p-1.5 rounded-full transition-colors ${
                  hasQuickFilters || showQuickFilters
                    ? 'text-[#1A73E8] dark:text-[#8AB4F8] bg-[#D3E3FD]/70 dark:bg-[#0842A0]/50'
                    : 'text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#1F1F1F] dark:hover:text-[#E3E3E3]'
                }`}
              >
                <SlidersHorizontal className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={unreadOnly}
            onClick={onToggleUnreadOnly}
            className="min-h-[40px] px-1.5 rounded-full flex items-center gap-2 text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#1F1F1F] dark:hover:text-[#E3E3E3] transition-colors whitespace-nowrap shrink-0"
          >
            <span className={unreadOnly ? 'text-[#1A73E8] dark:text-[#8AB4F8]' : ''}>Unread</span>
            <span
              className={`relative inline-flex h-5 w-9 items-center rounded-full transition-colors ${
                unreadOnly
                  ? 'bg-[#1A73E8] dark:bg-[#8AB4F8]'
                  : 'bg-[#DADCE0] dark:bg-[#3C4043]'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white shadow-xs transition-transform ${
                  unreadOnly ? 'translate-x-[18px]' : 'translate-x-[2px]'
                }`}
              />
            </span>
          </button>
        </div>

        {/* Smart Search Filter Chips */}
        {(showQuickFilters || hasQuickFilters || searchQuery.trim().length > 0) && (
          <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5 -mx-1 px-1 sift-scroll">
            {QUICK_FILTER_CHIPS.map((chip) => {
              const selected = quickFilters.has(chip.id);
              return (
                <button
                  key={chip.id}
                  type="button"
                  onClick={() => onToggleQuickFilter(chip.id)}
                  className={`h-7 px-2.5 rounded-full text-[11px] transition-colors whitespace-nowrap shrink-0 border ${
                    selected
                      ? 'bg-[#1A73E8] text-white border-transparent font-medium dark:bg-[#8AB4F8] dark:text-[#041E49]'
                      : 'bg-white dark:bg-[#131314] text-[#5F6368] dark:text-[#9AA0A6] border-[#E0E2E0] dark:border-[#3C4043] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C]'
                  }`}
                >
                  {chip.label}
                </button>
              );
            })}
            {hasQuickFilters && (
              <button
                type="button"
                onClick={onClearQuickFilters}
                className="h-7 px-2 text-[11px] font-medium text-[#1A73E8] dark:text-[#8AB4F8] hover:underline whitespace-nowrap shrink-0"
              >
                Clear
              </button>
            )}
          </div>
        )}

        {/* Category Filter Tabs */}
        <div
          className="flex items-center gap-1.5 overflow-x-auto pb-0.5 -mx-1 px-1 sift-scroll"
          role="tablist"
          aria-label="SMS Categories"
        >
          {FILTER_TABS.map((tab) => {
            const active = activeFilter === tab.id;
            const count = categoryCounts[tab.id];
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => onFilterChange(tab.id)}
                className={`min-h-[34px] px-3 rounded-lg text-xs transition-colors whitespace-nowrap shrink-0 flex items-center gap-1.5 border ${
                  active
                    ? 'bg-[#D3E3FD] text-[#041E49] border-transparent font-medium dark:bg-[#0842A0] dark:text-[#D3E3FD]'
                    : 'bg-white dark:bg-[#131314] text-[#5F6368] dark:text-[#9AA0A6] border-[#E0E2E0] dark:border-[#3C4043] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C] font-normal'
                }`}
              >
                <span>{tab.label}</span>
                {count > 0 && (
                  <span
                    className={`tabular-nums text-[11px] font-normal ${
                      active ? 'text-[#041E49]/75 dark:text-[#D3E3FD]/80' : 'text-[#5F6368]/75 dark:text-[#9AA0A6]/75'
                    }`}
                  >
                    {count}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </div>

      {/* Fresh OTP Quick-Copy Strip */}
      {showOtpBanner && freshOtp && !isSelecting && (
        <div className="mx-3 mt-3 p-3 rounded-2xl bg-slate-50 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 flex items-center justify-between gap-3">
          <button
            type="button"
            onClick={() => onSelectThread(freshOtp.threadId)}
            className="text-left min-w-0 flex-1"
          >
            <div className="text-xs text-slate-500 dark:text-slate-400 truncate">
              Recent OTP · {freshOtp.service}
            </div>
            <div className="font-mono text-lg font-semibold tracking-wider text-slate-900 dark:text-slate-50 tabular-nums">
              {freshOtp.code}
            </div>
          </button>
          <button
            type="button"
            onClick={() => onCopyOtp(freshOtp.code, freshOtp.service)}
            className="min-h-[42px] px-3.5 rounded-xl bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0"
          >
            <Copy className="w-3.5 h-3.5" />
            <span>Copy OTP</span>
          </button>
        </div>
      )}

      {/* Scrollable Thread List */}
      <div className="flex-1 overflow-y-auto sift-scroll divide-y divide-slate-100 dark:divide-slate-800/70">
        {threads.length === 0 ? (
          <div className="px-6 py-16 text-center space-y-2">
            <p className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              No conversations here
            </p>
            <p className="text-xs text-slate-500 dark:text-slate-400 max-w-xs mx-auto leading-relaxed">
              {searchQuery
                ? 'Try searching for a different sender, merchant, PNR, or OTP code.'
                : 'Messages automatically sorted into this view will appear here.'}
            </p>
          </div>
        ) : (
          threads.map((thread) => {
            const isActive = thread.meta.threadId === selectedThreadId;
            const isChecked = selectedIds.has(thread.meta.threadId);
            const last = thread.lastMessage;
            const matchedMessage =
              searchTerms.length > 0
                ? [...thread.messages]
                    .reverse()
                    .find((m) =>
                      searchTerms.every((term) =>
                        m.body.toLowerCase().includes(term.toLowerCase())
                      )
                    ) || last
                : last;
            const draftPreview = thread.meta.draftText?.trim() || '';
            const showDraftPreview = searchTerms.length === 0 && draftPreview.length > 0;
            const previewText = showDraftPreview
              ? draftPreview
              : searchTerms.length > 0
                ? buildMatchSnippet(matchedMessage.body, searchTerms)
                : last.body;
            const isUnread = thread.unreadCount > 0;
            const isDeliveryOtp = Boolean(
              last.otp &&
                (last.reminder?.type === 'delivery' ||
                  /\b(delivery|deliver|parcel|courier|shipment|order\s+pin|pickup|out\s+for\s+delivery|agent|partner)\b/i.test(
                    last.body
                  ))
            );
            const otpTtlMs = isDeliveryOtp ? 12 * 60 * 60 * 1000 : 20 * 60 * 1000;
            const otpAgeMs = Date.now() - last.timestamp;
            const hasFreshOtp = Boolean(last.otp && otpAgeMs >= 0 && otpAgeMs <= otpTtlMs);

            return (
              <div
                key={thread.meta.threadId}
                className={`group relative flex items-start gap-3 px-4 py-3.5 transition-colors cursor-pointer ${
                  isActive
                    ? 'bg-[#EAF1FB]/75 dark:bg-[#0842A0]/30'
                    : 'hover:bg-[#F6F8FC] dark:hover:bg-[#1E1F20]'
                }`}
                onClick={() => {
                  if (isSelecting) {
                    onToggleSelectId(thread.meta.threadId);
                  } else {
                    onSelectThread(thread.meta.threadId);
                  }
                }}
              >
                {/* Circular Avatar / Contact Photo / Multi-Select Trigger */}
                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    onToggleSelectId(thread.meta.threadId);
                  }}
                  aria-label={isChecked ? `Deselect ${thread.meta.senderName}` : `Select ${thread.meta.senderName}`}
                  className={`w-10 h-10 rounded-full overflow-hidden flex items-center justify-center shrink-0 text-sm font-medium transition-transform active:scale-95 ${
                    isChecked
                      ? 'bg-[#1A73E8] text-white dark:bg-[#8AB4F8] dark:text-[#041E49]'
                      : thread.meta.avatarTone
                  }`}
                >
                  {isChecked ? (
                    <Check className="w-5 h-5" />
                  ) : thread.meta.avatarUrl ? (
                    <img
                      src={thread.meta.avatarUrl}
                      alt={thread.meta.senderName}
                      referrerPolicy="no-referrer"
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    <span>{getInitials(thread.meta.senderName)}</span>
                  )}
                </button>

                {/* Thread Content */}
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex items-baseline justify-between gap-2">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span
                        className={`text-sm truncate ${
                          isUnread
                            ? 'font-medium text-[#1F1F1F] dark:text-[#E3E3E3]'
                            : 'font-normal text-[#3C4043] dark:text-[#C4C7C5]'
                        }`}
                      >
                        {renderHighlightedText(thread.meta.senderName, searchTerms)}
                      </span>
                      {thread.meta.pinned && (
                        <Pin className="w-3 h-3 text-[#5F6368] dark:text-[#9AA0A6] shrink-0" aria-label="Pinned" />
                      )}
                      {thread.meta.muted && (
                        <BellOff className="w-3 h-3 text-[#5F6368] dark:text-[#9AA0A6] shrink-0" aria-label="Muted" />
                      )}
                      {thread.hasStarred && (
                        <Star className="w-3 h-3 text-amber-500 fill-amber-500 shrink-0" aria-label="Starred" />
                      )}
                    </div>
                    <span
                      className={`text-xs font-normal tabular-nums shrink-0 ${
                        isUnread
                          ? 'text-[#1A73E8] dark:text-[#8AB4F8]'
                          : 'text-[#5F6368] dark:text-[#9AA0A6]'
                      }`}
                    >
                      {formatRelativeTime(matchedMessage.timestamp)}
                    </span>
                  </div>

                  {/* Clean Preview Line + Circular Unread Count Badge */}
                  <div className="flex items-center gap-2">
                    <p className="text-xs leading-relaxed line-clamp-2 flex-1 font-normal text-[#5F6368] dark:text-[#9AA0A6]">
                      {showDraftPreview ? (
                        <>
                          <span className="font-medium text-[#D93025] dark:text-[#F28B82]">
                            Draft:{' '}
                          </span>
                          {previewText}
                        </>
                      ) : (
                        <>
                          {matchedMessage.direction === 'outgoing' ? 'You: ' : ''}
                          {renderHighlightedText(previewText, searchTerms)}
                        </>
                      )}
                    </p>
                    {isUnread && (
                      <span
                        className={`${
                          thread.unreadCount > 99
                            ? 'w-[22px] h-[22px] text-[8.5px]'
                            : 'w-[19px] h-[19px] text-[10px]'
                        } rounded-full bg-[#1A73E8] dark:bg-[#8AB4F8] text-white dark:text-[#041E49] font-normal leading-none tabular-nums flex items-center justify-center shrink-0`}
                      >
                        {thread.unreadCount > 99 ? '99+' : thread.unreadCount}
                      </span>
                    )}
                  </div>

                  {/* Unboxed Metadata Line + Inline Action */}
                  <div className="flex items-center justify-between gap-2 pt-0.5">
                    <div className="flex items-center gap-1.5 text-[11px] text-[#5F6368] dark:text-[#9AA0A6] truncate">
                      <span>{categoryLabel(thread.category)}</span>
                      {last.transaction && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span
                            className={`font-mono tabular-nums font-normal ${
                              last.transaction.type === 'credit'
                                ? 'text-[#188038] dark:text-[#81C995]'
                                : 'text-[#3C4043] dark:text-[#C4C7C5]'
                            }`}
                          >
                            {last.transaction.type === 'credit' ? '+' : '-'}
                            {formatCurrency(last.transaction.amount, last.transaction.currency)}
                          </span>
                        </>
                      )}
                      {last.reminder && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span className="text-amber-700 dark:text-amber-400 truncate">
                            {last.reminder.dueDate}
                          </span>
                        </>
                      )}
                    </div>

                    {hasFreshOtp && last.otp && (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          onCopyOtp(last.otp!.code, last.otp!.service);
                        }}
                        className="text-[11px] font-medium text-[#1A73E8] dark:text-[#8AB4F8] hover:underline flex items-center gap-1 shrink-0 py-0.5"
                      >
                        <Copy className="w-3 h-3" />
                        <span className="font-mono tabular-nums">Copy {last.otp.code}</span>
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Subtle Bottom Hint for Multi-select */}
      {!isSelecting && threads.length > 0 && (
        <div className="hidden lg:flex items-center justify-between px-4 py-2.5 border-t border-slate-100 dark:border-slate-800/80 text-[11px] text-slate-400 dark:text-slate-500">
          <span className="flex items-center gap-1.5">
            <CheckSquare className="w-3.5 h-3.5" />
            Click any avatar to multi-select
          </span>
          <span className="tabular-nums">{threads.length} conversations</span>
        </div>
      )}
    </div>
  );
};
