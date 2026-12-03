import React, { useMemo, useState } from 'react';
import { Check, Copy, MessageSquare, Search, Tag, Trash2 } from 'lucide-react';
import { SmsMessage } from '../types/sms';
import { formatRelativeTime } from '../utils/smsParser';

interface OffersVaultProps {
  messages: SmsMessage[];
  dismissedOfferIds: Set<string>;
  onDismissOffer: (offerId: string) => void;
  onOpenThread: (threadId: string) => void;
  onCopyCode: (code: string, brand: string) => void;
}

export const OffersVault: React.FC<OffersVaultProps> = ({
  messages,
  dismissedOfferIds,
  onDismissOffer,
  onOpenThread,
  onCopyCode,
}) => {
  const [query, setQuery] = useState('');
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const offers = useMemo(() => {
    return messages
      .filter(
        (m) =>
          m.offer &&
          !dismissedOfferIds.has(m.offer.id) &&
          m.detectedCategory === 'promotions' &&
          !m.reminder
      )
      .map((m) => ({ offer: m.offer!, threadId: m.threadId }))
      .filter(({ offer }) => {
        if (!query.trim()) return true;
        const q = query.toLowerCase();
        return (
          offer.brand.toLowerCase().includes(q) ||
          offer.headline.toLowerCase().includes(q) ||
          (offer.code && offer.code.toLowerCase().includes(q))
        );
      })
      .sort((a, b) => b.offer.receivedAt - a.offer.receivedAt);
  }, [messages, dismissedOfferIds, query]);

  const handleCopy = (offerId: string, code: string, brand: string) => {
    onCopyCode(code, brand);
    setCopiedId(offerId);
    setTimeout(() => {
      setCopiedId((prev) => (prev === offerId ? null : prev));
    }, 1800);
  };

  return (
    <div className="h-full overflow-y-auto sift-scroll bg-slate-50 dark:bg-[#0B1117]">
      <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-6 pb-24 lg:pb-10">
        {/* Header & Search */}
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
              Offers & Coupons
            </h1>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
              Promo codes and cashback deals automatically gathered from your promotional SMS.
            </p>
          </div>
          <div className="relative w-full sm:w-72">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search brand or coupon code..."
              className="w-full h-11 pl-10 pr-4 rounded-xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600/40"
            />
          </div>
        </div>

        {offers.length === 0 ? (
          <div className="p-12 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 text-center space-y-2">
            <Tag className="w-6 h-6 text-slate-400 mx-auto" />
            <p className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              No active offers found
            </p>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Promotional SMS containing coupon codes or discounts will appear here automatically.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {offers.map(({ offer, threadId }) => {
              const isCopied = copiedId === offer.id;
              return (
                <article
                  key={offer.id}
                  className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 flex flex-col justify-between gap-4"
                >
                  <div className="space-y-2.5">
                    <div className="flex items-baseline justify-between gap-3">
                      <span className="text-xs font-semibold text-blue-600 dark:text-blue-400">
                        {offer.brand}
                      </span>
                      <span className="text-xs text-slate-400 dark:text-slate-500 tabular-nums">
                        {offer.expiresText} · {formatRelativeTime(offer.receivedAt)}
                      </span>
                    </div>

                    <h2 className="text-lg font-bold text-slate-950 dark:text-white tracking-tight">
                      {offer.discountText}
                    </h2>

                    <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                      {offer.body}
                    </p>
                  </div>

                  <div className="flex items-center justify-between gap-2 pt-3 border-t border-slate-100 dark:border-slate-800/80">
                    {offer.code ? (
                      <button
                        type="button"
                        onClick={() => handleCopy(offer.id, offer.code!, offer.brand)}
                        className="min-h-[40px] px-3.5 rounded-xl bg-blue-600 hover:bg-blue-700 dark:bg-blue-500 dark:hover:bg-blue-400 text-white text-xs font-semibold flex items-center gap-2 transition-colors"
                      >
                        {isCopied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                        <span className="font-mono tracking-wide">
                          {isCopied ? 'Copied!' : offer.code}
                        </span>
                      </button>
                    ) : (
                      <span className="text-xs text-slate-400 dark:text-slate-500">
                        No code required
                      </span>
                    )}

                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => onOpenThread(threadId)}
                        className="min-h-[40px] px-3 rounded-xl text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1.5"
                      >
                        <MessageSquare className="w-3.5 h-3.5" />
                        <span>SMS</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => onDismissOffer(offer.id)}
                        aria-label={`Dismiss ${offer.brand} offer`}
                        className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-xl text-slate-400 hover:text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-950/40 transition-colors"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};
