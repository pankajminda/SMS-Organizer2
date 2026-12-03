import React, { useMemo, useState } from 'react';
import { Clock, Send, Smartphone, Sparkles, X } from 'lucide-react';
import { SIMULATION_PRESETS } from '../data/seedMessages';
import { CustomRule, SimSlot } from '../types/sms';
import { classifySmsMessage, formatCurrency } from '../utils/smsParser';

interface ComposeModalProps {
  mode: 'compose' | 'simulate';
  defaultSim: SimSlot;
  customRules: CustomRule[];
  onClose: () => void;
  onSendNewMessage: (
    senderId: string,
    senderName: string,
    body: string,
    simSlot: SimSlot,
    scheduledFor?: number
  ) => void;
  onSimulateIncoming: (senderId: string, senderName: string, body: string, simSlot: SimSlot) => void;
}

function getTomorrowMorningTimestamp(): number {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  d.setHours(9, 0, 0, 0);
  return d.getTime();
}

export const ComposeModal: React.FC<ComposeModalProps> = ({
  mode,
  defaultSim,
  customRules,
  onClose,
  onSendNewMessage,
  onSimulateIncoming,
}) => {
  const [activeTab, setActiveTab] = useState<'compose' | 'simulate'>(mode);
  const [senderId, setSenderId] = useState(
    mode === 'simulate' ? SIMULATION_PRESETS[0].senderId : ''
  );
  const [senderName, setSenderName] = useState(
    mode === 'simulate' ? SIMULATION_PRESETS[0].senderName : ''
  );
  const [body, setBody] = useState(mode === 'simulate' ? SIMULATION_PRESETS[0].body : '');
  const [simSlot, setSimSlot] = useState<SimSlot>(defaultSim);
  const [scheduleTrayOpen, setScheduleTrayOpen] = useState(false);
  const [scheduleLabel, setScheduleLabel] = useState<string | null>(null);
  const [scheduledTimestamp, setScheduledTimestamp] = useState<number | undefined>(undefined);
  const [customDateTime, setCustomDateTime] = useState('');

  // Live on-device parser preview for Simulate tab
  const livePreview = useMemo(() => {
    if (activeTab !== 'simulate' || !body.trim()) return null;
    return classifySmsMessage(
      {
        id: 'preview',
        senderId: senderId.trim() || 'VM-SENDER',
        senderName: senderName.trim() || undefined,
        body,
        timestamp: Date.now(),
        direction: 'incoming',
      },
      customRules
    );
  }, [activeTab, senderId, senderName, body, customRules]);

  const canSubmit = senderId.trim().length > 0 && body.trim().length > 0;
  const charCount = body.length;
  const smsSegments = charCount <= 160 ? 1 : Math.floor((charCount - 1) / 153) + 1;

  const applySchedulePreset = (label: string, targetTs: number) => {
    setScheduleLabel(label);
    setScheduledTimestamp(targetTs);
    setScheduleTrayOpen(false);
  };

  const clearSchedule = () => {
    setScheduleLabel(null);
    setScheduledTimestamp(undefined);
    setCustomDateTime('');
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!canSubmit) return;

    if (activeTab === 'simulate') {
      onSimulateIncoming(senderId.trim(), senderName.trim(), body.trim(), simSlot);
      onClose();
      return;
    }

    let finalScheduledTs = scheduledTimestamp;
    if (!finalScheduledTs && customDateTime) {
      const parsed = new Date(customDateTime).getTime();
      if (Number.isFinite(parsed) && parsed > Date.now()) {
        finalScheduledTs = parsed;
      }
    }

    onSendNewMessage(
      senderId.trim(),
      senderName.trim() || senderId.trim(),
      body.trim(),
      simSlot,
      finalScheduledTs
    );
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/45 backdrop-blur-xs p-0 sm:p-4"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-lg bg-white dark:bg-[#131314] rounded-t-3xl sm:rounded-2xl border border-[#E0E2E0] dark:border-[#3C4043] shadow-2xl overflow-hidden max-h-[90vh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Mobile Sheet Handle */}
        <div className="sm:hidden w-10 h-1 bg-[#DADCE0] dark:bg-[#5F6368] rounded-full mx-auto mt-2.5" />

        {/* Compact Header */}
        <div className="flex items-center justify-between px-4 sm:px-5 h-14 bg-[#F6F8FC] dark:bg-[#1E1F20] border-b border-[#E0E2E0] dark:border-[#3C4043] shrink-0">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-white dark:bg-[#131314] border border-[#E0E2E0]/80 dark:border-[#3C4043]">
            <button
              type="button"
              onClick={() => {
                setActiveTab('compose');
                setSenderId('');
                setSenderName('');
                setBody('');
                clearSchedule();
                setScheduleTrayOpen(false);
              }}
              className={`px-3 py-1 rounded-lg text-xs font-medium transition-colors whitespace-nowrap ${
                activeTab === 'compose'
                  ? 'bg-[#D3E3FD] dark:bg-[#0842A0] text-[#041E49] dark:text-[#D3E3FD]'
                  : 'text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#1F1F1F] dark:hover:text-[#E3E3E3]'
              }`}
            >
              New message
            </button>
            <button
              type="button"
              onClick={() => {
                setActiveTab('simulate');
                setSenderId(SIMULATION_PRESETS[0].senderId);
                setSenderName(SIMULATION_PRESETS[0].senderName);
                setBody(SIMULATION_PRESETS[0].body);
                clearSchedule();
                setScheduleTrayOpen(false);
              }}
              className={`px-3 py-1 rounded-lg text-xs font-medium transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                activeTab === 'simulate'
                  ? 'bg-[#D3E3FD] dark:bg-[#0842A0] text-[#041E49] dark:text-[#D3E3FD]'
                  : 'text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#1F1F1F] dark:hover:text-[#E3E3E3]'
              }`}
            >
              <Sparkles className="w-3.5 h-3.5" />
              <span>Test parser</span>
            </button>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Close composer"
            className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31] transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Form */}
        <form onSubmit={handleSubmit} className="flex flex-col flex-1 overflow-hidden">
          <div className="flex-1 overflow-y-auto sift-scroll">
            {/* Simulate Presets */}
            {activeTab === 'simulate' && (
              <div className="px-4 sm:px-5 pt-3.5 pb-2 space-y-2 border-b border-[#E0E2E0]/70 dark:border-[#3C4043]/60">
                <div className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6]">
                  Sample Android SMS alerts
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {SIMULATION_PRESETS.map((preset) => (
                    <button
                      key={preset.id}
                      type="button"
                      onClick={() => {
                        setSenderId(preset.senderId);
                        setSenderName(preset.senderName);
                        setBody(preset.body);
                      }}
                      className="px-2.5 py-1.5 rounded-lg text-xs font-medium bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:bg-[#EAF1FB] dark:hover:bg-[#0842A0]/35 hover:border-[#1A73E8]/40 transition-colors whitespace-nowrap"
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Clean Gmail-style Recipient Rows */}
            <div className="divide-y divide-[#E0E2E0]/70 dark:divide-[#3C4043]/60 border-b border-[#E0E2E0]/70 dark:border-[#3C4043]/60">
              <div className="flex items-center gap-3 px-4 sm:px-5 h-12">
                <label
                  htmlFor="compose-recipient"
                  className="text-sm font-normal text-[#5F6368] dark:text-[#9AA0A6] w-14 shrink-0"
                >
                  {activeTab === 'simulate' ? 'From' : 'To'}
                </label>
                <input
                  id="compose-recipient"
                  type="text"
                  required
                  value={senderId}
                  onChange={(e) => setSenderId(e.target.value)}
                  placeholder={
                    activeTab === 'simulate'
                      ? 'Sender ID (e.g. AD-HDFCBK)'
                      : 'Phone number (e.g. +91 98201 00000)'
                  }
                  className="flex-1 bg-transparent text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] placeholder:text-[#5F6368]/70 dark:placeholder:text-[#9AA0A6]/70 focus:outline-none"
                />
                {senderId && (
                  <button
                    type="button"
                    onClick={() => setSenderId('')}
                    aria-label="Clear recipient"
                    className="p-1 text-[#5F6368] dark:text-[#9AA0A6] hover:text-[#1F1F1F] dark:hover:text-[#E3E3E3]"
                  >
                    <X className="w-4 h-4" />
                  </button>
                )}
              </div>

              <div className="flex items-center gap-3 px-4 sm:px-5 h-11">
                <label
                  htmlFor="compose-name"
                  className="text-xs font-normal text-[#5F6368] dark:text-[#9AA0A6] w-14 shrink-0"
                >
                  Name
                </label>
                <input
                  id="compose-name"
                  type="text"
                  value={senderName}
                  onChange={(e) => setSenderName(e.target.value)}
                  placeholder={
                    activeTab === 'simulate'
                      ? 'Auto-detected if left blank'
                      : 'Optional contact label'
                  }
                  className="flex-1 bg-transparent text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] placeholder:text-[#5F6368]/65 dark:placeholder:text-[#9AA0A6]/65 focus:outline-none"
                />
              </div>
            </div>

            {/* Live On-Device Extraction Preview */}
            {activeTab === 'simulate' && livePreview && (
              <div className="mx-4 sm:mx-5 mt-3.5 p-3 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] space-y-1 text-xs">
                <div className="font-medium text-[#1A73E8] dark:text-[#8AB4F8]">
                  On-device parser detection
                </div>
                <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-[#5F6368] dark:text-[#9AA0A6]">
                  <span>
                    Tab:{' '}
                    <strong className="text-[#1F1F1F] dark:text-[#E3E3E3] capitalize font-medium">
                      {livePreview.detectedCategory}
                    </strong>
                  </span>
                  {livePreview.otp && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span>
                        OTP:{' '}
                        <strong className="font-mono text-[#1A73E8] dark:text-[#8AB4F8]">
                          {livePreview.otp.code}
                        </strong>
                      </span>
                    </>
                  )}
                  {livePreview.transaction && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span>
                        {livePreview.transaction.type === 'credit' ? 'Credit' : 'Debit'}{' '}
                        <strong className="font-mono text-[#1F1F1F] dark:text-[#E3E3E3]">
                          {formatCurrency(
                            livePreview.transaction.amount,
                            livePreview.transaction.currency
                          )}
                        </strong>
                      </span>
                    </>
                  )}
                  {livePreview.reminder && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span>
                        Reminder:{' '}
                        <strong className="text-[#1F1F1F] dark:text-[#E3E3E3] font-medium">
                          {livePreview.reminder.title}
                        </strong>
                      </span>
                    </>
                  )}
                  {livePreview.offer && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span>
                        Offer:{' '}
                        <strong className="text-[#1F1F1F] dark:text-[#E3E3E3] font-medium">
                          {livePreview.offer.code || livePreview.offer.discountText}
                        </strong>
                      </span>
                    </>
                  )}
                </div>
              </div>
            )}

            {/* Armed Schedule Indicator */}
            {activeTab === 'compose' && scheduleLabel && (
              <div className="mx-4 sm:mx-5 mt-3 px-3 py-2 rounded-xl bg-[#EAF1FB] dark:bg-[#0842A0]/35 flex items-center justify-between gap-2 text-xs text-[#1A73E8] dark:text-[#8AB4F8]">
                <span className="flex items-center gap-1.5 font-medium">
                  <Clock className="w-3.5 h-3.5" />
                  Scheduled · {scheduleLabel}
                </span>
                <button
                  type="button"
                  onClick={clearSchedule}
                  aria-label="Clear schedule"
                  className="p-0.5 hover:opacity-75"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            )}

            {/* Expandable Schedule Send Quick Tray */}
            {activeTab === 'compose' && scheduleTrayOpen && (
              <div className="mx-4 sm:mx-5 mt-3 p-3 rounded-xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] space-y-2.5">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-medium text-[#1F1F1F] dark:text-[#E3E3E3]">
                    Schedule delivery
                  </span>
                  <button
                    type="button"
                    onClick={() => setScheduleTrayOpen(false)}
                    className="text-[#1A73E8] dark:text-[#8AB4F8] font-medium"
                  >
                    Dismiss
                  </button>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  <button
                    type="button"
                    onClick={() => applySchedulePreset('In 30 min', Date.now() + 30 * 60 * 1000)}
                    className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] whitespace-nowrap"
                  >
                    In 30m
                  </button>
                  <button
                    type="button"
                    onClick={() => applySchedulePreset('In 1 hour', Date.now() + 60 * 60 * 1000)}
                    className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] whitespace-nowrap"
                  >
                    In 1 hr
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      applySchedulePreset('Tomorrow 9 AM', getTomorrowMorningTimestamp())
                    }
                    className="h-8 px-3 rounded-lg text-xs font-medium bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] whitespace-nowrap"
                  >
                    Tomorrow 9 AM
                  </button>
                </div>
                <div className="flex items-center gap-2">
                  <input
                    type="datetime-local"
                    value={customDateTime}
                    onChange={(e) => {
                      const val = e.target.value;
                      setCustomDateTime(val);
                      const ts = new Date(val).getTime();
                      if (Number.isFinite(ts) && ts > Date.now()) {
                        setScheduledTimestamp(ts);
                        setScheduleLabel(
                          new Date(ts).toLocaleString([], {
                            month: 'short',
                            day: 'numeric',
                            hour: 'numeric',
                            minute: '2-digit',
                          })
                        );
                      }
                    }}
                    className="flex-1 h-9 px-2.5 rounded-lg text-xs bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[#1F1F1F] dark:text-[#E3E3E3]"
                  />
                </div>
              </div>
            )}

            {/* Unified Google Messages-style Bottom Composer Capsule */}
            <div className="p-4 sm:p-5">
              <div className="flex items-end gap-2.5">
                <div className="flex-1 rounded-3xl bg-[#F6F8FC] dark:bg-[#1E1F20] border border-[#E0E2E0] dark:border-[#3C4043] focus-within:border-[#1A73E8] dark:focus-within:border-[#8AB4F8] transition-colors px-3 py-2">
                  <textarea
                    required
                    rows={3}
                    value={body}
                    onChange={(e) => setBody(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) {
                        e.preventDefault();
                        handleSubmit(e);
                      }
                    }}
                    placeholder={
                      activeTab === 'simulate'
                        ? 'Paste a bank alert, OTP, flight PNR, bill reminder, or coupon SMS...'
                        : 'Text message'
                    }
                    className="w-full bg-transparent text-sm font-normal text-[#1F1F1F] dark:text-[#E3E3E3] placeholder:text-[#5F6368]/70 dark:placeholder:text-[#9AA0A6]/70 focus:outline-none resize-none leading-relaxed"
                  />

                  <div className="flex items-center justify-between gap-2 pt-1.5 border-t border-[#E0E2E0]/50 dark:border-[#3C4043]/50">
                    {/* Tactile inline SIM switcher pill */}
                    <button
                      type="button"
                      onClick={() => setSimSlot((s) => (s === 1 ? 2 : 1))}
                      title="Click to switch SIM slot"
                      className="h-7 px-2.5 rounded-full bg-white dark:bg-[#131314] border border-[#E0E2E0] dark:border-[#3C4043] text-[11.5px] font-medium text-[#1F1F1F] dark:text-[#E3E3E3] hover:border-[#1A73E8] flex items-center gap-1.5 transition-colors whitespace-nowrap"
                    >
                      <Smartphone className="w-3.5 h-3.5 text-[#1A73E8] dark:text-[#8AB4F8]" />
                      <span>SIM {simSlot}</span>
                    </button>

                    <div className="flex items-center gap-2">
                      {charCount >= 80 && (
                        <span className="text-[11px] text-[#5F6368] dark:text-[#9AA0A6] tabular-nums">
                          {smsSegments === 1
                            ? `${charCount} / 160`
                            : `${charCount} · ${smsSegments} SMS`}
                        </span>
                      )}

                      {activeTab === 'compose' && (
                        <button
                          type="button"
                          onClick={() => setScheduleTrayOpen((v) => !v)}
                          title="Schedule SMS"
                          aria-label="Schedule SMS"
                          className={`h-8 w-8 rounded-full flex items-center justify-center transition-colors ${
                            scheduleTrayOpen || scheduleLabel
                              ? 'bg-[#D3E3FD] dark:bg-[#0842A0] text-[#1A73E8] dark:text-[#D3E3FD]'
                              : 'text-[#5F6368] dark:text-[#9AA0A6] hover:bg-[#E8EAED] dark:hover:bg-[#2D2F31]'
                          }`}
                        >
                          <Clock className="w-4 h-4" />
                        </button>
                      )}
                    </div>
                  </div>
                </div>

                {/* Dedicated Tactile Circular Primary Send Button */}
                <button
                  type="submit"
                  disabled={!canSubmit}
                  aria-label={
                    activeTab === 'simulate'
                      ? 'Receive and organize SMS'
                      : scheduleLabel
                        ? 'Schedule SMS'
                        : 'Send SMS'
                  }
                  title={
                    activeTab === 'simulate'
                      ? 'Receive & organize SMS'
                      : scheduleLabel
                        ? `Schedule (${scheduleLabel})`
                        : 'Send SMS'
                  }
                  className="h-11 w-11 rounded-full bg-[#1A73E8] hover:bg-[#1557B0] dark:bg-[#8AB4F8] dark:hover:bg-[#AECBFA] text-white dark:text-[#041E49] disabled:bg-[#E8EAED] dark:disabled:bg-[#282A2C] disabled:text-[#9AA0A6] flex items-center justify-center shadow-xs transition-colors shrink-0 mb-1"
                >
                  {activeTab === 'compose' && scheduleLabel ? (
                    <Clock className="w-4 h-4" />
                  ) : (
                    <Send className="w-4 h-4" />
                  )}
                </button>
              </div>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
};
