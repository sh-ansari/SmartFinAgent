import { AlertTriangle, Bot, Send, Sparkles, User } from 'lucide-react';
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { ChatMarkdown } from '../components/chat/ChatMarkdown';
import { Button } from '../components/ui/Button';
import { Card, CardContent } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { extractApiErrorMessage } from '../services/api';
import { chatService } from '../services/chatService';
import { confirmationService } from '../services/confirmationService';
import type { ConfirmationSummaryResponse } from '../types/api';
import { formatDateTime } from '../utils/format';

interface Message {
  id: string;
  role: 'user' | 'assistant' | 'error';
  text: string;
  meta?: string;
}

const QUICK_PROMPTS = [
  'Total expenses this month?',
  'Top 3 spending categories',
  'Check budget alerts',
  'Set my monthly food budget to ₹2,000',
];

export function Chat() {
  const [messages, setMessages] = useState<Message[]>([
    {
      id: 'welcome',
      role: 'assistant',
      text: 'Hi! Ask me to record expenses (e.g. **"I spent ₹500 on Swiggy yesterday"**), check monthly totals, or set budgets. Destructive deletions always require explicit confirmation outside chat.',
    },
  ]);
  const [conversationId, setConversationId] = useState<string | undefined>(undefined);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [pendingConfirmations, setPendingConfirmations] = useState<ConfirmationSummaryResponse[]>([]);
  const scrollRef = useRef<HTMLDivElement | null>(null);

  const loadPending = useCallback(async () => {
    try {
      const items = await confirmationService.getPending();
      setPendingConfirmations(items);
    } catch {
      // Non-blocking notice refresh
    }
  }, []);

  useEffect(() => {
    void loadPending();
  }, [loadPending]);

  useEffect(() => {
    scrollRef.current?.scrollTo?.({ top: scrollRef.current.scrollHeight, behavior: 'smooth' });
  }, [messages, sending]);

  async function submitMessage(rawText: string) {
    const trimmed = rawText.trim();
    if (!trimmed || sending) return;

    setMessages((prev) => [...prev, { id: crypto.randomUUID(), role: 'user', text: trimmed }]);
    setInput('');
    setSending(true);

    try {
      const reply = await chatService.sendMessage({ message: trimmed, conversationId });
      setConversationId(reply.conversationId);
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          role: 'assistant',
          text: reply.reply,
          meta: `${reply.model} · ${formatDateTime(reply.timestamp)}`,
        },
      ]);
      await loadPending();
    } catch (err) {
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          role: 'error',
          text: extractApiErrorMessage(err, 'Unable to reach the AI assistant right now.'),
        },
      ]);
    } finally {
      setSending(false);
    }
  }

  function handleSend(event: FormEvent) {
    event.preventDefault();
    void submitMessage(input);
  }

  return (
    <div className="flex h-[calc(100vh-8rem)] flex-col gap-4">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">AI Financial Assistant</h1>
        <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
          Gemini interprets your request; Java validates and executes every operation.
        </p>
      </div>

      {pendingConfirmations.length > 0 && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-amber-200 bg-amber-50/90 px-4 py-3 text-sm text-amber-900 shadow-xs dark:border-amber-500/30 dark:bg-amber-500/10 dark:text-amber-200"
        >
          <span className="flex items-center gap-2 font-medium">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600 dark:text-amber-400" />
            {pendingConfirmations.length} pending deletion confirmation(s) await explicit action.
          </span>
          <Link to="/expenses" className="text-xs font-semibold text-amber-900 underline underline-offset-2 dark:text-amber-200">
            Review in Expenses →
          </Link>
        </div>
      )}

      <Card className="flex min-h-0 flex-1 flex-col overflow-hidden">
        <CardContent ref={scrollRef} className="flex-1 space-y-5 overflow-y-auto p-6">
          {messages.map((m) => (
            <div
              key={m.id}
              className={`flex items-start gap-3 ${m.role === 'user' ? 'flex-row-reverse' : ''}`}
            >
              <div
                className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full shadow-xs ${
                  m.role === 'user'
                    ? 'bg-gradient-to-br from-indigo-500 to-indigo-700 text-white'
                    : m.role === 'error'
                      ? 'bg-rose-100 text-rose-600 ring-1 ring-rose-200 dark:bg-rose-500/20 dark:text-rose-400 dark:ring-rose-500/30'
                      : 'bg-gradient-to-br from-slate-100 to-indigo-50 text-indigo-600 ring-1 ring-slate-200 dark:from-slate-800 dark:to-indigo-950 dark:text-indigo-400 dark:ring-slate-700'
                }`}
              >
                {m.role === 'user' ? <User className="h-4 w-4" /> : <Bot className="h-4 w-4" />}
              </div>
              <div
                className={`max-w-[82%] rounded-2xl px-4 py-3 text-sm shadow-xs ${
                  m.role === 'user'
                    ? 'rounded-tr-sm bg-gradient-to-br from-indigo-500 to-indigo-600 text-white'
                    : m.role === 'error'
                      ? 'rounded-tl-sm border border-rose-200 bg-rose-50 text-rose-800 dark:border-rose-500/30 dark:bg-rose-500/10 dark:text-rose-200'
                      : 'rounded-tl-sm border border-slate-200/70 bg-slate-50/90 text-slate-900 dark:border-slate-700/80 dark:bg-slate-800/80 dark:text-slate-100'
                }`}
              >
                {m.role === 'assistant' ? (
                  <ChatMarkdown content={m.text} />
                ) : (
                  <p className="whitespace-pre-wrap break-words">{m.text}</p>
                )}
                {m.meta && <p className="mt-2 text-[11px] font-medium text-slate-400 dark:text-slate-400">{m.meta}</p>}
              </div>
            </div>
          ))}

          {messages.length === 1 && !sending && (
            <div className="pl-11">
              <p className="mb-2 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
                <Sparkles className="h-3 w-3" />
                Try asking
              </p>
              <div className="flex flex-wrap gap-2">
                {QUICK_PROMPTS.map((prompt) => (
                  <button
                    key={prompt}
                    type="button"
                    onClick={() => void submitMessage(prompt)}
                    className="cursor-pointer rounded-full border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-700 shadow-xs transition-all hover:border-indigo-300 hover:bg-indigo-50 hover:text-indigo-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:border-indigo-500/50 dark:hover:bg-indigo-500/15 dark:hover:text-indigo-300"
                  >
                    {prompt}
                  </button>
                ))}
              </div>
            </div>
          )}

          {sending && (
            <div className="flex items-center gap-3" role="status" aria-label="Assistant is thinking">
              <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-slate-100 to-indigo-50 text-indigo-600 ring-1 ring-slate-200 dark:from-slate-800 dark:to-indigo-950 dark:text-indigo-400 dark:ring-slate-700">
                <Bot className="h-4 w-4" />
              </div>
              <div className="flex items-center gap-1.5 rounded-2xl rounded-tl-sm border border-slate-200/70 bg-slate-50 px-4 py-3 dark:border-slate-700 dark:bg-slate-800">
                <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-indigo-400 [animation-delay:-0.3s]" />
                <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-indigo-400 [animation-delay:-0.15s]" />
                <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-indigo-400" />
              </div>
            </div>
          )}
        </CardContent>

        <form onSubmit={handleSend} className="flex items-center gap-2.5 border-t border-slate-100 bg-white/90 p-4 dark:border-slate-800 dark:bg-slate-900/90">
          <Input
            placeholder="Ask about your spending, budgets, or record an expense..."
            value={input}
            maxLength={2000}
            disabled={sending}
            onChange={(e) => setInput(e.target.value)}
            className="h-11"
          />
          <Button type="submit" size="lg" disabled={sending || !input.trim()}>
            <Send className="h-4 w-4" />
            Send
          </Button>
        </form>
      </Card>
    </div>
  );
}
