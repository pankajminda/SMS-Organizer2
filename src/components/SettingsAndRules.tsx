import React, { useMemo, useRef, useState } from 'react';
import {
  BatteryLow,
  BellRing,
  Download,
  Lock,
  Moon,
  Plus,
  RotateCcw,
  ShieldBan,
  SlidersHorizontal,
  Smartphone,
  Sun,
  Timer,
  Trash2,
  Upload,
} from 'lucide-react';
import {
  AutoBackupFrequency,
  CleanupSettings,
  CustomRule,
  SmsCategory,
  SmsMessage,
  ThreadMeta,
} from '../types/sms';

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
  batteryLevelPercent?: number | null;
  isBatterySaverActive?: boolean;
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
  batteryLevelPercent = null,
  isBatterySaverActive = false,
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

    const effectiveOtpDays = settings.autoDeleteOtpAfter24h ? 1 : settings.otpRetentionDays;

    for (const m of messages) {
      if (m.starred) continue;
      const ageMs = now - m.timestamp;
      if (effectiveOtpDays > 0 && m.otp && ageMs >= effectiveOtpDays * DAY_MS) {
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
    <div className="h-full overflow-y-auto sift-scroll bg-white dark:bg-[#131314]">
      {/* Compact Header matching app screens */}
      <div className="sticky top-0 z-10 bg-[#F6F8FC] dark:bg-[#1E1F20] border-b border-[#E0E2E0] dark:border-[#3C4043] px-4 sm:px-6 h-12 flex items-center justify-between gap-3">
        <h1 className="text-[15px] font-medium text-[#1F1F1F] dark:text-[#E3E3E3] truncate">
          Rules &amp; Settings
        </h1>
        <button
          type="button"
          onClick={onToggleDarkMode}
          className="h-8 px-3 rounded-lg border border-[#E0E2E0] dark:border-[#3C4043] bg-white dark:bg-[#131314] text-xs font-medium text-[#5F6368] dark:text-[#C4C7C5] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C] flex items-center gap-1.5 transition-colors whitespace-nowrap"
        >
          {darkMode ? <Sun className="w-3.5 h-3.5 text-amber-400" /> : <Moon className="w-3.5 h-3.5" />}
          <span>{darkMode ? 'Light' : 'Dark'}</span>
        </button>
      </div>

      <div className="max-w-3xl mx-auto divide-y divide-[#E0E2E0]/70 dark:divide-[#3C4043]/60 pb-24 lg:pb-12">
        {/* Section 1: Backup & Restore */}
        <section className="px-4 sm:px-6 py-5 space-y-4">
          <div className="text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
            Backup &amp; Restore
          </div>
          <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] leading-relaxed">
            Export messages in Android SMS Backup &amp; Restore XML or JSON, or import an existing backup locally on-device.
          </p>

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
              className="h-9 px-4 rounded-lg text-xs font-medium bg-[#1A73E8] hover:bg-[#1557B0] dark:bg-[#8AB4F8] dark:hover:bg-[#AECBFA] text-white dark:text-[#041E49] flex items-center gap-2 transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Export XML</span>
            </button>

            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="h-9 px-4 rounded-lg text-xs font-medium border border-[#DADCE0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C] flex items-center gap-2 transition-colors whitespace-nowrap"
            >
              <Upload className="w-3.5 h-3.5" />
              <span>Restore Backup</span>
            </button>

            <button
              type="button"
              onClick={onExportJson}
              className="h-9 px-3.5 rounded-lg text-xs font-medium text-[#5F6368] dark:text-[#C4C7C5] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C] flex items-center gap-1.5 transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Export JSON</span>
            </button>

            <button
              type="button"
              onClick={onResetDemoData}
              className="h-9 px-3 rounded-lg text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#D93025] dark:hover:text-[#F28B82] hover:bg-[#FCE8E6]/50 dark:hover:bg-[#5C1A16]/30 flex items-center gap-1.5 transition-colors whitespace-nowrap sm:ml-auto"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              <span>Reset sample inbox</span>
            </button>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-[#E0E2E0]/60 dark:border-[#3C4043]/50">
            <div>
              <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">
                Auto backup schedule
              </div>
              <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]">
                Keeps up to 5 rotating local XML snapshots automatically.
              </p>
            </div>
            <div className="flex items-center gap-1.5">
              {(['Off', 'Daily', 'Weekly', 'Monthly'] as AutoBackupFrequency[]).map((freq) => (
                <button
                  key={freq}
                  type="button"
                  onClick={() => onUpdateSettings({ autoBackupFrequency: freq })}
                  className={`h-8 px-3 rounded-lg text-xs font-medium border transition-colors ${
                    settings.autoBackupFrequency === freq
                      ? 'bg-[#D3E3FD] text-[#041E49] border-transparent dark:bg-[#0842A0] dark:text-[#D3E3FD]'
                      : 'bg-white dark:bg-[#131314] text-[#5F6368] dark:text-[#9AA0A6] border-[#E0E2E0] dark:border-[#3C4043] hover:bg-[#F1F3F4] dark:hover:bg-[#282A2C]'
                  }`}
                >
                  {freq}
                </button>
              ))}
            </div>
          </div>
        </section>

        {/* Section 1.5: Notifications & Privacy */}
        <section className="px-4 sm:px-6 py-5 space-y-3">
          <div className="text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
            Notifications &amp; Privacy
          </div>

          <div
            onClick={() =>
              onUpdateSettings({ hideSensitiveOnLockScreen: !settings.hideSensitiveOnLockScreen })
            }
            className="flex items-center justify-between gap-4 p-3.5 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0]/80 dark:border-[#3C4043]/80 cursor-pointer hover:bg-[#EDF2FA] dark:hover:bg-[#282A2C] transition-colors"
          >
            <div className="flex items-start gap-3 min-w-0">
              <Lock className="w-4 h-4 mt-0.5 shrink-0 text-[#1A73E8] dark:text-[#8AB4F8]" />
              <div className="min-w-0">
                <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">
                  Hide OTP &amp; bank details on lock screen
                </div>
                <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] mt-0.5 leading-relaxed">
                  Redacts OTP codes and financial alerts until the device is unlocked.
                </p>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.hideSensitiveOnLockScreen}
              aria-label="Hide OTP and bank details on lock screen"
              onClick={(e) => {
                e.stopPropagation();
                onUpdateSettings({
                  hideSensitiveOnLockScreen: !settings.hideSensitiveOnLockScreen,
                });
              }}
              className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-[#1A73E8] ${
                settings.hideSensitiveOnLockScreen
                  ? 'bg-[#1A73E8] dark:bg-[#8AB4F8]'
                  : 'bg-[#DADCE0] dark:bg-[#5F6368]'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white dark:bg-[#131314] shadow-sm transition-transform ${
                  settings.hideSensitiveOnLockScreen ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>

          <div
            onClick={() =>
              onUpdateSettings({ proactiveReminderAlerts: !settings.proactiveReminderAlerts })
            }
            className="flex items-center justify-between gap-4 p-3.5 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0]/80 dark:border-[#3C4043]/80 cursor-pointer hover:bg-[#EDF2FA] dark:hover:bg-[#282A2C] transition-colors"
          >
            <div className="flex items-start gap-3 min-w-0">
              <BellRing className="w-4 h-4 mt-0.5 shrink-0 text-[#1A73E8] dark:text-[#8AB4F8]" />
              <div className="min-w-0">
                <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">
                  Upcoming bill &amp; travel alerts
                </div>
                <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] mt-0.5 leading-relaxed">
                  Posts proactive alerts when unpaid bills, flights, trains, or deliveries are due today or tomorrow.
                </p>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.proactiveReminderAlerts}
              aria-label="Upcoming bill and travel alerts"
              onClick={(e) => {
                e.stopPropagation();
                onUpdateSettings({
                  proactiveReminderAlerts: !settings.proactiveReminderAlerts,
                });
              }}
              className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-[#1A73E8] ${
                settings.proactiveReminderAlerts
                  ? 'bg-[#1A73E8] dark:bg-[#8AB4F8]'
                  : 'bg-[#DADCE0] dark:bg-[#5F6368]'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white dark:bg-[#131314] shadow-sm transition-transform ${
                  settings.proactiveReminderAlerts ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>
        </section>

        {/* Section 2: Power & Background Sync */}
        <section className="px-4 sm:px-6 py-5 space-y-3">
          <div className="text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
            Power &amp; Background Sync
          </div>
          <div
            onClick={() => onUpdateSettings({ batterySaverMode: !settings.batterySaverMode })}
            className="flex items-center justify-between gap-4 p-3.5 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0]/80 dark:border-[#3C4043]/80 cursor-pointer hover:bg-[#EDF2FA] dark:hover:bg-[#282A2C] transition-colors"
          >
            <div className="flex items-start gap-3 min-w-0">
              <BatteryLow className="w-4 h-4 mt-0.5 shrink-0 text-[#1A73E8] dark:text-[#8AB4F8]" />
              <div className="min-w-0">
                <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">
                  Battery-saving mode
                </div>
                <p
                  className={`text-xs font-normal mt-0.5 leading-relaxed ${
                    isBatterySaverActive
                      ? 'text-[#1A73E8] dark:text-[#8AB4F8]'
                      : 'text-[#5F6368] dark:text-[#9AA0A6]'
                  }`}
                >
                  {isBatterySaverActive && batteryLevelPercent !== null
                    ? `Active (${batteryLevelPercent}% battery) · Background sync reduced for Promotions & Spam. Personal, Transactions, and OTPs stay real-time.`
                    : 'Reduces background sync frequency for Promotions & Spam when device battery is below 20%. Personal, Transactions, and OTPs stay real-time.'}
                </p>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.batterySaverMode}
              aria-label="Battery-saving mode"
              onClick={(e) => {
                e.stopPropagation();
                onUpdateSettings({ batterySaverMode: !settings.batterySaverMode });
              }}
              className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-[#1A73E8] ${
                settings.batterySaverMode
                  ? 'bg-[#1A73E8] dark:bg-[#8AB4F8]'
                  : 'bg-[#DADCE0] dark:bg-[#5F6368]'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white dark:bg-[#131314] shadow-sm transition-transform ${
                  settings.batterySaverMode ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>
        </section>

        {/* Section 3: Auto-Cleanup */}
        <section className="px-4 sm:px-6 py-5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
                Auto-Cleanup
              </div>
              <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] mt-1">
                Purge expired OTPs, old promotions, and spam automatically. Starred messages are always kept.
              </p>
            </div>
            <button
              type="button"
              onClick={onRunCleanupNow}
              disabled={cleanupCandidates.total === 0}
              className="h-9 px-4 rounded-lg text-xs font-medium border border-[#DADCE0] dark:border-[#3C4043] text-[#1A73E8] dark:text-[#8AB4F8] hover:bg-[#EAF1FB] dark:hover:bg-[#0842A0]/30 disabled:opacity-40 transition-colors whitespace-nowrap"
            >
              Run cleanup ({cleanupCandidates.total})
            </button>
          </div>

          {/* Opt-in automatic 24h OTP deletion toggle */}
          <div
            onClick={() =>
              onUpdateSettings({ autoDeleteOtpAfter24h: !settings.autoDeleteOtpAfter24h })
            }
            className="flex items-center justify-between gap-4 p-3.5 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0]/80 dark:border-[#3C4043]/80 cursor-pointer hover:bg-[#EDF2FA] dark:hover:bg-[#282A2C] transition-colors"
          >
            <div className="flex items-start gap-3 min-w-0">
              <Timer className="w-4 h-4 mt-0.5 shrink-0 text-[#1A73E8] dark:text-[#8AB4F8]" />
              <div className="min-w-0">
                <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">
                  Auto-delete OTPs after 24 hours
                </div>
                <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] mt-0.5 leading-relaxed">
                  Automatically deletes expired OTP SMS older than 24h in the background. Starred messages are kept.
                </p>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.autoDeleteOtpAfter24h}
              aria-label="Auto-delete OTPs after 24 hours"
              onClick={(e) => {
                e.stopPropagation();
                onUpdateSettings({ autoDeleteOtpAfter24h: !settings.autoDeleteOtpAfter24h });
              }}
              className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-[#1A73E8] ${
                settings.autoDeleteOtpAfter24h
                  ? 'bg-[#1A73E8] dark:bg-[#8AB4F8]'
                  : 'bg-[#DADCE0] dark:bg-[#5F6368]'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white dark:bg-[#131314] shadow-sm transition-transform ${
                  settings.autoDeleteOtpAfter24h ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="space-y-1">
              <label
                htmlFor="otp-retention"
                className="block text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]"
              >
                Delete OTPs after
              </label>
              <select
                id="otp-retention"
                value={settings.autoDeleteOtpAfter24h ? 1 : settings.otpRetentionDays}
                disabled={settings.autoDeleteOtpAfter24h}
                onChange={(e) => onUpdateSettings({ otpRetentionDays: Number(e.target.value) })}
                className="w-full h-10 px-3 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] disabled:opacity-60 disabled:cursor-not-allowed"
              >
                <option value={1}>24 hours</option>
                <option value={3}>3 days</option>
                <option value={7}>7 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                {settings.autoDeleteOtpAfter24h
                  ? 'Auto-cleaning after 24h'
                  : `${cleanupCandidates.expiredOtps} ready to clean`}
              </div>
            </div>

            <div className="space-y-1">
              <label
                htmlFor="promo-retention"
                className="block text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]"
              >
                Delete Promotions after
              </label>
              <select
                id="promo-retention"
                value={settings.promoRetentionDays}
                onChange={(e) => onUpdateSettings({ promoRetentionDays: Number(e.target.value) })}
                className="w-full h-10 px-3 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]"
              >
                <option value={7}>7 days</option>
                <option value={15}>15 days</option>
                <option value={30}>30 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                {cleanupCandidates.oldPromos} ready to clean
              </div>
            </div>

            <div className="space-y-1">
              <label
                htmlFor="spam-retention"
                className="block text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]"
              >
                Delete Spam after
              </label>
              <select
                id="spam-retention"
                value={settings.spamRetentionDays}
                onChange={(e) => onUpdateSettings({ spamRetentionDays: Number(e.target.value) })}
                className="w-full h-10 px-3 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3]"
              >
                <option value={1}>24 hours</option>
                <option value={7}>7 days</option>
                <option value={0}>Never</option>
              </select>
              <div className="text-[11px] text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                {cleanupCandidates.oldSpam} ready to clean
              </div>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 pt-1 text-xs">
            <label className="flex items-center justify-between gap-3 px-3 py-2.5 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] cursor-pointer">
              <span className="font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">Top OTP banner</span>
              <input
                type="checkbox"
                checked={settings.showOtpBanner}
                onChange={(e) => onUpdateSettings({ showOtpBanner: e.target.checked })}
                className="w-4 h-4 accent-[#1A73E8]"
              />
            </label>
            <label className="flex items-center justify-between gap-3 px-3 py-2.5 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] cursor-pointer">
              <span className="font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">Auto-parse Finance</span>
              <input
                type="checkbox"
                checked={settings.autoExtractFinance}
                onChange={(e) => onUpdateSettings({ autoExtractFinance: e.target.checked })}
                className="w-4 h-4 accent-[#1A73E8]"
              />
            </label>
            <label className="flex items-center justify-between gap-3 px-3 py-2.5 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] cursor-pointer">
              <span className="font-normal text-[#1F1F1F] dark:text-[#E3E3E3]">Auto-create Reminders</span>
              <input
                type="checkbox"
                checked={settings.autoExtractReminders}
                onChange={(e) => onUpdateSettings({ autoExtractReminders: e.target.checked })}
                className="w-4 h-4 accent-[#1A73E8]"
              />
            </label>
          </div>
        </section>

        {/* Section 3: Custom Routing Rules */}
        <section className="px-4 sm:px-6 py-5 space-y-4">
          <div className="flex items-center gap-2 text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
            <SlidersHorizontal className="w-3.5 h-3.5" />
            <span>Custom Routing Rules</span>
          </div>

          <form onSubmit={handleAddRule} className="grid grid-cols-1 sm:grid-cols-12 gap-2.5">
            <input
              type="text"
              value={ruleName}
              onChange={(e) => setRuleName(e.target.value)}
              placeholder="Rule name (optional)"
              className="sm:col-span-4 h-10 px-3 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-sm text-[#1F1F1F] dark:text-[#E3E3E3]"
            />
            <input
              type="text"
              required
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              placeholder="Keyword or Sender ID"
              className="sm:col-span-3 h-10 px-3 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-sm text-[#1F1F1F] dark:text-[#E3E3E3]"
            />
            <select
              value={matchField}
              onChange={(e) => setMatchField(e.target.value as 'sender' | 'body' | 'both')}
              className="sm:col-span-2 h-10 px-2.5 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-xs text-[#1F1F1F] dark:text-[#E3E3E3]"
            >
              <option value="both">Sender or Text</option>
              <option value="sender">Sender only</option>
              <option value="body">Body only</option>
            </select>
            <select
              value={targetCategory}
              onChange={(e) => setTargetCategory(e.target.value as SmsCategory)}
              className="sm:col-span-3 h-10 px-2.5 rounded-lg bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-xs text-[#1F1F1F] dark:text-[#E3E3E3]"
            >
              <option value="personal">Move to Personal</option>
              <option value="transactions">Move to Transactions</option>
              <option value="promotions">Move to Promotions</option>
              <option value="spam">Move to Spam</option>
            </select>

            <div className="sm:col-span-12 flex flex-wrap items-center justify-between gap-3 pt-1">
              <label className="flex items-center gap-2 text-xs text-[#5F6368] dark:text-[#9AA0A6] cursor-pointer">
                <input
                  type="checkbox"
                  checked={autoStar}
                  onChange={(e) => setAutoStar(e.target.checked)}
                  className="w-4 h-4 accent-[#1A73E8]"
                />
                <span>Automatically star matching messages</span>
              </label>
              <button
                type="submit"
                className="h-9 px-4 rounded-lg text-xs font-medium bg-[#1A73E8] hover:bg-[#1557B0] dark:bg-[#8AB4F8] dark:hover:bg-[#AECBFA] text-white dark:text-[#041E49] flex items-center gap-1.5 whitespace-nowrap"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Add rule</span>
              </button>
            </div>
          </form>

          <div className="divide-y divide-[#E0E2E0]/60 dark:divide-[#3C4043]/50">
            {rules.map((rule) => (
              <div key={rule.id} className="py-2.5 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] truncate">
                    {rule.name}
                  </div>
                  <div className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]">
                    Matches <span className="font-mono text-[#1F1F1F] dark:text-[#E3E3E3]">"{rule.keyword}"</span> in{' '}
                    {rule.matchField} · Move to <span className="capitalize">{rule.targetCategory}</span>
                    {rule.autoStar ? ' · Auto-star' : ''}
                  </div>
                </div>
                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => onToggleRule(rule.id)}
                    className={`h-8 px-3 rounded-lg text-xs font-medium transition-colors whitespace-nowrap ${
                      rule.enabled
                        ? 'bg-[#D3E3FD] dark:bg-[#0842A0] text-[#041E49] dark:text-[#D3E3FD]'
                        : 'bg-[#F1F3F4] dark:bg-[#282A2C] text-[#5F6368] dark:text-[#9AA0A6]'
                    }`}
                  >
                    {rule.enabled ? 'Active' : 'Paused'}
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteRule(rule.id)}
                    aria-label={`Delete rule ${rule.name}`}
                    className="h-8 w-8 flex items-center justify-center rounded-lg text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#D93025] hover:bg-[#FCE8E6]/60 dark:hover:bg-[#5C1A16]/30"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        </section>

        {/* Section 4: Dual-SIM & Blocked Senders */}
        <section className="px-4 sm:px-6 py-5 grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="space-y-3">
            <div className="flex items-center gap-2 text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
              <Smartphone className="w-3.5 h-3.5" />
              <span>Dual-SIM Preferences</span>
            </div>
            <div className="grid grid-cols-2 gap-2">
              {([1, 2] as const).map((slot) => (
                <button
                  key={slot}
                  type="button"
                  onClick={() => onUpdateSettings({ defaultSim: slot })}
                  className={`h-9 px-3 rounded-lg text-xs font-medium border transition-colors whitespace-nowrap ${
                    settings.defaultSim === slot
                      ? 'bg-[#D3E3FD] text-[#041E49] border-transparent dark:bg-[#0842A0] dark:text-[#D3E3FD]'
                      : 'bg-white dark:bg-[#131314] text-[#5F6368] dark:text-[#9AA0A6] border-[#E0E2E0] dark:border-[#3C4043]'
                  }`}
                >
                  {slot === 1 ? settings.sim1Label : settings.sim2Label}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
                <ShieldBan className="w-3.5 h-3.5" />
                <span>Blocked Senders</span>
              </div>
              <span className="text-xs text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                {blockedThreads.length}
              </span>
            </div>

            {blockedThreads.length === 0 ? (
              <p className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]">
                No blocked senders. Block any conversation from its menu to silence future messages.
              </p>
            ) : (
              <div className="divide-y divide-[#E0E2E0]/60 dark:divide-[#3C4043]/50">
                {blockedThreads.map((t) => (
                  <div key={t.threadId} className="flex items-center justify-between gap-3 py-2">
                    <div className="min-w-0">
                      <div className="text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] truncate">
                        {t.senderName}
                      </div>
                      <div className="text-xs font-mono text-[#5F6368] dark:text-[#9AA0A6] truncate">
                        {t.senderId}
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => onUnblockThread(t.threadId)}
                      className="h-8 px-3 rounded-lg text-xs font-medium text-[#1A73E8] dark:text-[#8AB4F8] hover:bg-[#EAF1FB] dark:hover:bg-[#0842A0]/30 whitespace-nowrap"
                    >
                      Unblock
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </section>
      </div>
    </div>
  );
};
