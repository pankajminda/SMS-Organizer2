import React, { useMemo, useState } from 'react';
import { Clock, Send, Sparkles, X } from 'lucide-react';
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
  const [scheduleEnabled, setScheduleEnabled] = useState(false);
  const [scheduledDateTime, setScheduledDateTime] = useState('');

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

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!senderId.trim() || !body.trim()) return;

    if (activeTab === 'simulate') {
      onSimulateIncoming(senderId.trim(), senderName.trim(), body.trim(), simSlot);
      onClose();
      return;
    }

    let scheduledTs: number | undefined;
    if (scheduleEnabled && scheduledDateTime) {
      const parsed = new Date(scheduledDateTime).getTime();
      if (Number.isFinite(parsed) && parsed > Date.now()) {
        scheduledTs = parsed;
      }
    }
    onSendNewMessage(senderId.trim(), senderName.trim() || senderId.trim(), body.trim(), simSlot, scheduledTs);
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-950/50 backdrop-blur-xs p-0 sm:p-4"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-lg bg-white dark:bg-[#0F161E] rounded-t-3xl sm:rounded-3xl border border-slate-200 dark:border-slate-800 shadow-2xl overflow-hidden max-h-[90vh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Mobile Sheet Handle */}
        <div className="sm:hidden w-10 h-1.5 bg-slate-300 dark:bg-slate-700 rounded-full mx-auto mt-3" />

        {/* Header */}
        <div className="flex items-center justify-between px-5 pt-4 pb-3 border-b border-slate-200/80 dark:border-slate-800">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-800">
            <button
              type="button"
              onClick={() => {
                setActiveTab('compose');
                setSenderId('');
                setSenderName('');
                setBody('');
              }}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors whitespace-nowrap ${
                activeTab === 'compose'
                  ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-xs'
                  : 'text-slate-600 dark:text-slate-400'
              }`}
            >
              New SMS
            </button>
            <button
              type="button"
              onClick={() => {
                setActiveTab('simulate');
                setSenderId(SIMULATION_PRESETS[0].senderId);
                setSenderName(SIMULATION_PRESETS[0].senderName);
                setBody(SIMULATION_PRESETS[0].body);
              }}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                activeTab === 'simulate'
                  ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-xs'
                  : 'text-slate-600 dark:text-slate-400'
              }`}
            >
              <Sparkles className="w-3.5 h-3.5 text-blue-600 dark:text-blue-400" />
              <span>Test Incoming Parser</span>
            </button>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Form Body */}
        <form onSubmit={handleSubmit} className="p-5 space-y-4 overflow-y-auto sift-scroll">
          {activeTab === 'simulate' && (
            <div className="space-y-2">
              <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
                Try a sample Android SMS or paste any real alert below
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
                    className="px-2.5 py-1.5 rounded-lg text-xs font-medium bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-blue-50 dark:hover:bg-blue-950/60 hover:text-blue-700 dark:hover:text-blue-300 transition-colors"
                  >
                    {preset.label}
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1.5">
                {activeTab === 'simulate' ? 'Sender ID / Number' : 'Recipient Number'}
              </label>
              <input
                type="text"
                required
                value={senderId}
                onChange={(e) => setSenderId(e.target.value)}
                placeholder={activeTab === 'simulate' ? 'e.g. AD-HDFCBK or +91...' : '+91 98201 00000'}
                className="w-full h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-blue-600/40"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1.5">
                Contact / Brand Name (optional)
              </label>
              <input
                type="text"
                value={senderName}
                onChange={(e) => setSenderName(e.target.value)}
                placeholder={activeTab === 'simulate' ? 'Auto-detected if blank' : 'e.g. Priya Verma'}
                className="w-full h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-blue-600/40"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1.5">
              Message Text
            </label>
            <textarea
              required
              rows={4}
              value={body}
              onChange={(e) => setBody(e.target.value)}
              placeholder={
                activeTab === 'simulate'
                  ? 'Paste a bank alert, OTP, flight PNR, bill reminder, or coupon SMS...'
                  : 'Write your message...'
              }
              className="w-full p-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-blue-600/40 resize-none"
            />
          </div>

          {/* Live On-Device Extraction Preview */}
          {activeTab === 'simulate' && livePreview && (
            <div className="p-3.5 rounded-2xl bg-slate-50 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 space-y-1.5 text-xs">
              <div className="font-semibold text-slate-900 dark:text-slate-100">
                On-device parser detection
              </div>
              <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-slate-600 dark:text-slate-400">
                <span>
                  Tab:{' '}
                  <strong className="text-slate-900 dark:text-slate-100 capitalize">
                    {livePreview.detectedCategory}
                  </strong>
                </span>
                {livePreview.otp && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>
                      OTP:{' '}
                      <strong className="font-mono text-blue-600 dark:text-blue-400">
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
                      <strong className="font-mono text-slate-900 dark:text-slate-100">
                        {formatCurrency(
                          livePreview.transaction.amount,
                          livePreview.transaction.currency
                        )}
                      </strong>{' '}
                      ({livePreview.transaction.expenseCategory})
                    </span>
                  </>
                )}
                {livePreview.reminder && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>
                      Reminder:{' '}
                      <strong className="text-slate-900 dark:text-slate-100">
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
                      <strong className="text-slate-900 dark:text-slate-100">
                        {livePreview.offer.code || livePreview.offer.discountText}
                      </strong>
                    </span>
                  </>
                )}
              </div>
            </div>
          )}

          {/* SIM Selection & Optional Schedule */}
          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            <div className="flex items-center gap-1.5">
              <span className="text-xs text-slate-500 dark:text-slate-400 mr-1">Route via</span>
              {([1, 2] as SimSlot[]).map((slot) => (
                <button
                  key={slot}
                  type="button"
                  onClick={() => setSimSlot(slot)}
                  className={`min-h-[36px] px-3 rounded-lg text-xs font-semibold transition-colors ${
                    simSlot === slot
                      ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-950'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300'
                  }`}
                >
                  SIM {slot}
                </button>
              ))}
            </div>

            {activeTab === 'compose' && (
              <button
                type="button"
                onClick={() => setScheduleEnabled((v) => !v)}
                className={`min-h-[36px] px-3 rounded-lg text-xs font-medium flex items-center gap-1.5 transition-colors ${
                  scheduleEnabled
                    ? 'bg-blue-50 dark:bg-blue-950/60 text-blue-700 dark:text-blue-300'
                    : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`}
              >
                <Clock className="w-3.5 h-3.5" />
                <span>{scheduleEnabled ? 'Scheduled' : 'Schedule later'}</span>
              </button>
            )}
          </div>

          {activeTab === 'compose' && scheduleEnabled && (
            <input
              type="datetime-local"
              value={scheduledDateTime}
              onChange={(e) => setScheduledDateTime(e.target.value)}
              className="w-full h-11 px-3.5 rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-slate-100"
            />
          )}

          {/* Submit */}
          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="min-h-[44px] px-4 rounded-xl text-sm font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="min-h-[44px] px-5 rounded-xl text-sm font-semibold text-white bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 flex items-center gap-2 transition-colors"
            >
              <Send className="w-4 h-4" />
              <span>
                {activeTab === 'simulate'
                  ? 'Receive & Organize SMS'
                  : scheduleEnabled && scheduledDateTime
                    ? 'Schedule SMS'
                    : 'Send SMS'}
              </span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
