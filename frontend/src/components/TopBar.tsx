import {
  CheckCircle2,
  Cpu,
  ListFilter,
  Moon,
  Play,
  Plus,
  Settings2,
  Sun,
  UploadCloud,
} from 'lucide-react';
import { useState } from 'react';
import type { PipelineRunResponse, ProviderStatus } from '../types';
import { getApiBaseUrl, setApiBaseUrl } from '../api/client';

interface TopBarProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  runsCount: number;
  activeRun: PipelineRunResponse | null;
  providerStatus: ProviderStatus | null;
  busyAction: string | null;
  onToggleDrawer: () => void;
  onNewRun: () => void;
  onRunAgents: () => void;
  onEnqueueRender: () => void;
  onApprove: () => void;
  onApiUrlSaved: () => void;
}

export function TopBar({
  theme,
  onToggleTheme,
  runsCount,
  activeRun,
  providerStatus,
  busyAction,
  onToggleDrawer,
  onNewRun,
  onRunAgents,
  onEnqueueRender,
  onApprove,
  onApiUrlSaved,
}: TopBarProps) {
  const [showSettings, setShowSettings] = useState(false);
  const [apiInput, setApiInput] = useState(getApiBaseUrl());

  const canRunAgents =
    activeRun != null && (activeRun.status === 'CREATED' || activeRun.status === 'FAILED');
  const canEnqueue =
    activeRun != null &&
    ['CREATED', 'SCRIPTING', 'CRITIQUE', 'FAILED'].includes(activeRun.status);
  const canApprove = activeRun != null && activeRun.status === 'AWAITING_APPROVAL';

  return (
    <header className="relative h-12 shrink-0 border-b border-[var(--df-border)] bg-[var(--df-panel)] px-3 flex items-center justify-between gap-2 select-none">
      {/* Left: Brand & Problem-list style Runs Switcher */}
      <div className="flex items-center gap-2 min-w-0">
        <div className="flex items-center gap-2 pr-2 border-r border-[var(--df-border)]">
          <div className="w-6 h-6 rounded-md bg-[var(--df-accent)] text-black font-bold text-xs flex items-center justify-center">
            DF
          </div>
          <span className="font-semibold text-sm tracking-tight hidden sm:inline">DraftFlow</span>
        </div>

        <button
          onClick={onToggleDrawer}
          className="h-8 px-2.5 rounded-md text-xs font-medium bg-[var(--df-panel-elevated)] hover:brightness-110 border border-[var(--df-border)] flex items-center gap-1.5 cursor-pointer"
        >
          <ListFilter className="w-3.5 h-3.5 text-[var(--df-accent)]" />
          <span>Pipelines ({runsCount})</span>
        </button>

        <button
          onClick={onNewRun}
          className="h-8 px-2.5 rounded-md text-xs font-medium bg-[var(--df-accent-soft)] text-[var(--df-accent)] hover:brightness-110 flex items-center gap-1 cursor-pointer"
        >
          <Plus className="w-3.5 h-3.5" />
          <span className="hidden md:inline">New Pipeline</span>
        </button>
      </div>

      {/* Center: LeetCode-style Run / Enqueue / Approve Pill Controls */}
      <div className="flex items-center gap-1 bg-[var(--df-panel-elevated)] p-1 rounded-lg border border-[var(--df-border)]">
        <button
          onClick={onRunAgents}
          disabled={!canRunAgents || busyAction !== null}
          title="Run Research -> Scriptwriter <-> Critic agents"
          className="h-7 px-3 rounded-md text-xs font-medium flex items-center gap-1.5 transition disabled:opacity-40 cursor-pointer disabled:cursor-not-allowed bg-[var(--df-panel)] hover:brightness-110 border border-[var(--df-border)]"
        >
          <Play className="w-3.5 h-3.5 text-[var(--df-accent)]" />
          <span>{busyAction === 'agents' ? 'Running...' : 'Run Agents'}</span>
        </button>

        <button
          onClick={onEnqueueRender}
          disabled={!canEnqueue || busyAction !== null}
          title="Queue video render job for Kaggle GPU worker"
          className="h-7 px-3 rounded-md text-xs font-medium flex items-center gap-1.5 transition disabled:opacity-40 cursor-pointer disabled:cursor-not-allowed bg-[var(--df-success)] text-white hover:brightness-110"
        >
          <Cpu className="w-3.5 h-3.5" />
          <span>{busyAction === 'enqueue' ? 'Queuing...' : 'Render GPU'}</span>
        </button>

        {canApprove && (
          <button
            onClick={onApprove}
            disabled={busyAction !== null}
            className="h-7 px-3 rounded-md text-xs font-medium flex items-center gap-1.5 bg-[var(--df-accent)] text-black hover:brightness-110 cursor-pointer"
          >
            <CheckCircle2 className="w-3.5 h-3.5" />
            <span>Approve</span>
          </button>
        )}
      </div>

      {/* Right: Provider Health + Backend URL + Light/Dark Toggle */}
      <div className="flex items-center gap-2">
        <div className="hidden lg:flex items-center gap-2 text-[11px] text-[var(--df-muted)] pr-2 border-r border-[var(--df-border)]">
          <StatusDot ok={Boolean(providerStatus?.geminiConfigured)} label="Gemini" />
          <StatusDot ok={Boolean(providerStatus?.nvidiaConfigured)} label="NVIDIA" />
          <StatusDot ok={Boolean(providerStatus?.pgvectorRagActive)} label="RAG" />
          <StatusDot ok={Boolean(providerStatus?.storageConfigured)} label="S3" />
        </div>

        <button
          onClick={() => setShowSettings((s) => !s)}
          title="Backend API Settings"
          className="h-8 w-8 rounded-md flex items-center justify-center bg-[var(--df-panel-elevated)] border border-[var(--df-border)] hover:brightness-110 cursor-pointer"
        >
          <Settings2 className="w-4 h-4" />
        </button>

        <button
          onClick={onToggleTheme}
          title={`Switch to ${theme === 'dark' ? 'light' : 'dark'} mode`}
          className="h-8 px-2.5 rounded-md flex items-center gap-1.5 text-xs font-medium bg-[var(--df-panel-elevated)] border border-[var(--df-border)] hover:brightness-110 cursor-pointer"
        >
          {theme === 'dark' ? (
            <>
              <Sun className="w-3.5 h-3.5 text-[var(--df-accent)]" />
              <span className="hidden sm:inline">Light</span>
            </>
          ) : (
            <>
              <Moon className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Dark</span>
            </>
          )}
        </button>
      </div>

      {showSettings && (
        <div className="absolute right-3 top-14 z-50 w-80 rounded-lg border border-[var(--df-border)] bg-[var(--df-panel)] p-3 shadow-xl">
          <div className="flex items-center gap-1.5 text-xs font-semibold mb-2">
            <UploadCloud className="w-3.5 h-3.5 text-[var(--df-accent)]" />
            <span>Render Backend URL</span>
          </div>
          <input
            type="url"
            value={apiInput}
            onChange={(e) => setApiInput(e.target.value)}
            placeholder="https://draftflow-backend.onrender.com"
            className="w-full h-8 px-2.5 rounded-md text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)] focus:outline-none focus:border-[var(--df-accent)]"
          />
          <div className="mt-2 flex justify-end gap-2">
            <button
              onClick={() => setShowSettings(false)}
              className="h-7 px-2.5 text-xs rounded border border-[var(--df-border)] cursor-pointer"
            >
              Cancel
            </button>
            <button
              onClick={() => {
                setApiBaseUrl(apiInput);
                setShowSettings(false);
                onApiUrlSaved();
              }}
              className="h-7 px-3 text-xs font-medium rounded bg-[var(--df-accent)] text-black cursor-pointer"
            >
              Connect
            </button>
          </div>
        </div>
      )}
    </header>
  );
}

function StatusDot({ ok, label }: { ok: boolean; label: string }) {
  return (
    <span className="inline-flex items-center gap-1" title={`${label}: ${ok ? 'Connected' : 'Not configured'}`}>
      <span
        className="w-2 h-2 rounded-full"
        style={{ backgroundColor: ok ? 'var(--df-success)' : 'var(--df-muted)' }}
      />
      <span>{label}</span>
    </span>
  );
}
