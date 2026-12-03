import React, { useMemo, useState } from 'react';
import { Copy, Scissors, X } from 'lucide-react';
import { SmsMessage } from '../types/sms';

interface CopyableSnippet {
  label: string;
  value: string;
}

const PNR_REF_REGEX =
  /(?:PNR|AWB|Tracking|Order|Ref|Txn|UTR|Booking)\s*(?:No\.?|ID|#|:|-)?\s*[:#-]?\s*([A-Z0-9-]{5,18})/gi;
const AMOUNT_REGEX = /(?:Rs\.?|INR|₹|\$)\s?[\d,]+(?:\.\d{1,2})?/gi;
const URL_REGEX = /https?:\/\/[^\s]+/gi;
const NUMBER_REGEX = /\b(?:\+?\d{10,13}|\d{4,10})\b/g;

export function extractCopyableSnippets(msg: SmsMessage): CopyableSnippet[] {
  const snippets: CopyableSnippet[] = [];
  const seen = new Set<string>();

  const pushSnippet = (label: string, raw?: string | null) => {
    const val = raw?.trim().replace(/[.,;)\]]+$/, '');
    if (!val || seen.has(val.toLowerCase())) return;
    seen.add(val.toLowerCase());
    snippets.push({ label, value: val });
  };

  pushSnippet('OTP', msg.otp?.code);
  pushSnippet('Ref / PNR', msg.reminder?.referenceCode);
  pushSnippet('Code', msg.offer?.code);

  for (const m of msg.body.matchAll(PNR_REF_REGEX)) {
    if (m[1] && /\d/.test(m[1])) pushSnippet('ID', m[1]);
  }
  for (const m of msg.body.matchAll(AMOUNT_REGEX)) {
    pushSnippet('Amount', m[0]);
  }
  for (const m of msg.body.matchAll(URL_REGEX)) {
    pushSnippet('Link', m[0]);
  }
  for (const m of msg.body.matchAll(NUMBER_REGEX)) {
    pushSnippet(m[0].length >= 10 ? 'Number' : 'Code', m[0]);
  }

  return snippets.slice(0, 8);
}

interface PartialCopyModalProps {
  message: SmsMessage;
  onClose: () => void;
  onCopyText: (text: string, label: string) => void;
}

export const PartialCopyModal: React.FC<PartialCopyModalProps> = ({
  message,
  onClose,
  onCopyText,
}) => {
  const [selectedSnippet, setSelectedSnippet] = useState('');
  const topSnippets = useMemo(() => extractCopyableSnippets(message), [message]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-[2px] p-4"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-2xl bg-white dark:bg-[#141D27] border border-slate-200 dark:border-slate-700 shadow-2xl p-5 space-y-4"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Scissors className="w-4 h-4 text-blue-600 dark:text-blue-400" />
            <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              Select &amp; Copy Part
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <p className="text-xs text-slate-500 dark:text-slate-400">
          Highlight any part of the message below to copy just what you need, or tap a detected snippet.
        </p>

        <textarea
          readOnly
          rows={5}
          value={message.body}
          onSelect={(e) => {
            const target = e.currentTarget;
            const start = target.selectionStart ?? 0;
            const end = target.selectionEnd ?? 0;
            setSelectedSnippet(end > start ? target.value.slice(start, end).trim() : '');
          }}
          className="w-full rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-900/70 p-3 text-sm leading-relaxed text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-blue-500/40 resize-none"
        />

        {selectedSnippet && (
          <div className="rounded-xl bg-blue-50 dark:bg-blue-950/40 border border-blue-200/80 dark:border-blue-800/60 px-3 py-2">
            <div className="text-[11px] font-semibold text-blue-600 dark:text-blue-400">
              Selected ({selectedSnippet.length} chars)
            </div>
            <div className="text-xs font-mono text-slate-900 dark:text-slate-100 truncate mt-0.5">
              {selectedSnippet}
            </div>
          </div>
        )}

        {topSnippets.length > 0 && (
          <div className="space-y-1.5">
            <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
              Quick copy detected parts
            </div>
            <div className="flex flex-wrap gap-1.5">
              {topSnippets.map((item) => (
                <button
                  key={`${item.label}-${item.value}`}
                  type="button"
                  onClick={() => {
                    onCopyText(item.value, item.label);
                    onClose();
                  }}
                  className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-800/80 hover:border-blue-400 dark:hover:border-blue-500 px-2.5 py-1 text-xs transition-colors"
                >
                  <span className="font-semibold text-blue-600 dark:text-blue-400">
                    {item.label}
                  </span>
                  <span className="font-mono text-slate-800 dark:text-slate-200 max-w-[160px] truncate">
                    {item.value}
                  </span>
                  <Copy className="w-3 h-3 text-slate-400" />
                </button>
              ))}
            </div>
          </div>
        )}

        <div className="flex items-center justify-end gap-2 pt-1">
          <button
            type="button"
            onClick={onClose}
            className="px-3 py-1.5 rounded-lg text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={() => {
              if (selectedSnippet) {
                onCopyText(selectedSnippet, 'Selected text');
              } else {
                onCopyText(message.body, 'Message');
              }
              onClose();
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-semibold bg-blue-600 hover:bg-blue-700 text-white transition-colors"
          >
            <Copy className="w-3.5 h-3.5" />
            {selectedSnippet ? 'Copy Selected' : 'Copy All'}
          </button>
        </div>
      </div>
    </div>
  );
};
