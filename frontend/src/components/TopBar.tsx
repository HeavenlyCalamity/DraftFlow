import { CheckCircle2, Cpu, Moon, Play, Settings2, Sun, UploadCloud } from 'lucide-react';
import { useState } from 'react';
import type { PipelineRunResponse, ProviderStatus } from '../types';
import { getApiBaseUrl, setApiBaseUrl } from '../api/client';

interface TopBarProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  activeRun: PipelineRunResponse | null;
  providerStatus: ProviderStatus | null;
  busyAction: string | null;
  pageTitle: string;
  onRunAgents: () => void;
  onEnqueueRender: () => void;
  onApprove: () => void;
  onApiUrlSaved: () => void;
}

export function TopBar({ theme, onToggleTheme, activeRun, providerStatus, busyAction, pageTitle, onRunAgents, onEnqueueRender, onApprove, onApiUrlSaved }: TopBarProps) {
  const [showSettings, setShowSettings] = useState(false);
  const [apiInput, setApiInput] = useState(getApiBaseUrl());
  const canRunAgents = activeRun != null && ['CREATED', 'FAILED'].includes(activeRun.status);
  const canEnqueue = activeRun != null && ['CREATED', 'SCRIPTING', 'CRITIQUE', 'FAILED'].includes(activeRun.status);
  const canApprove = activeRun?.status === 'AWAITING_APPROVAL';

  return (
    <header className="app-header">
      <div className="min-w-0"><div className="eyebrow">DRAFTFLOW WORKSPACE</div><h1 className="truncate">{pageTitle}</h1></div>
      <div className="flex min-w-0 items-center justify-end gap-2 sm:gap-3">
        {activeRun && <div className="hidden max-w-48 truncate rounded-full border border-[var(--df-border)] bg-[var(--df-panel)] px-3 py-1.5 text-[11px] text-[var(--df-muted)] xl:block">Working on: <span className="text-[var(--df-text)]">{activeRun.topicPrompt}</span></div>}
        <div className="hidden items-center gap-2.5 rounded-full border border-[var(--df-border)] bg-[var(--df-panel)] px-3 py-2 text-[10px] text-[var(--df-muted)] md:flex">
          <StatusDot ok={Boolean(providerStatus?.geminiConfigured)} label="AI"/><StatusDot ok={Boolean(providerStatus?.nvidiaConfigured)} label="Motion"/><StatusDot ok={Boolean(providerStatus?.storageConfigured)} label="Storage"/>
        </div>
        {canRunAgents && <button onClick={onRunAgents} disabled={busyAction !== null} className="header-action"><Play className="h-3.5 w-3.5"/><span className="hidden sm:inline">{busyAction === 'agents' ? 'Starting…' : 'Run agents'}</span></button>}
        {canEnqueue && <button onClick={onEnqueueRender} disabled={busyAction !== null} className="header-action header-action-primary"><Cpu className="h-3.5 w-3.5"/><span className="hidden sm:inline">{busyAction === 'enqueue' ? 'Queueing…' : 'Render'}</span></button>}
        {canApprove && <button onClick={onApprove} disabled={busyAction !== null} className="header-action header-action-primary"><CheckCircle2 className="h-3.5 w-3.5"/><span>Approve</span></button>}
        <button onClick={() => setShowSettings((shown) => !shown)} aria-label="Backend settings" className="icon-button"><Settings2 className="h-4 w-4"/></button>
        <button onClick={onToggleTheme} aria-label="Toggle color theme" className="icon-button">{theme === 'dark' ? <Sun className="h-4 w-4"/> : <Moon className="h-4 w-4"/>}</button>
      </div>
      {showSettings && <div className="settings-popover"><div className="flex items-center gap-2 text-xs font-semibold"><UploadCloud className="h-4 w-4 text-[var(--df-accent)]"/>Backend connection</div><p className="mt-1.5 text-[11px] leading-relaxed text-[var(--df-muted)]">Connect the API that runs your research and render jobs.</p><input type="url" value={apiInput} onChange={(event) => setApiInput(event.target.value)} placeholder="https://your-backend.onrender.com" className="settings-input"/><button onClick={() => { setApiBaseUrl(apiInput); setShowSettings(false); onApiUrlSaved(); }} className="primary-button mt-3 w-full justify-center">Save connection</button></div>}
    </header>
  );
}

function StatusDot({ ok, label }: { ok: boolean; label: string }) { return <span className="inline-flex items-center gap-1.5"><i className={`h-1.5 w-1.5 rounded-full ${ok ? 'bg-emerald-400' : 'bg-[var(--df-muted)]'}`}/>{label}</span>; }
