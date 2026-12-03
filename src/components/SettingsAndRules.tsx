import React, { useMemo, useRef, useState } from 'react';
import {
  Download,
  Moon,
  Plus,
  RotateCcw,
  ShieldBan,
  SlidersHorizontal,
  Smartphone,
  Sun,
  Trash2,
  Upload,
} from 'lucide-react';
import { CleanupSettings, CustomRule, SmsCategory, SmsMessage, ThreadMeta } from '../types/sms';

interface SettingsAndRulesProps {
  messages: SmsMessage[];
  threadMeta: Record<string, ThreadMeta>;
  settings: CleanupSettings;
  onUpdateSettings: (patch: Partial<CleanupSettings>) => void;
  rules: CustomRule[];
  onAddRule: (rule: Omit<CustomRule, 'id'>) => void;
  onToggleRule: (ruleId: string) => void;
  onDeleteRule: (ruleId: string) => void;
  onRunCleanupNow: () => void;
  onUnblockThread: (threadId: string) => void;
  onExportXml: () => void;
  onExportJson: () => void;
  onImportBackup: (rawContent: string) => void;
  onResetDemoData: () => void;
  darkMode: boolean;
  onToggleDarkMode: () => void;
}

const DAY_MS = 24 * 60 * 60 * 1000;

