import { useCallback, useEffect, useRef, useState } from 'react';
import { api, subscribePipelineSse } from './api/client';
import { ConsoleOutputPane } from './components/ConsoleOutputPane';
import { LeftPane } from './components/LeftPane';
import { RunsDrawer } from './components/RunsDrawer';
import { StoryboardEditorPane } from './components/StoryboardEditorPane';
import { TopBar } from './components/TopBar';
import type { PipelineRunResponse, ProviderStatus, VideoStoryboard } from './types';

const ACTIVE_STATES = new Set([
  'CREATED',
  'RESEARCHING',
  'SCRIPTING',
  'CRITIQUE',
  'AWAITING_MEDIA',
  'RENDERING',
]);

export function App() {
  const [theme, setTheme] = useState<'dark' | 'light'>(() => {
    const saved = localStorage.getItem('draftflow.theme');
    return saved === 'light' ? 'light' : 'dark';
  });

  const [runs, setRuns] = useState<PipelineRunResponse[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [creatingNew, setCreatingNew] = useState<boolean>(true);
  const [drawerOpen, setDrawerOpen] = useState<boolean>(false);
  const [providerStatus, setProviderStatus] = useState<ProviderStatus | null>(null);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [bannerError, setBannerError] = useState<string | null>(null);

  // Resizable LeetCode-style pane ratios
  const [leftPct, setLeftPct] = useState<number>(44);
  const [topPct, setTopPct] = useState<number>(58);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const rightColRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', theme === 'dark');
    localStorage.setItem('draftflow.theme', theme);
  }, [theme]);

  const loadWorkspace = useCallback(async () => {
    setBannerError(null);
    try {
      const [status, list] = await Promise.all([api.getProviderStatus(), api.listPipelines()]);
      setProviderStatus(status);
      setRuns(list);
      if (list.length > 0 && !activeId && !creatingNew) {
        setActiveId(list[0].id);
      }
    } catch (err) {
      setBannerError(
        err instanceof Error
          ? `Backend unreachable (${err.message}). If using Render free tier, wait ~30s for cold wake-up.`
          : 'Backend unreachable',
      );
    }
  }, [activeId, creatingNew]);

  useEffect(() => {
    loadWorkspace();
  }, [loadWorkspace]);

  const activeRun = runs.find((r) => r.id === activeId) ?? null;

  // Subscribe to SSE + fallback polling when active run is processing
  useEffect(() => {
    if (!activeRun || !ACTIVE_STATES.has(activeRun.status)) return;

    const upsertRun = (updated: PipelineRunResponse) => {
      setRuns((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
    };

    const unsub = subscribePipelineSse(activeRun.id, upsertRun);
    const interval = window.setInterval(async () => {
      try {
        const fresh = await api.getPipeline(activeRun.id);
        upsertRun(fresh);
      } catch {
        // ignore transient poll failures
      }
    }, 4500);

    return () => {
      unsub();
      window.clearInterval(interval);
    };
  }, [activeRun?.id, activeRun?.status]);

  function startHorizontalDrag(e: React.PointerEvent) {
    e.preventDefault();
    const onMove = (ev: PointerEvent) => {
      if (!containerRef.current) return;
      const rect = containerRef.current.getBoundingClientRect();
      const pct = ((ev.clientX - rect.left) / rect.width) * 100;
      setLeftPct(Math.min(68, Math.max(26, pct)));
    };
    const onUp = () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
  }

  function startVerticalDrag(e: React.PointerEvent) {
    e.preventDefault();
    const onMove = (ev: PointerEvent) => {
      if (!rightColRef.current) return;
      const rect = rightColRef.current.getBoundingClientRect();
      const pct = ((ev.clientY - rect.top) / rect.height) * 100;
      setTopPct(Math.min(78, Math.max(28, pct)));
    };
    const onUp = () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
  }

  async function refreshActive(id: string) {
    const fresh = await api.getPipeline(id);
    setRuns((prev) => {
      const exists = prev.some((r) => r.id === fresh.id);
      return exists ? prev.map((r) => (r.id === fresh.id ? fresh : r)) : [fresh, ...prev];
    });
  }

  async function handleRunAgents() {
    if (!activeRun) return;
    setBusyAction('agents');
    try {
      await api.runEditorial(activeRun.id, true);
      await refreshActive(activeRun.id);
    } finally {
      setBusyAction(null);
    }
  }

  async function handleEnqueueRender() {
    if (!activeRun) return;
    setBusyAction('enqueue');
    try {
      await api.enqueueRender(activeRun.id);
      await refreshActive(activeRun.id);
    } finally {
      setBusyAction(null);
    }
  }

  async function handleApprove() {
    if (!activeRun) return;
    setBusyAction('approve');
    try {
      const updated = await api.approvePipeline(activeRun.id);
      setRuns((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
    } finally {
      setBusyAction(null);
    }
  }

  return (
    <div className="h-screen w-screen flex flex-col overflow-hidden bg-[var(--df-bg)] text-[var(--df-text)]">
      <TopBar
        theme={theme}
        onToggleTheme={() => setTheme((t) => (t === 'dark' ? 'light' : 'dark'))}
        runsCount={runs.length}
        activeRun={activeRun}
        providerStatus={providerStatus}
        busyAction={busyAction}
        onToggleDrawer={() => setDrawerOpen((d) => !d)}
        onNewRun={() => setCreatingNew(true)}
        onRunAgents={handleRunAgents}
        onEnqueueRender={handleEnqueueRender}
        onApprove={handleApprove}
        onApiUrlSaved={loadWorkspace}
      />

      {bannerError && (
        <div className="px-4 py-1.5 text-xs bg-[#ffa116]/15 text-[#ffa116] border-b border-[var(--df-border)] flex items-center justify-between">
          <span>{bannerError}</span>
          <button onClick={loadWorkspace} className="underline font-semibold cursor-pointer">
            Retry
          </button>
        </div>
      )}

      {/* Main LeetCode-style Resizable Split Workspace */}
      <main
        ref={containerRef}
        className="flex-1 min-h-0 p-2 flex flex-col lg:flex-row gap-2 lg:gap-0 overflow-y-auto lg:overflow-hidden"
      >
        <div
          className="min-h-[380px] lg:min-h-0 lg:h-full shrink-0 w-full lg:w-[var(--left-pct)]"
          style={{ '--left-pct': `${leftPct}%` } as React.CSSProperties}
        >
          <LeftPane
            activeRun={activeRun}
            creatingNew={creatingNew}
            onCreatedRun={(created) => {
              setRuns((prev) => [created, ...prev]);
              setActiveId(created.id);
              setCreatingNew(false);
            }}
          />
        </div>

        {/* Horizontal Drag Gutter */}
        <div
          onPointerDown={startHorizontalDrag}
          className="hidden lg:flex w-2 shrink-0 items-center justify-center cursor-col-resize group"
          title="Drag to resize panels"
        >
          <div className="w-0.5 h-10 rounded-full bg-[var(--df-border)] group-hover:bg-[var(--df-accent)] transition" />
        </div>

        {/* Right Stack: Top Editor + Bottom Console */}
        <div ref={rightColRef} className="flex-1 min-w-0 flex flex-col gap-2 lg:gap-0 lg:h-full">
          <div
            className="min-h-[320px] lg:min-h-0 shrink-0 h-auto lg:h-[var(--top-pct)]"
            style={{ '--top-pct': `${topPct}%` } as React.CSSProperties}
          >
            <StoryboardEditorPane
              activeRun={activeRun}
              onSaveStoryboard={async (storyboard: VideoStoryboard) => {
                if (!activeRun) return;
                const updated = await api.updateStoryboard(activeRun.id, storyboard);
                setRuns((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
              }}
            />
          </div>

          {/* Vertical Drag Gutter */}
          <div
            onPointerDown={startVerticalDrag}
            className="hidden lg:flex h-2 shrink-0 items-center justify-center cursor-row-resize group"
            title="Drag to resize console"
          >
            <div className="h-0.5 w-10 rounded-full bg-[var(--df-border)] group-hover:bg-[var(--df-accent)] transition" />
          </div>

          <div className="flex-1 min-h-[240px] lg:min-h-0">
            <ConsoleOutputPane
              activeRun={activeRun}
              onApproved={handleApprove}
            />
          </div>
        </div>
      </main>

      <RunsDrawer
        open={drawerOpen}
        runs={runs}
        activeId={activeId}
        onSelect={(id) => {
          setActiveId(id);
          setCreatingNew(false);
        }}
        onClose={() => setDrawerOpen(false)}
      />
    </div>
  );
}

export default App;
