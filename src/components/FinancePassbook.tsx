import React, { useMemo, useState } from 'react';
import {
  ArrowDownLeft,
  ArrowUpRight,
  Building2,
  ChevronRight,
  CreditCard,
  Filter,
  Wallet,
} from 'lucide-react';
import { ExpenseCategory, SmsMessage } from '../types/sms';
import { formatCurrency, formatRelativeTime } from '../utils/smsParser';

interface FinancePassbookProps {
  messages: SmsMessage[];
  onOpenThread: (threadId: string) => void;
}

interface AccountSnapshot {
  key: string;
  bankName: string;
  accountMask: string;
  currency: '₹' | '$' | '€' | '£';
  balance?: number;
  lastUpdated: number;
  txnCount: number;
  threadId: string;
}

export const FinancePassbook: React.FC<FinancePassbookProps> = ({ messages, onOpenThread }) => {
  const [txnTypeFilter, setTxnTypeFilter] = useState<'all' | 'debit' | 'credit'>('all');
  const [selectedCategory, setSelectedCategory] = useState<ExpenseCategory | 'all'>('all');
  const [selectedAccountKey, setSelectedAccountKey] = useState<string>('all');

  const txnMessages = useMemo(() => {
    return messages
      .filter((m) => m.transaction)
      .sort((a, b) => b.timestamp - a.timestamp);
  }, [messages]);

  const primaryCurrency = txnMessages[0]?.transaction?.currency ?? '₹';

  const accounts = useMemo<AccountSnapshot[]>(() => {
    const map = new Map<string, AccountSnapshot>();
    for (const msg of txnMessages) {
      const tx = msg.transaction!;
      const key = `${tx.bankName}-${tx.accountMask}`;
      const existing = map.get(key);
      if (!existing) {
        map.set(key, {
          key,
          bankName: tx.bankName,
          accountMask: tx.accountMask,
          currency: tx.currency,
          balance: tx.balance,
          lastUpdated: msg.timestamp,
          txnCount: 1,
          threadId: msg.threadId,
        });
      } else {
        existing.txnCount += 1;
        if (existing.balance === undefined && tx.balance !== undefined) {
          existing.balance = tx.balance;
        }
      }
    }
    return Array.from(map.values());
  }, [txnMessages]);

  const { totalSpent, totalCredited, categoryTotals } = useMemo(() => {
    let spent = 0;
    let credited = 0;
    const catMap = new Map<ExpenseCategory, number>();

    for (const msg of txnMessages) {
      const tx = msg.transaction!;
      if (selectedAccountKey !== 'all' && `${tx.bankName}-${tx.accountMask}` !== selectedAccountKey) {
        continue;
      }
      if (tx.type === 'debit') {
        spent += tx.amount;
        catMap.set(tx.expenseCategory, (catMap.get(tx.expenseCategory) || 0) + tx.amount);
      } else {
        credited += tx.amount;
      }
    }

    const sortedCats = Array.from(catMap.entries()).sort((a, b) => b[1] - a[1]);
    return { totalSpent: spent, totalCredited: credited, categoryTotals: sortedCats };
  }, [txnMessages, selectedAccountKey]);

  const filteredTransactions = useMemo(() => {
    return txnMessages.filter((msg) => {
      const tx = msg.transaction!;
      if (txnTypeFilter !== 'all' && tx.type !== txnTypeFilter) return false;
      if (selectedCategory !== 'all' && tx.expenseCategory !== selectedCategory) return false;
      if (
        selectedAccountKey !== 'all' &&
        `${tx.bankName}-${tx.accountMask}` !== selectedAccountKey
      ) {
        return false;
      }
      return true;
    });
  }, [txnMessages, txnTypeFilter, selectedCategory, selectedAccountKey]);

  return (
    <div className="h-full overflow-y-auto sift-scroll bg-slate-50 dark:bg-[#0B1117]">
      <div className="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-8 pb-24 lg:pb-10">
        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
              Finance Passbook
            </h1>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
              Balances and expenses extracted automatically from your bank, UPI, and card SMS alerts.
            </p>
          </div>
          {selectedAccountKey !== 'all' && (
            <button
              type="button"
              onClick={() => setSelectedAccountKey('all')}
              className="self-start sm:self-auto min-h-[38px] px-3.5 rounded-xl text-xs font-semibold text-blue-700 dark:text-blue-300 bg-blue-50 dark:bg-blue-950/60 hover:bg-blue-100 dark:hover:bg-blue-900/50 transition-colors"
            >
              Show all accounts
            </button>
          )}
        </div>

        {/* Account Cards Strip */}
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Detected Accounts
            </h2>
            <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
              {accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}
            </span>
          </div>

          {accounts.length === 0 ? (
            <div className="p-8 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 text-center text-sm text-slate-500 dark:text-slate-400">
              No bank or card SMS alerts detected yet. Use Test SMS to simulate a transaction alert.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              {accounts.map((acct) => {
                const isSelected = selectedAccountKey === acct.key;
                return (
                  <button
                    key={acct.key}
                    type="button"
                    onClick={() =>
                      setSelectedAccountKey((prev) => (prev === acct.key ? 'all' : acct.key))
                    }
                    className={`text-left p-5 rounded-2xl border transition-colors ${
                      isSelected
                        ? 'bg-blue-50/70 dark:bg-blue-950/35 border-blue-600 dark:border-blue-500'
                        : 'bg-white dark:bg-[#111922] border-slate-200 dark:border-slate-800 hover:border-slate-300 dark:hover:border-slate-700'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                          {acct.bankName}
                        </div>
                        <div className="text-xs text-slate-500 dark:text-slate-400 font-mono mt-0.5">
                          {acct.accountMask} · {acct.txnCount} alerts
                        </div>
                      </div>
                      <div className="w-9 h-9 rounded-xl bg-slate-100 dark:bg-slate-800 flex items-center justify-center text-slate-600 dark:text-slate-300 shrink-0">
                        <Building2 className="w-4 h-4" />
                      </div>
                    </div>

                    <div className="mt-5">
                      <div className="text-xs text-slate-500 dark:text-slate-400">
                        {acct.balance !== undefined ? 'Latest SMS balance' : 'Card / Wallet activity'}
                      </div>
                      <div className="font-mono text-2xl font-bold tracking-tight text-slate-950 dark:text-white tabular-nums mt-0.5">
                        {acct.balance !== undefined
                          ? formatCurrency(acct.balance, acct.currency)
                          : 'Tracked'}
                      </div>
                      <div className="text-[11px] text-slate-400 dark:text-slate-500 mt-1">
                        Updated {formatRelativeTime(acct.lastUpdated)}
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </section>

        {/* Cashflow Overview + Category Breakdown */}
        <section className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Monthly Totals + Category Bars */}
          <div className="lg:col-span-5 space-y-4">
            <div className="grid grid-cols-2 gap-4">
              <div className="p-4 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800">
                <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
                  <span>Total Spent</span>
                  <ArrowUpRight className="w-4 h-4 text-rose-600 dark:text-rose-400" />
                </div>
                <div className="font-mono text-xl font-bold text-slate-950 dark:text-white tabular-nums mt-2">
                  {formatCurrency(totalSpent, primaryCurrency)}
                </div>
                <div className="text-[11px] text-slate-400 dark:text-slate-500 mt-1">
                  Across tracked SMS
                </div>
              </div>

              <div className="p-4 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800">
                <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
                  <span>Total Credited</span>
                  <ArrowDownLeft className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
                </div>
                <div className="font-mono text-xl font-bold text-emerald-700 dark:text-emerald-400 tabular-nums mt-2">
                  {formatCurrency(totalCredited, primaryCurrency)}
                </div>
                <div className="text-[11px] text-slate-400 dark:text-slate-500 mt-1">
                  Income & refunds
                </div>
              </div>
            </div>

            <div className="p-5 rounded-2xl bg-white dark:bg-[#111922] border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                  Spend by Category
                </h3>
                {selectedCategory !== 'all' && (
                  <button
                    type="button"
                    onClick={() => setSelectedCategory('all')}
                    className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
                  >
                    Clear filter
                  </button>
                )}
              </div>

              {categoryTotals.length === 0 ? (
                <p className="text-xs text-slate-500 dark:text-slate-400 py-4">
                  No debit transactions recorded yet.
                </p>
              ) : (
                <div className="space-y-3">
                  {categoryTotals.map(([cat, amount]) => {
                    const pct = totalSpent > 0 ? Math.round((amount / totalSpent) * 100) : 0;
                    const active = selectedCategory === cat;
                    return (
                      <button
                        key={cat}
                        type="button"
                        onClick={() =>
                          setSelectedCategory((prev) => (prev === cat ? 'all' : cat))
                        }
                        className={`w-full text-left space-y-1.5 p-2 -mx-2 rounded-xl transition-colors ${
                          active
                            ? 'bg-blue-50 dark:bg-blue-950/40'
                            : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'
                        }`}
                      >
                        <div className="flex items-center justify-between text-xs">
                          <span className="font-medium text-slate-800 dark:text-slate-200">
                            {cat}
                          </span>
                          <span className="font-mono tabular-nums text-slate-600 dark:text-slate-300">
                            {formatCurrency(amount, primaryCurrency)} · {pct}%
                          </span>
                        </div>
                        <div className="w-full h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
                          <div
                            className="h-full rounded-full bg-blue-600 dark:bg-blue-400 transition-all"
                            style={{ width: `${Math.max(4, pct)}%` }}
                          />
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          </div>

          {/* Transaction Ledger */}
          <div className="lg:col-span-7 bg-white dark:bg-[#111922] rounded-2xl border border-slate-200 dark:border-slate-800 overflow-hidden">
            <div className="px-5 py-4 border-b border-slate-200/80 dark:border-slate-800 flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <Wallet className="w-4 h-4 text-slate-400" />
                <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                  Transaction History
                </h3>
                <span className="text-xs text-slate-400 dark:text-slate-500 tabular-nums">
                  · {filteredTransactions.length}
                </span>
              </div>

              <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-800/80">
                {(['all', 'debit', 'credit'] as const).map((t) => (
                  <button
                    key={t}
                    type="button"
                    onClick={() => setTxnTypeFilter(t)}
                    className={`px-3 py-1 rounded-lg text-xs font-medium capitalize transition-colors ${
                      txnTypeFilter === t
                        ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-xs'
                        : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                    }`}
                  >
                    {t === 'all' ? 'All' : t === 'debit' ? 'Debits' : 'Credits'}
                  </button>
                ))}
              </div>
            </div>

            {filteredTransactions.length === 0 ? (
              <div className="px-6 py-12 text-center space-y-1.5">
                <Filter className="w-5 h-5 text-slate-400 mx-auto" />
                <p className="text-sm font-medium text-slate-700 dark:text-slate-200">
                  No matching transactions
                </p>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Adjust the account, type, or category filter above.
                </p>
              </div>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800/70">
                {filteredTransactions.map((msg) => {
                  const tx = msg.transaction!;
                  return (
                    <button
                      key={msg.id}
                      type="button"
                      onClick={() => onOpenThread(msg.threadId)}
                      className="w-full px-5 py-4 text-left hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors flex items-center justify-between gap-4"
                    >
                      <div className="flex items-center gap-3.5 min-w-0">
                        <div
                          className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 ${
                            tx.type === 'credit'
                              ? 'bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-400'
                              : 'bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300'
                          }`}
                        >
                          {tx.type === 'credit' ? (
                            <ArrowDownLeft className="w-4 h-4" />
                          ) : (
                            <CreditCard className="w-4 h-4" />
                          )}
                        </div>

                        <div className="min-w-0">
                          <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                            {tx.merchant}
                          </div>
                          <div className="text-xs text-slate-500 dark:text-slate-400 truncate mt-0.5">
                            {tx.expenseCategory} · {tx.bankName} {tx.accountMask} ·{' '}
                            {formatRelativeTime(msg.timestamp)}
                          </div>
                        </div>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <div className="text-right">
                          <div
                            className={`font-mono text-sm font-semibold tabular-nums ${
                              tx.type === 'credit'
                                ? 'text-emerald-700 dark:text-emerald-400'
                                : 'text-slate-900 dark:text-slate-100'
                            }`}
                          >
                            {tx.type === 'credit' ? '+' : '-'}
                            {formatCurrency(tx.amount, tx.currency)}
                          </div>
                          <div className="text-[11px] text-slate-400 dark:text-slate-500">
                            {tx.paymentMethod}
                          </div>
                        </div>
                        <ChevronRight className="w-4 h-4 text-slate-300 dark:text-slate-600" />
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        </section>
      </div>
    </div>
  );
};
