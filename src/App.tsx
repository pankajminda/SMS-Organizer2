import React from 'react';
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
import { useSmsStore } from './hooks/useSmsStore';
import { AppSection } from './types/sms';

export default function App() {
  const store = useSmsStore();

  const NAV_ITEMS: Array<{
    id: AppSection;
    label: string;
    icon: React.ComponentType<{ className?: string }>;
    count?: number;
  }> = [
    { id: 'messages', label: 'Messages', icon: MessageSquare, count: store.totalUnreadCount },
    { id: 'finance', label: 'Finance', icon: Wallet },
    { id: 'reminders', label: 'Reminders', icon: CalendarClock, count: store.pendingRemindersCount },
    { id: 'offers', label: 'Offers', icon: Tag },
    { id: 'settings', label: 'Rules', icon: Settings },
  ];

  const isMobileConversationOpen =
    store.activeSection === 'messages' && store.selectedThreadId !== null;

  return (
    <div className="h-[100dvh] w-full flex flex-col lg:flex-row overflow-hidden bg-slate-50 dark:bg-[#0B1117] text-slate-900 dark:text-slate-100">
      {/* Desktop Left Navigation Rail */}
      <aside className="hidden lg:flex flex-col justify-between w-60 shrink-0 bg-white dark:bg-[#0F161E] border-r border-slate-200 dark:border-slate-800/90 px-3.5 py-5">
        <div className="space-y-6">
          <div className="px-2.5 flex items-center justify-between">
            <span className="font-display text-lg font-bold tracking-tight text-slate-950 dark:text-white whitespace-nowrap">
              SMS Organizer2
            </span>
          </div>

          <nav className="space-y-1" aria-label="Main navigation">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = store.activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => store.setActiveSection(item.id)}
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

        <div className="pt-4 border-t border-slate-100 dark:border-slate-800/80">
          <button
            type="button"
            onClick={() => store.setDarkMode((d) => !d)}
            className="w-full min-h-[42px] px-3 rounded-xl flex items-center gap-3 text-xs font-medium text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800/70 hover:text-slate-900 dark:hover:text-slate-100 transition-colors"
          >
            {store.darkMode ? (
              <Sun className="w-4 h-4 text-amber-400" />
            ) : (
              <Moon className="w-4 h-4" />
            )}
            <span>{store.darkMode ? 'Light mode' : 'Dark mode'}</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 min-w-0 min-h-0 flex flex-col overflow-hidden relative">
        {store.activeSection === 'messages' && (
          <div className="flex-1 min-h-0 flex overflow-hidden">
            <div
              className={`${
                isMobileConversationOpen ? 'hidden lg:flex' : 'flex'
              } flex-col w-full lg:w-[390px] xl:w-[420px] shrink-0 h-full pb-16 lg:pb-0`}
            >
              <ThreadList
                threads={store.filteredThreads}
                activeFilter={store.activeFilter}
                onFilterChange={store.setActiveFilter}
                searchQuery={store.searchQuery}
                onSearchChange={store.setSearchQuery}
                unreadOnly={store.unreadOnly}
                onToggleUnreadOnly={() => store.setUnreadOnly((v) => !v)}
                selectedThreadId={store.selectedThreadId}
                onSelectThread={store.handleSelectThread}
                categoryCounts={store.categoryCounts}
                selectedIds={store.selectedIds}
                onToggleSelectId={store.handleToggleSelectId}
                onClearSelection={() => store.setSelectedIds(new Set())}
                onBatchMarkRead={store.handleBatchMarkRead}
                onMarkAllRead={store.handleMarkAllRead}
                onBatchArchive={store.handleBatchArchive}
                onBatchDelete={store.handleBatchDelete}
                onBatchMoveCategory={store.handleBatchMoveCategory}
                onCopyOtp={(code, service) => store.copyToClipboard(code, `${service} OTP ${code}`)}
                onOpenCompose={() => store.setModalMode('compose')}
                onOpenSimulator={() => store.setModalMode('simulate')}
                showOtpBanner={store.settings.showOtpBanner}
                freshOtp={store.freshOtp}
              />
            </div>

            <div
              className={`${
                isMobileConversationOpen ? 'flex' : 'hidden lg:flex'
              } flex-col flex-1 min-w-0 h-full`}
            >
              <ConversationView
                thread={store.activeThread}
                settings={store.settings}
                onBack={() => store.setSelectedThreadId(null)}
                onSendMessage={store.handleSendMessage}
                onSendScheduledNow={store.handleSendScheduledNow}
                onCancelScheduled={store.handleCancelScheduled}
                onToggleStarMessage={store.handleToggleStarMessage}
                onDeleteMessage={store.handleDeleteMessage}
                onTogglePinThread={store.handleTogglePinThread}
                onToggleMuteThread={store.handleToggleMuteThread}
                onToggleArchiveThread={store.handleToggleArchiveThread}
                onToggleBlockThread={store.handleToggleBlockThread}
                onMarkThreadUnread={store.handleMarkThreadUnread}
                onDeleteThread={store.handleDeleteThread}
                onChangeThreadCategory={store.handleChangeThreadCategory}
                onCopyText={store.copyToClipboard}
                onMarkReminderDone={store.handleToggleReminderComplete}
                completedReminderIds={store.completedReminderIds}
              />
            </div>
          </div>
        )}

        {store.activeSection === 'finance' && (
          <FinancePassbook
            messages={store.messages}
            onOpenThread={store.handleOpenThreadFromOtherTab}
          />
        )}

        {store.activeSection === 'reminders' && (
          <RemindersHub
            messages={store.messages}
            manualReminders={store.manualReminders}
            completedIds={store.completedReminderIds}
            onToggleComplete={store.handleToggleReminderComplete}
            onAddManualReminder={store.handleAddManualReminder}
            onOpenThread={store.handleOpenThreadFromOtherTab}
            onCopyText={store.copyToClipboard}
          />
        )}

        {store.activeSection === 'offers' && (
          <OffersVault
            messages={store.messages}
            dismissedOfferIds={store.dismissedOfferIds}
            onDismissOffer={store.handleDismissOffer}
            onOpenThread={store.handleOpenThreadFromOtherTab}
            onCopyCode={(code, brand) => store.copyToClipboard(code, `${brand} code ${code}`)}
          />
        )}

        {store.activeSection === 'settings' && (
          <SettingsAndRules
            messages={store.messages}
            threadMeta={store.threadMeta}
            settings={store.settings}
            onUpdateSettings={(patch) => store.setSettings((prev) => ({ ...prev, ...patch }))}
            rules={store.rules}
            onAddRule={store.handleAddRule}
            onToggleRule={store.handleToggleRule}
            onDeleteRule={store.handleDeleteRule}
            onRunCleanupNow={store.handleRunCleanupNow}
            onUnblockThread={store.handleToggleBlockThread}
            onExportXml={store.handleExportXml}
            onExportJson={store.handleExportJson}
            onImportBackup={store.handleImportBackup}
            onResetDemoData={store.handleResetDemoData}
            darkMode={store.darkMode}
            onToggleDarkMode={() => store.setDarkMode((d) => !d)}
          />
        )}
      </main>

      {/* Mobile Fixed Bottom Navigation Bar */}
      {!isMobileConversationOpen && (
        <nav
          aria-label="Mobile navigation"
          className="lg:hidden fixed bottom-0 left-0 right-0 z-30 bg-white/95 dark:bg-[#0F161E]/95 backdrop-blur-md border-t border-slate-200 dark:border-slate-800 pb-safe"
        >
          <div className="grid grid-cols-5 h-16">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = store.activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => store.setActiveSection(item.id)}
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

      {/* Heads-Up Incoming SMS Notification Banner */}
      {store.headsUp && (
        <div className="fixed top-4 right-4 left-4 sm:left-auto sm:w-96 z-50 rounded-2xl bg-slate-900 dark:bg-slate-800 text-white p-4 shadow-2xl border border-slate-700/80 space-y-3">
          <div className="flex items-start justify-between gap-3">
            <div className="min-w-0">
              <div className="text-xs text-blue-300 font-medium capitalize">
                New SMS · Sorted into {store.headsUp.category}
              </div>
              <div className="text-sm font-bold truncate mt-0.5">{store.headsUp.senderName}</div>
            </div>
            <button
              type="button"
              onClick={() => store.setHeadsUp(null)}
              className="p-1 text-slate-400 hover:text-white"
              aria-label="Dismiss notification"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
          <p className="text-xs text-slate-200 line-clamp-2 leading-relaxed">
            {store.headsUp.body}
          </p>
          <div className="flex items-center justify-end gap-2 pt-0.5">
            {store.headsUp.otpCode && (
              <button
                type="button"
                onClick={() => {
                  store.copyToClipboard(store.headsUp!.otpCode!, `OTP ${store.headsUp!.otpCode}`);
                  store.setHeadsUp(null);
                }}
                className="min-h-[34px] px-3 rounded-lg bg-blue-500 hover:bg-blue-400 text-white text-xs font-bold flex items-center gap-1.5"
              >
                <Copy className="w-3.5 h-3.5" />
                <span className="font-mono">Copy {store.headsUp.otpCode}</span>
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                store.handleOpenThreadFromOtherTab(store.headsUp!.threadId);
                store.setHeadsUp(null);
              }}
              className="min-h-[34px] px-3 rounded-lg bg-slate-800 dark:bg-slate-700 hover:bg-slate-700 text-white text-xs font-semibold"
            >
              Open
            </button>
          </div>
        </div>
      )}

      {/* Compose / Incoming SMS Simulator Modal */}
      {store.modalMode && (
        <ComposeModal
          mode={store.modalMode}
          defaultSim={store.settings.defaultSim}
          customRules={store.rules}
          onClose={() => store.setModalMode(null)}
          onSendNewMessage={store.handleSendNewMessage}
          onSimulateIncoming={store.handleSimulateIncoming}
        />
      )}

      {/* Toast Confirmation */}
      {store.toast && (
        <div
          role="status"
          className="fixed bottom-20 lg:bottom-6 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-xl bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-950 text-xs font-semibold shadow-lg whitespace-nowrap"
        >
          {store.toast}
        </div>
      )}
    </div>
  );
}
