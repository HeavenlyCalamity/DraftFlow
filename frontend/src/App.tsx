import { useCallback, useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import {
  Activity, ArrowDownRight, ArrowUpRight, Clapperboard, Clock3, Film, FolderOpen,
  LayoutDashboard, Palette, Plus, Search, Sparkles, WandSparkles,
} from 'lucide-react';
import { api, subscribePipelineSse } from './api/client';
import { ConsoleOutputPane } from './components/ConsoleOutputPane';
import { LeftPane } from './components/LeftPane';
import { StoryboardEditorPane } from './components/StoryboardEditorPane';
import { TopBar } from './components/TopBar';
import type { PipelineRunResponse, ProviderStatus, VideoStoryboard } from './types';

type PageKey = 'dashboard' | 'create' | 'studio' | 'renders' | 'channel' | 'library';
const PAGE_PATHS: Record<PageKey, string> = {
  dashboard: '/', create: '/create', studio: '/studio', renders: '/renders', channel: '/channel', library: '/library',
};
const PAGE_TITLES: Record<PageKey, string> = {
  dashboard: 'Dashboard', create: 'Create a video', studio: 'Creative studio',
  renders: 'Renders & exports', channel: 'Channel profile', library: 'Your library',
};
const NAV_ITEMS: { id: PageKey; label: string; icon: typeof LayoutDashboard }[] = [
  { id: 'dashboard', label: 'Overview', icon: LayoutDashboard },
  { id: 'create', label: 'New video', icon: Plus },
  { id: 'studio', label: 'Studio', icon: WandSparkles },
  { id: 'renders', label: 'Renders', icon: Clapperboard },
  { id: 'library', label: 'Library', icon: FolderOpen },
  { id: 'channel', label: 'Channel profile', icon: Palette },
];
const ACTIVE_STATES = new Set(['CREATED', 'RESEARCHING', 'SCRIPTING', 'CRITIQUE', 'AWAITING_MEDIA', 'RENDERING']);

function pageFromPath(path: string): PageKey {
  return (Object.entries(PAGE_PATHS).find(([, route]) => route === path)?.[0] as PageKey | undefined) ?? 'dashboard';
}

export function App() {
  const [theme, setTheme] = useState<'dark' | 'light'>(() => localStorage.getItem('draftflow.theme') === 'light' ? 'light' : 'dark');
  const [page, setPage] = useState<PageKey>(() => pageFromPath(window.location.pathname));
  const [runs, setRuns] = useState<PipelineRunResponse[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [providerStatus, setProviderStatus] = useState<ProviderStatus | null>(null);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [bannerError, setBannerError] = useState<string | null>(null);

  const navigate = useCallback((next: PageKey) => {
    window.history.pushState({}, '', PAGE_PATHS[next]);
    setPage(next);
  }, []);

  useEffect(() => {
    const onPopState = () => setPage(pageFromPath(window.location.pathname));
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', theme === 'dark');
    document.documentElement.classList.toggle('light', theme === 'light');
    localStorage.setItem('draftflow.theme', theme);
  }, [theme]);

  const loadWorkspace = useCallback(async () => {
    setBannerError(null);
    try {
      const [status, list] = await Promise.all([api.getProviderStatus(), api.listPipelines()]);
      setProviderStatus(status);
      setRuns(list);
      setActiveId((current) => current ?? list[0]?.id ?? null);
    } catch (err) {
      setBannerError(err instanceof Error ? `Backend connection: ${err.message}` : 'Backend unreachable');
    }
  }, []);

  useEffect(() => { void loadWorkspace(); }, [loadWorkspace]);
  const activeRun = runs.find((run) => run.id === activeId) ?? null;

  useEffect(() => {
    if (!activeRun || !ACTIVE_STATES.has(activeRun.status)) return;
    const upsert = (updated: PipelineRunResponse) => setRuns((prev) => prev.map((run) => run.id === updated.id ? updated : run));
    const unsubscribe = subscribePipelineSse(activeRun.id, upsert);
    const interval = window.setInterval(async () => {
      try { upsert(await api.getPipeline(activeRun.id)); } catch { /* retry on next interval */ }
    }, 4500);
    return () => { unsubscribe(); window.clearInterval(interval); };
  }, [activeRun?.id, activeRun?.status]);

  async function refreshActive(id: string) {
    const fresh = await api.getPipeline(id);
    setRuns((prev) => prev.some((run) => run.id === fresh.id)
      ? prev.map((run) => run.id === fresh.id ? fresh : run)
      : [fresh, ...prev]);
  }

  async function handleRunAgents() {
    if (!activeRun) return;
    setBusyAction('agents');
    try { await api.runEditorial(activeRun.id, true); await refreshActive(activeRun.id); }
    catch (err) { setBannerError(err instanceof Error ? err.message : 'Could not start the agents'); }
    finally { setBusyAction(null); }
  }

  async function handleEnqueueRender() {
    if (!activeRun) return;
    setBusyAction('enqueue');
    try { await api.enqueueRender(activeRun.id); await refreshActive(activeRun.id); }
    catch (err) { setBannerError(err instanceof Error ? err.message : 'Could not queue the render'); }
    finally { setBusyAction(null); }
  }

  async function handleApprove() {
    if (!activeRun) return;
    setBusyAction('approve');
    try {
      const updated = await api.approvePipeline(activeRun.id);
      setRuns((prev) => prev.map((run) => run.id === updated.id ? updated : run));
    } catch (err) { setBannerError(err instanceof Error ? err.message : 'Could not approve this video'); }
    finally { setBusyAction(null); }
  }

  const activeCount = runs.filter((run) => ACTIVE_STATES.has(run.status)).length;
  const readyCount = runs.filter((run) => ['AWAITING_APPROVAL', 'READY_TO_PUBLISH', 'PUBLISHED'].includes(run.status)).length;

  return (
    <div className="min-h-screen bg-[var(--df-bg)] text-[var(--df-text)]">
      <div className="flex min-h-screen">
        <aside className="hidden lg:flex w-[246px] shrink-0 flex-col border-r border-[var(--df-border)] bg-[var(--df-sidebar)] px-4 py-5">
          <button onClick={() => navigate('dashboard')} className="mb-9 flex items-center gap-3 px-2 text-left">
            <span className="brand-mark">D</span>
            <span><span className="block text-sm font-bold tracking-wide">DRAFTFLOW</span><span className="block text-[10px] uppercase tracking-[.2em] text-[var(--df-muted)]">Personal video studio</span></span>
          </button>
          <div className="px-3 pb-2 text-[10px] font-bold uppercase tracking-[.2em] text-[var(--df-muted)]">Workspace</div>
          <nav className="space-y-1">
            {NAV_ITEMS.map(({ id, label, icon: Icon }) => (
              <button key={id} onClick={() => navigate(id)} className={`nav-item ${page === id ? 'nav-item-active' : ''}`}>
                <Icon className="h-4 w-4" strokeWidth={1.8} /><span>{label}</span>
                {id === 'renders' && activeCount > 0 && <span className="nav-count">{activeCount}</span>}
              </button>
            ))}
          </nav>
          <div className="mt-auto rounded-2xl border border-[var(--df-border)] bg-[var(--df-panel)] p-3.5">
            <div className="flex items-center gap-2 text-xs font-semibold"><span className={`status-pulse ${providerStatus?.anyAiProviderReady ? 'status-pulse-on' : ''}`} />AI services</div>
            <div className="mt-2 text-[11px] leading-relaxed text-[var(--df-muted)]">{providerStatus?.anyAiProviderReady ? 'Connected and ready for your next story.' : 'Connect the backend and providers to start rendering.'}</div>
          </div>
          <div className="px-2 pt-4 text-[10px] text-[var(--df-muted)]">DRAFTFLOW · PERSONAL WORKSPACE</div>
        </aside>

        <div className="flex min-w-0 flex-1 flex-col">
          <TopBar
            theme={theme} onToggleTheme={() => setTheme((value) => value === 'dark' ? 'light' : 'dark')}
            activeRun={activeRun} providerStatus={providerStatus} busyAction={busyAction} pageTitle={PAGE_TITLES[page]}
            onRunAgents={() => void handleRunAgents()} onEnqueueRender={() => void handleEnqueueRender()}
            onApprove={() => void handleApprove()} onApiUrlSaved={() => void loadWorkspace()}
          />
          <nav className="mobile-nav lg:hidden">
            {NAV_ITEMS.map(({ id, label, icon: Icon }) => <button key={id} onClick={() => navigate(id)} className={page === id ? 'mobile-nav-active' : ''}><Icon className="h-4 w-4"/><span>{label}</span></button>)}
          </nav>

          {bannerError && <div className="mx-5 mt-4 flex items-center justify-between rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-xs text-rose-300"><span>{bannerError}</span><button onClick={() => void loadWorkspace()} className="font-semibold underline">Reconnect</button></div>}
          <main key={page} className="page-enter mx-auto w-full max-w-[1500px] flex-1 px-4 py-6 sm:px-7 sm:py-8">
            {page === 'dashboard' && <Dashboard runs={runs} activeCount={activeCount} readyCount={readyCount} onNavigate={navigate} onSelect={(id) => { setActiveId(id); navigate('studio'); }} />}
            {page === 'create' && <PageFrame eyebrow="START A NEW PROJECT" title="What are we making today?" subtitle="Give your story a direction. DraftFlow will research it, shape the script, animate each scene, and render a finished short."><div className="page-create"><LeftPane key="create" activeRun={null} creatingNew onCreatedRun={(created) => { setRuns((prev) => [created, ...prev]); setActiveId(created.id); navigate('studio'); }} visibleTabs={['brief']} /></div></PageFrame>}
            {page === 'studio' && <PageFrame eyebrow="SCRIPT & DIRECTION" title={activeRun?.topicPrompt || 'Creative studio'} subtitle="Shape the story one scene at a time. Give every shot a clear subject, action, and camera move.">{activeRun ? <div className="studio-layout"><div className="studio-editor"><StoryboardEditorPane activeRun={activeRun} onSaveStoryboard={async (storyboard: VideoStoryboard) => { const updated = await api.updateStoryboard(activeRun.id, storyboard); setRuns((prev) => prev.map((run) => run.id === updated.id ? updated : run)); }} /></div><aside className="studio-aside"><div className="studio-side-card"><div className="eyebrow">PROJECT STATUS</div><div className="mt-3 text-lg font-semibold">{activeRun.status.replaceAll('_', ' ')}</div><p className="mt-2 text-xs leading-relaxed text-[var(--df-muted)]">{activeRun.criticFeedback || 'Your script and motion directions stay editable here before the next render.'}</p></div><div className="studio-side-card"><div className="eyebrow">DIRECTOR’S NOTE</div><p className="mt-3 text-sm leading-relaxed">Animation prompts describe what moves in the scene. Camera cues control the framing and movement of the shot.</p><button onClick={() => navigate('renders')} className="secondary-button mt-4"><Film className="h-4 w-4"/>Open rendered video</button></div></aside></div> : <EmptyState title="Pick a project to open the studio" description="Choose a video from your library or start a new one to edit its storyboard." action="Browse your library" onClick={() => navigate('library')} />}</PageFrame>}
            {page === 'renders' && <PageFrame eyebrow="PLAYBACK & EXPORT" title="Renders & exports" subtitle="Watch the full video, jump between scenes, approve it, and prepare platform copy.">{activeRun ? <div className="render-workspace"><ConsoleOutputPane activeRun={activeRun} onApproved={() => void handleApprove()} /></div> : <EmptyState title="No active video yet" description="Create a video first. Your render and export controls will show here." action="Create a video" onClick={() => navigate('create')} />}</PageFrame>}
            {page === 'channel' && <PageFrame eyebrow="YOUR CREATIVE DNA" title="Build a recognizable channel" subtitle="Keep the look, characters, pacing, and voice consistent from one video to the next."><div className="page-channel"><LeftPane key="channel" activeRun={null} creatingNew visibleTabs={['rag']} initialTab="rag" onCreatedRun={(created) => { setRuns((prev) => [created, ...prev]); setActiveId(created.id); }} /></div></PageFrame>}
            {page === 'library' && <LibraryPage runs={runs} onOpen={(run) => { setActiveId(run.id); navigate(run.previewVideoUrl ? 'renders' : 'studio'); }} onCreate={() => navigate('create')} />}
          </main>
        </div>
      </div>
    </div>
  );
}

function PageFrame({ eyebrow, title, subtitle, children }: { eyebrow: string; title: string; subtitle: string; children: ReactNode }) {
  return <div className="mx-auto max-w-[1250px] space-y-6"><div className="page-heading"><div className="eyebrow">{eyebrow}</div><h1>{title}</h1><p>{subtitle}</p></div>{children}</div>;
}

function Dashboard({ runs, activeCount, readyCount, onNavigate, onSelect }: { runs: PipelineRunResponse[]; activeCount: number; readyCount: number; onNavigate: (page: PageKey) => void; onSelect: (id: string) => void }) {
  const recent = runs.slice(0, 4);
  return <div className="mx-auto max-w-[1250px] space-y-8">
    <section className="dashboard-hero"><div className="hero-orb hero-orb-one"/><div className="hero-orb hero-orb-two"/><div className="relative z-10 max-w-2xl"><div className="eyebrow text-white/60">YOUR PERSONAL VIDEO STUDIO</div><h1>Make stories that<br/><span>move people.</span></h1><p>From one idea to a finished, animated short. Your research, script, scene direction, and render all live in one creative workspace.</p><div className="mt-7 flex flex-wrap gap-3"><button onClick={() => onNavigate('create')} className="hero-button"><Plus className="h-4 w-4"/>Create a video</button><button onClick={() => onNavigate('channel')} className="hero-link"><Palette className="h-4 w-4"/>Set your channel style</button></div></div><div className="hero-art" aria-hidden="true"><div className="hero-frame hero-frame-back"><span/><span/><span/></div><div className="hero-frame hero-frame-front"><div className="hero-play"><Film className="h-6 w-6"/></div><div className="hero-frame-lines"/></div><div className="hero-spark"><Sparkles className="h-5 w-5"/></div></div></section>
    <section className="stats-grid"><StatCard label="Total projects" value={runs.length} icon={<FolderOpen/>} tone="amber"/><StatCard label="In production" value={activeCount} icon={<Activity/>} tone="blue"/><StatCard label="Ready to watch" value={readyCount} icon={<Clapperboard/>} tone="green"/><StatCard label="Average critique" value={runs.filter((run) => run.criticScore != null).length ? `${Math.round(runs.reduce((sum, run) => sum + (run.criticScore ?? 0), 0) / runs.filter((run) => run.criticScore != null).length)}%` : '—'} icon={<Sparkles/>} tone="violet"/></section>
    <section className="space-y-4"><div className="section-heading"><div><div className="eyebrow">IN THE WORKSHOP</div><h2>Pick up where you left off</h2></div><button onClick={() => onNavigate('library')} className="text-link">View all projects <ArrowUpRight className="h-4 w-4"/></button></div>{recent.length ? <div className="recent-grid">{recent.map((run, index) => <button key={run.id} onClick={() => onSelect(run.id)} className="recent-card"><div className="recent-cover">{run.previewThumbnailUrl ? <img src={run.previewThumbnailUrl} alt=""/> : <div className={`cover-gradient cover-gradient-${index % 4}`}><Film className="h-7 w-7"/></div>}<span className="status-chip">{run.status.replaceAll('_', ' ')}</span></div><div className="p-4"><div className="line-clamp-2 min-h-10 text-sm font-semibold">{run.topicPrompt}</div><div className="mt-3 flex items-center justify-between text-[11px] text-[var(--df-muted)]"><span>{run.niche}</span><span className="inline-flex items-center gap-1"><Clock3 className="h-3 w-3"/>{new Date(run.updatedAt).toLocaleDateString()}</span></div></div></button>)}</div> : <div className="empty-panel"><div className="empty-icon"><Clapperboard className="h-6 w-6"/></div><h3>Your first video is waiting</h3><p>Start with an idea. DraftFlow will turn it into a researched, scripted, animated video.</p><button onClick={() => onNavigate('create')} className="primary-button mt-4"><Plus className="h-4 w-4"/>Start a project</button></div>}</section>
    <section className="workflow-strip"><div><div className="eyebrow">A CLEAR CREATIVE FLOW</div><h2>Idea in. Animated story out.</h2></div><div className="workflow-steps"><WorkflowStep number="01" title="Research" detail="Ground the story in facts"/><ArrowDownRight className="workflow-arrow"/><WorkflowStep number="02" title="Direct" detail="Write scenes and motion"/><ArrowDownRight className="workflow-arrow"/><WorkflowStep number="03" title="Animate" detail="Render a moving video"/></div></section>
  </div>;
}

function LibraryPage({ runs, onOpen, onCreate }: { runs: PipelineRunResponse[]; onOpen: (run: PipelineRunResponse) => void; onCreate: () => void }) {
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState('ALL');
  const filtered = runs.filter((run) => {
    const matchesQuery = `${run.topicPrompt} ${run.niche}`.toLowerCase().includes(query.trim().toLowerCase());
    return matchesQuery && (status === 'ALL' || run.status === status);
  });
  return <PageFrame eyebrow="ALL PROJECTS" title="Your video library" subtitle={`${runs.length} ${runs.length === 1 ? 'project' : 'projects'} in your workspace.`}>
    <div className="library-tools"><label className="library-search"><Search className="h-4 w-4"/><input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search by idea or niche"/></label><select value={status} onChange={(event) => setStatus(event.target.value)} className="library-filter"><option value="ALL">All statuses</option><option value="CREATED">Created</option><option value="RESEARCHING">Researching</option><option value="SCRIPTING">Scripting</option><option value="RENDERING">Rendering</option><option value="AWAITING_APPROVAL">Needs review</option><option value="READY_TO_PUBLISH">Ready</option><option value="FAILED">Failed</option></select><button onClick={onCreate} className="primary-button"><Plus className="h-4 w-4"/>New video</button></div>
    {filtered.length > 0 ? <div className="library-grid">{filtered.map((run) => <button key={run.id} onClick={() => onOpen(run)} className="library-card"><div className="library-thumb">{run.previewThumbnailUrl ? <img src={run.previewThumbnailUrl} alt=""/> : <div className="library-thumb-placeholder"><Film className="h-8 w-8"/></div>}<span className="status-chip">{run.status.replaceAll('_', ' ')}</span></div><div className="p-4"><div className="line-clamp-2 text-sm font-semibold">{run.topicPrompt}</div><div className="mt-3 flex items-center justify-between text-[11px] text-[var(--df-muted)]"><span>{run.niche}</span><span>{new Date(run.updatedAt).toLocaleDateString()}</span></div></div></button>)}</div> : <EmptyState title={runs.length ? 'No matching projects' : 'Your next video starts here'} description={runs.length ? 'Try a different search term or status filter.' : 'Projects you create will appear in this library.'} action="Create a video" onClick={onCreate} />}
  </PageFrame>;
}

function StatCard({ label, value, icon, tone }: { label: string; value: string | number; icon: ReactNode; tone: string }) { return <div className="stat-card"><div className={`stat-icon stat-${tone}`}>{icon}</div><div><div className="stat-value">{value}</div><div className="stat-label">{label}</div></div></div>; }
function WorkflowStep({ number, title, detail }: { number: string; title: string; detail: string }) { return <div className="workflow-step"><span>{number}</span><div><strong>{title}</strong><small>{detail}</small></div></div>; }
function EmptyState({ title, description, action, onClick }: { title: string; description: string; action: string; onClick: () => void }) { return <div className="empty-panel"><div className="empty-icon"><Film className="h-6 w-6"/></div><h3>{title}</h3><p>{description}</p><button onClick={onClick} className="primary-button mt-4">{action}</button></div>; }

export default App;
