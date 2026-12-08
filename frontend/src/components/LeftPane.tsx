import { BookOpen, Database, ExternalLink, FileText, History, Search, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { api } from '../api/client';
import type { AspectRatio, KnowledgeMatch, PipelineRunResponse, TopicBrief } from '../types';
import { statusColor } from './RunsDrawer';

interface LeftPaneProps {
  activeRun: PipelineRunResponse | null;
  creatingNew: boolean;
  onCreatedRun: (run: PipelineRunResponse) => void;
  visibleTabs?: LeftTab[];
  initialTab?: LeftTab;
}

type LeftTab = 'brief' | 'rag' | 'stages';

export function LeftPane({ activeRun, creatingNew, onCreatedRun, visibleTabs = ['brief', 'rag', 'stages'], initialTab = 'brief' }: LeftPaneProps) {
  const [tab, setTab] = useState<LeftTab>(initialTab);

  // New pipeline form state
  const [topicPrompt, setTopicPrompt] = useState('');
  const [niche, setNiche] = useState('AI & Developer Tools');
  const [aspectRatio, setAspectRatio] = useState<AspectRatio>('PORTRAIT_9_16');
  const [autoApprove, setAutoApprove] = useState(false);
  const [startImmediately, setStartImmediately] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  // RAG form state
  const [docTitle, setDocTitle] = useState('My channel style bible');
  const [docCategory, setDocCategory] = useState('brand_voice');
  const [docContent, setDocContent] = useState('');
  const [ragStatus, setRagStatus] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<KnowledgeMatch[]>([]);

  const parsedBrief: TopicBrief | null = (() => {
    if (!activeRun?.researchBriefJson) return null;
    try {
      return JSON.parse(activeRun.researchBriefJson) as TopicBrief;
    } catch {
      return null;
    }
  })();

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    if (!topicPrompt.trim()) return;
    setSubmitting(true);
    setFormError(null);
    try {
      const created = await api.createPipeline({
        topicPrompt,
        niche,
        aspectRatio,
        autoApprove,
        startImmediately,
      });
      setTopicPrompt('');
      onCreatedRun(created);
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Failed to create pipeline');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleIngest(e: React.FormEvent) {
    e.preventDefault();
    if (!docTitle.trim() || !docContent.trim()) return;
    setRagStatus('Indexing chunks into pgvector...');
    try {
      const res = await api.ingestKnowledge({
        title: docTitle,
        content: docContent,
        category: docCategory,
      });
      setRagStatus(`Ingested ${res.chunksIngested} chunk(s) for "${res.title}".`);
      setDocTitle('');
      setDocContent('');
    } catch (err) {
      setRagStatus(err instanceof Error ? err.message : 'Ingest failed');
    }
  }

  async function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    if (!searchQuery.trim()) return;
    try {
      const hits = await api.searchKnowledge(searchQuery, 5);
      setSearchResults(hits);
    } catch (err) {
      setRagStatus(err instanceof Error ? err.message : 'Search failed');
    }
  }

  const showNewForm = creatingNew || !activeRun;

  return (
    <section className="h-full flex flex-col bg-[var(--df-panel)] rounded-lg border border-[var(--df-border)] overflow-hidden">
      {/* LeetCode-style Panel Tab Header */}
      <div className="h-10 shrink-0 px-2 border-b border-[var(--df-border)] bg-[var(--df-panel-elevated)] flex items-center gap-1">
        {visibleTabs.includes('brief') && (
        <TabButton active={tab === 'brief'} onClick={() => setTab('brief')} icon={<FileText className="w-3.5 h-3.5" />} label="Brief" />
        )}
        {visibleTabs.includes('rag') && (
        <TabButton active={tab === 'rag'} onClick={() => setTab('rag')} icon={<Database className="w-3.5 h-3.5" />} label="RAG Memory" />
        )}
        {visibleTabs.includes('stages') && (
        <TabButton
          active={tab === 'stages'}
          onClick={() => setTab('stages')}
          icon={<History className="w-3.5 h-3.5" />}
          label={`Stages${activeRun ? ` (${activeRun.stages.length})` : ''}`}
        />
        )}
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-4">
        {tab === 'brief' && showNewForm && (
          <form onSubmit={handleCreate} className="space-y-4">
            <div className="flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-[var(--df-accent)]" />
              <h2 className="text-base font-semibold">Launch New Video Pipeline</h2>
            </div>
            <p className="text-xs text-[var(--df-muted)] leading-relaxed">
              Describe your idea. DraftFlow researches the topic, writes a Hindi voiceover, directs continuous movement in each scene, and renders an animated, captioned video.
            </p>

            <div>
              <label className="block text-xs font-medium mb-1.5">Topic Prompt</label>
              <textarea
                rows={4}
                required
                value={topicPrompt}
                onChange={(e) => setTopicPrompt(e.target.value)}
                placeholder="e.g. Why Java 21 Virtual Threads cut cloud server costs by 60%"
                className="w-full rounded-md p-2.5 text-sm bg-[var(--df-code-bg)] border border-[var(--df-border)] focus:outline-none focus:border-[var(--df-accent)]"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium mb-1.5">Niche</label>
                <input
                  type="text"
                  required
                  value={niche}
                  onChange={(e) => setNiche(e.target.value)}
                  className="w-full h-9 px-2.5 rounded-md text-sm bg-[var(--df-code-bg)] border border-[var(--df-border)] focus:outline-none focus:border-[var(--df-accent)]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium mb-1.5">Format</label>
                <select
                  value={aspectRatio}
                  onChange={(e) => setAspectRatio(e.target.value as AspectRatio)}
                  className="w-full h-9 px-2.5 rounded-md text-sm bg-[var(--df-code-bg)] border border-[var(--df-border)] focus:outline-none focus:border-[var(--df-accent)]"
                >
                  <option value="PORTRAIT_9_16">9:16 Vertical (Shorts / Reels / TikTok)</option>
                  <option value="LANDSCAPE_16_9">16:9 Landscape (YouTube)</option>
                </select>
              </div>
            </div>

            <div className="flex flex-wrap gap-4 text-xs">
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={startImmediately}
                  onChange={(e) => setStartImmediately(e.target.checked)}
                />
                <span>Start AI agents immediately</span>
              </label>
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={autoApprove}
                  onChange={(e) => setAutoApprove(e.target.checked)}
                />
                <span>Auto-approve after render</span>
              </label>
            </div>

            {formError && (
              <div className="p-2.5 rounded-md text-xs bg-[#ef4743]/15 text-[#ef4743]">
                {formError}
              </div>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="h-9 px-4 rounded-md text-xs font-semibold bg-[var(--df-success)] text-white hover:brightness-110 disabled:opacity-50 cursor-pointer"
            >
              {submitting ? 'Creating Pipeline...' : 'Create & Run Pipeline'}
            </button>
          </form>
        )}

        {tab === 'brief' && !showNewForm && activeRun && (
          <div className="space-y-4">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h1 className="text-lg font-semibold leading-snug">{activeRun.topicPrompt}</h1>
                <div className="mt-2 flex flex-wrap items-center gap-2 text-xs">
                  <span className={`px-2.5 py-0.5 rounded-full font-semibold ${statusColor(activeRun.status)}`}>
                    {activeRun.status}
                  </span>
                  <span className="px-2 py-0.5 rounded bg-[var(--df-panel-elevated)] text-[var(--df-muted)]">
                    {activeRun.niche}
                  </span>
                  <span className="px-2 py-0.5 rounded bg-[var(--df-panel-elevated)] text-[var(--df-muted)]">
                    {activeRun.aspectRatio === 'PORTRAIT_9_16' ? '9:16 (1080×1920)' : '16:9 (1920×1080)'}
                  </span>
                  {activeRun.criticScore != null && (
                    <span className="px-2 py-0.5 rounded bg-[var(--df-accent-soft)] text-[var(--df-accent)] font-semibold">
                      Critic {activeRun.criticScore}/100
                    </span>
                  )}
                </div>
              </div>
            </div>

            {parsedBrief ? (
              <div className="space-y-3 pt-2 border-t border-[var(--df-border)]">
                <div className="flex items-center gap-1.5 text-xs font-semibold text-[var(--df-accent)]">
                  <BookOpen className="w-3.5 h-3.5" />
                  <span>Research Brief</span>
                </div>
                <div className="p-3 rounded-md bg-[var(--df-code-bg)] border border-[var(--df-border)] space-y-2">
                  <div className="text-sm font-semibold">{parsedBrief.title}</div>
                  <p className="text-xs text-[var(--df-muted)]">{parsedBrief.angle}</p>
                  <div className="text-[11px] text-[var(--df-muted)]">
                    <strong className="text-[var(--df-text)]">Audience:</strong> {parsedBrief.targetAudience}
                  </div>
                </div>

                {parsedBrief.keyFacts?.length > 0 && (
                  <div>
                    <div className="text-xs font-semibold mb-1.5">Verified Facts</div>
                    <ul className="space-y-1.5 text-xs text-[var(--df-text)] list-disc pl-4">
                      {parsedBrief.keyFacts.map((fact, idx) => (
                        <li key={idx} className="leading-relaxed">{fact}</li>
                      ))}
                    </ul>
                  </div>
                )}

                {parsedBrief.sourceUrls?.length > 0 && (
                  <div>
                    <div className="text-xs font-semibold mb-1.5">Citations</div>
                    <div className="flex flex-col gap-1">
                      {parsedBrief.sourceUrls.map((url, idx) => (
                        <a
                          key={idx}
                          href={url}
                          target="_blank"
                          rel="noreferrer"
                          className="text-xs text-[var(--df-accent)] hover:underline inline-flex items-center gap-1 truncate"
                        >
                          <ExternalLink className="w-3 h-3 shrink-0" />
                          <span className="truncate">{url}</span>
                        </a>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            ) : (
              <div className="p-3 rounded-md bg-[var(--df-code-bg)] border border-[var(--df-border)] text-xs text-[var(--df-muted)]">
                Research brief not generated yet. Click <strong>Run Agents</strong> in the top bar to start Research, Scriptwriting, and Critique.
              </div>
            )}
          </div>
        )}

        {tab === 'rag' && (
          <div className="space-y-5">
            <form onSubmit={handleIngest} className="space-y-3">
              <div className="text-sm font-semibold">Build your channel style bible</div>
              <p className="text-xs leading-relaxed text-[var(--df-muted)]">
                Save your own reference notes once. Every new storyboard and critique will use them to keep the visuals, pacing, characters, and Hindi narration consistent.
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                <input
                  type="text"
                  required
                  value={docTitle}
                  onChange={(e) => setDocTitle(e.target.value)}
                  placeholder="Profile name, e.g. My Hindi 3D Shorts"
                  className="h-8 px-2.5 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                />
                <select
                  value={docCategory}
                  onChange={(e) => setDocCategory(e.target.value)}
                  className="h-8 px-2.5 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                >
                  <option value="brand_voice">brand_voice</option>
                  <option value="hook_templates">hook_templates</option>
                  <option value="domain_facts">domain_facts</option>
                  <option value="general">general</option>
                </select>
              </div>
              <textarea
                rows={4}
                required
                value={docContent}
                onChange={(e) => setDocContent(e.target.value)}
                placeholder="Describe the look you want: 2D or 3D, palette, lighting, character design, camera movement, pacing, Hindi voice tone, and what to avoid. Add notes from reference videos here."
                className="w-full p-2.5 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
              />
              <button
                type="submit"
                className="h-8 px-3 rounded text-xs font-semibold bg-[var(--df-accent)] text-black cursor-pointer"
              >
                Save to channel profile
              </button>
              {ragStatus && <div className="text-xs text-[var(--df-muted)]">{ragStatus}</div>}
            </form>

            <div className="pt-4 border-t border-[var(--df-border)] space-y-2.5">
              <form onSubmit={handleSearch} className="flex gap-2">
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Search RAG memory..."
                  className="flex-1 h-8 px-2.5 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                />
                <button
                  type="submit"
                  className="h-8 px-3 rounded text-xs bg-[var(--df-panel-elevated)] border border-[var(--df-border)] inline-flex items-center gap-1 cursor-pointer"
                >
                  <Search className="w-3.5 h-3.5" />
                  <span>Query</span>
                </button>
              </form>

              <div className="space-y-2">
                {searchResults.map((hit) => (
                  <div
                    key={hit.id}
                    className="p-2.5 rounded bg-[var(--df-code-bg)] border border-[var(--df-border)] text-xs space-y-1"
                  >
                    <div className="flex items-center justify-between text-[11px] text-[var(--df-muted)]">
                      <span>{String(hit.metadata?.title ?? 'Chunk')}</span>
                      {hit.score != null && <span>Score: {hit.score.toFixed(3)}</span>}
                    </div>
                    <p className="leading-relaxed">{hit.content}</p>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}

        {tab === 'stages' && (
          <div className="space-y-2">
            {!activeRun || activeRun.stages.length === 0 ? (
              <div className="text-xs text-[var(--df-muted)]">No execution stages recorded yet.</div>
            ) : (
              activeRun.stages.map((s) => (
                <div
                  key={s.id}
                  className="p-2.5 rounded-md bg-[var(--df-code-bg)] border border-[var(--df-border)] flex items-start justify-between gap-2"
                >
                  <div className="space-y-0.5 min-w-0">
                    <div className="flex items-center gap-2 text-xs font-semibold">
                      <span>{s.stageName}</span>
                      <span className="text-[10px] px-1.5 py-0.5 rounded bg-[var(--df-panel-elevated)] text-[var(--df-muted)]">
                        #{s.attempt}
                      </span>
                    </div>
                    {s.summary && <p className="text-xs text-[var(--df-muted)]">{s.summary}</p>}
                  </div>
                  <span className="text-[10px] font-semibold shrink-0 text-[var(--df-accent)]">{s.status}</span>
                </div>
              ))
            )}
          </div>
        )}
      </div>
    </section>
  );
}

function TabButton({
  active,
  onClick,
  icon,
  label,
}: {
  active: boolean;
  onClick: () => void;
  icon: React.ReactNode;
  label: string;
}) {
  return (
    <button
      onClick={onClick}
      className={`h-7 px-2.5 rounded text-xs font-medium inline-flex items-center gap-1.5 cursor-pointer transition ${
        active
          ? 'bg-[var(--df-panel)] text-[var(--df-text)] shadow-xs'
          : 'text-[var(--df-muted)] hover:text-[var(--df-text)]'
      }`}
    >
      {icon}
      <span>{label}</span>
    </button>
  );
}