export const SettingsAndRules: React.FC<SettingsAndRulesProps> = ({
  messages,
  threadMeta,
  settings,
  onUpdateSettings,
  rules,
  onAddRule,
  onToggleRule,
  onDeleteRule,
  onRunCleanupNow,
  onUnblockThread,
  onExportXml,
  onExportJson,
  onImportBackup,
  onResetDemoData,
  darkMode,
  onToggleDarkMode,
}) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [ruleName, setRuleName] = useState('');
  const [keyword, setKeyword] = useState('');
  const [matchField, setMatchField] = useState<'sender' | 'body' | 'both'>('both');
  const [targetCategory, setTargetCategory] = useState<SmsCategory>('transactions');
  const [autoStar, setAutoStar] = useState(false);

  const cleanupCandidates = useMemo(() => {
    const now = Date.now();
    let expiredOtps = 0;
    let oldPromos = 0;
    let oldSpam = 0;

    for (const m of messages) {
      if (m.starred) continue; // Never auto-delete starred messages
      const ageMs = now - m.timestamp;
      if (settings.otpRetentionDays > 0 && m.otp && ageMs > settings.otpRetentionDays * DAY_MS) {
        expiredOtps++;
      } else if (
        settings.promoRetentionDays > 0 &&
        m.detectedCategory === 'promotions' &&
        ageMs > settings.promoRetentionDays * DAY_MS
      ) {
        oldPromos++;
      } else if (
        settings.spamRetentionDays > 0 &&
        m.detectedCategory === 'spam' &&
        ageMs > settings.spamRetentionDays * DAY_MS
      ) {
        oldSpam++;
      }
    }

    return {
      expiredOtps,
      oldPromos,
      oldSpam,
      total: expiredOtps + oldPromos + oldSpam,
    };
  }, [messages, settings]);

  const blockedThreads = useMemo(
    () => Object.values(threadMeta).filter((t) => t.blocked),
    [threadMeta]
  );

  const handleAddRule = (e: React.FormEvent) => {
    e.preventDefault();
    if (!keyword.trim()) return;
    onAddRule({
      name: ruleName.trim() || `Route "${keyword.trim()}" to ${targetCategory}`,
      matchField,
      keyword: keyword.trim(),
      targetCategory,
      autoStar,
      enabled: true,
    });
    setRuleName('');
    setKeyword('');
    setAutoStar(false);
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        onImportBackup(reader.result);
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  return (
    <div className="h-full overflow-y-auto sift-scroll bg-slate-50 dark:bg-[#0B1117]">
      <div className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-8 pb-24 lg:pb-12">
        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
              Rules, Cleanup & Backup
            </h1>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
              Configure automatic OTP/promotion cleanup, custom sender routing, Dual-SIM defaults, and Android SMS XML migration.
            </p>
          </div>
          <button
            type="button"
            onClick={onToggleDarkMode}
            className="self-start sm:self-auto min-h-[42px] px-4 rounded-xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 text-xs font-semibold text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-2 transition-colors"
          >
            {darkMode ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4 text-slate-600" />}
            <span>{darkMode ? 'Switch to Light' : 'Switch to Dark'}</span>
          </button>
        </div>

        {/* Section 1: Auto-Cleanup Engine */}
        <section className="p-5 sm:p-6 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-5">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-bold text-slate-900 dark:text-slate-50">
                Automatic Inbox Cleanup
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                Automatically purge expired OTPs, stale promotional blasts, and spam. Starred messages are always protected.
              </p>
            </div>
            <button
              type="button"
              onClick={onRunCleanupNow}
              disabled={cleanupCandidates.total === 0}
              className="self-start sm:self-auto min-h-[42px] px-4 rounded-xl text-xs font-semibold text-white bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 disabled:opacity-40 transition-colors whitespace-nowrap"
            >
              Run Cleanup ({cleanupCandidates.total})
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="space-y-1.5">
              <label
                htmlFor="otp-retention"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                Delete OTP messages after
              </label>
              <select
                id="otp-retention"
                value={settings.otpRetentionDays}
                onChange={(e) => onUpdateSettings({ otpRetentionDays: Number(e.target.value) })}
                className="w-full h-11 px-3 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              >
                <option value={1}>24 hours</option>
                <option value={3}>3 days</option>
                <option value={7}>7 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                {cleanupCandidates.expiredOtps} ready to clean
              </div>
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="promo-retention"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                Delete Promotions after
              </label>
              <select
                id="promo-retention"
                value={settings.promoRetentionDays}
                onChange={(e) => onUpdateSettings({ promoRetentionDays: Number(e.target.value) })}
                className="w-full h-11 px-3 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              >
                <option value={7}>7 days</option>
                <option value={15}>15 days</option>
                <option value={30}>30 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                {cleanupCandidates.oldPromos} ready to clean
              </div>
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="spam-retention"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                Delete Spam after
              </label>
              <select
                id="spam-retention"
                value={settings.spamRetentionDays}
                onChange={(e) => onUpdateSettings({ spamRetentionDays: Number(e.target.value) })}
                className="w-full h-11 px-3 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
              >
                <option value={1}>24 hours</option>
                <option value={7}>7 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                {cleanupCandidates.oldSpam} ready to clean
              </div>
            </div>
          </div>

          <div className="pt-3 border-t border-slate-100 dark:border-slate-800/80 grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
            <label className="flex items-center justify-between gap-3 p-3 rounded-xl bg-slate-50 dark:bg-slate-900/80 cursor-pointer">
              <span className="font-medium text-slate-800 dark:text-slate-200">
                Top OTP copy banner
              </span>
              <input
                type="checkbox"
                checked={settings.showOtpBanner}
                onChange={(e) => onUpdateSettings({ showOtpBanner: e.target.checked })}
                className="w-4 h-4 accent-blue-600"
              />
            </label>
            <label className="flex items-center justify-between gap-3 p-3 rounded-xl bg-slate-50 dark:bg-slate-900/80 cursor-pointer">
              <span className="font-medium text-slate-800 dark:text-slate-200">
                Auto-parse Finance
              </span>
              <input
                type="checkbox"
                checked={settings.autoExtractFinance}
                onChange={(e) => onUpdateSettings({ autoExtractFinance: e.target.checked })}
                className="w-4 h-4 accent-blue-600"
              />
            </label>
            <label className="flex items-center justify-between gap-3 p-3 rounded-xl bg-slate-50 dark:bg-slate-900/80 cursor-pointer">
              <span className="font-medium text-slate-800 dark:text-slate-200">
                Auto-create Reminders
              </span>
              <input
                type="checkbox"
                checked={settings.autoExtractReminders}
                onChange={(e) => onUpdateSettings({ autoExtractReminders: e.target.checked })}
                className="w-4 h-4 accent-blue-600"
              />
            </label>
          </div>
        </section>

        {/* Section 2: Custom Smart Routing Rules */}
        <section className="p-5 sm:p-6 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-5">
          <div className="flex items-center gap-2">
            <SlidersHorizontal className="w-4 h-4 text-blue-600 dark:text-blue-400" />
            <h2 className="text-base font-bold text-slate-900 dark:text-slate-50">
              Custom Smart Rules
            </h2>
          </div>

          <form onSubmit={handleAddRule} className="grid grid-cols-1 sm:grid-cols-12 gap-3">
            <input
              type="text"
              value={ruleName}
              onChange={(e) => setRuleName(e.target.value)}
              placeholder="Rule name (optional)"
              className="sm:col-span-4 h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
            />
            <input
              type="text"
              required
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              placeholder="Keyword or Sender ID"
              className="sm:col-span-3 h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
            />
            <select
              value={matchField}
              onChange={(e) => setMatchField(e.target.value as 'sender' | 'body' | 'both')}
              className="sm:col-span-2 h-11 px-2.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100"
            >
              <option value="both">Sender or Text</option>
              <option value="sender">Sender only</option>
              <option value="body">Body only</option>
            </select>
            <select
              value={targetCategory}
              onChange={(e) => setTargetCategory(e.target.value as SmsCategory)}
              className="sm:col-span-3 h-11 px-2.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100"
            >
              <option value="personal">Move to Personal</option>
              <option value="transactions">Move to Transactions</option>
              <option value="promotions">Move to Promotions</option>
              <option value="spam">Move to Spam</option>
            </select>

            <div className="sm:col-span-12 flex flex-wrap items-center justify-between gap-3">
              <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={autoStar}
                  onChange={(e) => setAutoStar(e.target.checked)}
                  className="w-4 h-4 accent-blue-600"
                />
                <span>Automatically star matching messages</span>
              </label>
              <button
                type="submit"
                className="min-h-[40px] px-4 rounded-xl text-xs font-semibold bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-950 flex items-center gap-1.5"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Add rule</span>
              </button>
            </div>
          </form>

          <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
            {rules.map((rule) => (
              <div key={rule.id} className="py-3 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                    {rule.name}
                  </div>
                  <div className="text-xs text-slate-500 dark:text-slate-400">
                    Matches <span className="font-mono text-slate-700 dark:text-slate-200">"{rule.keyword}"</span> in{' '}
                    {rule.matchField} · Move to <span className="capitalize">{rule.targetCategory}</span>
                    {rule.autoStar ? ' · Auto-star' : ''}
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => onToggleRule(rule.id)}
                    className={`min-h-[34px] px-3 rounded-lg text-xs font-semibold transition-colors ${
                      rule.enabled
                        ? 'bg-blue-50 dark:bg-blue-950/60 text-blue-700 dark:text-blue-300'
                        : 'bg-slate-100 dark:bg-slate-800 text-slate-500'
                    }`}
                  >
                    {rule.enabled ? 'Active' : 'Paused'}
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteRule(rule.id)}
                    aria-label={`Delete rule ${rule.name}`}
                    className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-950/40"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        </section>

        {/* Section 3: Dual-SIM & Blocked Senders */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <section className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-4">
            <div className="flex items-center gap-2">
              <Smartphone className="w-4 h-4 text-blue-600 dark:text-blue-400" />
              <h2 className="text-base font-bold text-slate-900 dark:text-slate-50">
                Dual-SIM Preferences
              </h2>
            </div>

            <div className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                  Default outgoing SIM
                </label>
                <div className="grid grid-cols-2 gap-2">
                  {([1, 2] as const).map((slot) => (
                    <button
                      key={slot}
                      type="button"
                      onClick={() => onUpdateSettings({ defaultSim: slot })}
                      className={`min-h-[42px] px-3 rounded-xl text-xs font-semibold border transition-colors ${
                        settings.defaultSim === slot
                          ? 'bg-blue-600 text-white border-blue-600 dark:bg-blue-500 dark:text-white dark:border-blue-500'
                          : 'bg-slate-50 dark:bg-slate-900 text-slate-700 dark:text-slate-300 border-slate-200 dark:border-slate-700'
                      }`}
                    >
                      {slot === 1 ? settings.sim1Label : settings.sim2Label}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </section>

          <section className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <ShieldBan className="w-4 h-4 text-rose-600 dark:text-rose-400" />
                <h2 className="text-base font-bold text-slate-900 dark:text-slate-50">
                  Blocked Senders
                </h2>
              </div>
              <span className="text-xs text-slate-400 tabular-nums">{blockedThreads.length}</span>
            </div>

            {blockedThreads.length === 0 ? (
              <p className="text-xs text-slate-500 dark:text-slate-400">
                No blocked senders. Block any conversation from its menu to silence future messages.
              </p>
            ) : (
              <div className="space-y-2">
                {blockedThreads.map((t) => (
                  <div
                    key={t.threadId}
                    className="flex items-center justify-between gap-3 py-2 border-b border-slate-100 dark:border-slate-800 last:border-0"
                  >
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                        {t.senderName}
                      </div>
                      <div className="text-xs font-mono text-slate-500 truncate">{t.senderId}</div>
                    </div>
                    <button
                      type="button"
                      onClick={() => onUnblockThread(t.threadId)}
                      className="min-h-[34px] px-3 rounded-lg text-xs font-semibold text-blue-600 dark:text-blue-400 hover:bg-blue-50 dark:hover:bg-blue-950/50"
                    >
                      Unblock
                    </button>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>

        {/* Section 4: Android SMS Backup & Restore (XML / JSON) */}
        <section className="p-5 sm:p-6 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-4">
          <div>
            <h2 className="text-base font-bold text-slate-900 dark:text-slate-50">
              Android SMS Backup & Migration
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 leading-relaxed">
              Export your messages in standard Android SMS Backup &amp; Restore XML format or JSON, or import an existing XML backup locally in your browser (100% on-device, never uploaded).
            </p>
          </div>

          <input
            ref={fileInputRef}
            type="file"
            accept=".xml,.json,text/xml,application/xml,application/json"
            onChange={handleFileChange}
            className="hidden"
          />

          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={onExportXml}
              className="min-h-[42px] px-4 rounded-xl text-xs font-semibold bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white flex items-center gap-2 transition-colors"
            >
              <Download className="w-4 h-4" />
              <span>Export Android XML</span>
            </button>

            <button
              type="button"
              onClick={onExportJson}
              className="min-h-[42px] px-4 rounded-xl text-xs font-semibold bg-slate-100 dark:bg-slate-800 text-slate-800 dark:text-slate-100 hover:bg-slate-200 dark:hover:bg-slate-700 flex items-center gap-2 transition-colors"
            >
              <Download className="w-4 h-4" />
              <span>Export JSON</span>
            </button>

            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="min-h-[42px] px-4 rounded-xl text-xs font-semibold border border-slate-300 dark:border-slate-700 text-slate-800 dark:text-slate-100 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center gap-2 transition-colors"
            >
              <Upload className="w-4 h-4" />
              <span>Import XML / JSON Backup</span>
            </button>

            <button
              type="button"
              onClick={onResetDemoData}
              className="min-h-[42px] px-3.5 rounded-xl text-xs font-medium text-slate-500 dark:text-slate-400 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/30 flex items-center gap-1.5 transition-colors sm:ml-auto"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              <span>Reset sample inbox</span>
            </button>
          </div>
        </section>
      </div>
    </div>
  );
};
