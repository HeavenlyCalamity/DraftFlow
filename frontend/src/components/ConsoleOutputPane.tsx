import { Check, Download, Film, Share2, Sparkles, Terminal } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { api } from '../api/client';
import type { PipelineRunResponse, PlatformMetadata, PlatformType, PublishRecord, VideoStoryboard } from '../types';

interface ConsoleOutputPaneProps {
  activeRun: PipelineRunResponse | null;
  onApproved: () => Promise<void>;
}

type ConsoleTab = 'console' | 'video' | 'publish';

const PLATFORMS: PlatformType[] = ['YOUTUBE', 'INSTAGRAM', 'TIKTOK', 'X'];

export function ConsoleOutputPane({ activeRun, onApproved }: ConsoleOutputPaneProps) {
  const [tab, setTab] = useState<ConsoleTab>('console');
  const [platform, setPlatform] = useState<PlatformType>('YOUTUBE');
  const [metadata, setMetadata] = useState<PlatformMetadata | null>(null);
  const [records, setRecords] = useState<PublishRecord[]>([]);
  const [busy, setBusy] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  let storyboard: VideoStoryboard | null = null;
  try {
    storyboard = activeRun?.storyboardJson ? JSON.parse(activeRun.storyboardJson) as VideoStoryboard : null;
  } catch {
    storyboard = null;
  }
  let sceneStart = 0;
  const sceneTimeline = (storyboard?.scenes || []).map((scene, index) => {
    const item = { ...scene, sceneNumber: scene.sceneNumber || index + 1, start: sceneStart };
    sceneStart += Number(scene.targetDurationSeconds) || 4.5;
    return item;
  });

  useEffect(() => {
    setMetadata(null);
    setMsg(null);
    if (!activeRun) {
      setRecords([]);
      return;
    }
    if (activeRun.previewVideoUrl && tab === 'console') {
      setTab('video');
    }
    api.listPublishRecords(activeRun.id).then(setRecords).catch(() => setRecords([]));
  }, [activeRun?.id, activeRun?.previewVideoUrl]);

  async function handleGenerateMetadata() {
    if (!activeRun) return;
    setBusy('meta');
    setMsg(null);
    try {
      const res = await api.generateMetadata(activeRun.id, platform);
      setMetadata(res);
    } catch (err) {
      setMsg(err instanceof Error ? err.message : 'Failed to generate metadata');
    } finally {
      setBusy(null);
    }
  }

  async function handlePublishExport() {
    if (!activeRun) return;
    setBusy('publish');
    setMsg(null);
    try {
      const record = await api.publishRun(activeRun.id, {
        platform,
        dryRun: true,
        metadataJson: metadata ? JSON.stringify(metadata) : undefined,
      });
      setRecords((prev) => [record, ...prev]);
      setMsg(`Exported ${platform} package (${record.status})`);
    } catch (err) {
      setMsg(err instanceof Error ? err.message : 'Publish failed');
    } finally {
      setBusy(null);
    }
  }

  return (
    <section className="h-full flex flex-col bg-[var(--df-panel)] rounded-lg border border-[var(--df-border)] overflow-hidden">
      <div className="h-10 shrink-0 px-2.5 border-b border-[var(--df-border)] bg-[var(--df-panel-elevated)] flex items-center justify-between">
        <div className="flex items-center gap-1">
          <ConsoleTabBtn
            active={tab === 'console'}
            onClick={() => setTab('console')}
            icon={<Terminal className="w-3.5 h-3.5" />}
            label="Console"
          />
          <ConsoleTabBtn
            active={tab === 'video'}
            onClick={() => setTab('video')}
            icon={<Film className="w-3.5 h-3.5" />}
            label="Video Preview"
          />
          <ConsoleTabBtn
            active={tab === 'publish'}
            onClick={() => setTab('publish')}
            icon={<Share2 className="w-3.5 h-3.5" />}
            label={`Publish & Export${records.length ? ` (${records.length})` : ''}`}
          />
        </div>
        {activeRun && (
          <span className="text-[11px] font-mono text-[var(--df-muted)] hidden sm:inline">
            run:{activeRun.id.slice(0, 8)}
          </span>
        )}
      </div>

      <div className="flex-1 overflow-y-auto p-3">
        {!activeRun ? (
          <div className="text-xs text-[var(--df-muted)]">Waiting for active pipeline run...</div>
        ) : tab === 'console' ? (
          <div className="space-y-3 text-xs">
            <div className="p-2.5 rounded bg-[var(--df-code-bg)] border border-[var(--df-border)] font-mono space-y-1">
              <div>
                <span className="text-[var(--df-muted)]">STATUS: </span>
                <span className="font-semibold text-[var(--df-accent)]">{activeRun.status}</span>
              </div>
              {activeRun.criticScore != null && (
                <div>
                  <span className="text-[var(--df-muted)]">CRITIC: </span>
                  <span>
                    {activeRun.criticScore}/100 — {activeRun.criticFeedback}
                  </span>
                </div>
              )}
              {activeRun.errorMessage && (
                <div className="text-[var(--df-danger)]">ERROR: {activeRun.errorMessage}</div>
              )}
            </div>

            <div className="space-y-1 font-mono text-[11px]">
              {activeRun.stages.map((s) => (
                <div key={s.id} className="flex gap-2">
                  <span className="text-[var(--df-muted)] shrink-0">[{s.stageName}]</span>
                  <span className="text-[var(--df-text)]">{s.summary || s.status}</span>
                </div>
              ))}
            </div>
          </div>
        ) : tab === 'video' ? (
          <div className="grid grid-cols-1 xl:grid-cols-[minmax(0,1fr)_minmax(240px,0.7fr)] gap-4 items-start">
            {activeRun.previewVideoUrl ? (
              <>
                <div className="min-w-0 space-y-3">
                  <div className="bg-black rounded-xl overflow-hidden border border-[var(--df-border)] min-h-56 flex items-center justify-center">
                    <video
                      ref={videoRef}
                      controls
                      poster={activeRun.previewThumbnailUrl || undefined}
                      src={activeRun.previewVideoUrl}
                      className="max-h-[min(58vh,560px)] max-w-full w-auto"
                    />
                  </div>
                  {sceneTimeline.length > 0 && (
                    <div className="rounded-xl border border-[var(--df-border)] bg-[var(--df-code-bg)] p-3 space-y-2">
                      <div className="flex items-center justify-between gap-2">
                        <div className="text-xs font-semibold">Scene timeline</div>
                        <div className="text-[10px] text-[var(--df-muted)]">Select a scene to jump to it</div>
                      </div>
                      <div className="flex gap-2 overflow-x-auto pb-1">
                        {sceneTimeline.map((scene) => (
                          <button
                            key={scene.sceneNumber}
                            onClick={() => {
                              if (videoRef.current) {
                                videoRef.current.currentTime = scene.start;
                                void videoRef.current.play();
                              }
                            }}
                            className="min-w-36 max-w-52 flex-1 text-left rounded-lg border border-[var(--df-border)] bg-[var(--df-panel)] p-2.5 hover:border-[var(--df-accent)] transition cursor-pointer"
                            title={`Jump to scene ${scene.sceneNumber}`}
                          >
                            <span className="block text-[10px] font-semibold text-[var(--df-accent)]">SCENE {String(scene.sceneNumber).padStart(2, '0')} · {Math.floor(scene.start / 60)}:{String(Math.floor(scene.start % 60)).padStart(2, '0')}</span>
                            <span className="mt-1 block text-[11px] leading-relaxed line-clamp-3">{scene.narration}</span>
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
                <div className="space-y-2.5 text-xs">
                  <div className="font-semibold text-sm">{storyboard?.title || 'Rendered video'}</div>
                  <div className="text-[11px] text-[var(--df-muted)]">{storyboard?.narrationLanguage || 'Hindi'} narration · AI generated scene visuals</div>
                  {activeRun.assets.map((a) => (
                    <div key={a.id} className="text-[11px] font-mono text-[var(--df-muted)]">
                      {a.assetType}: {a.storageKey}
                      {a.durationSeconds ? ` (${a.durationSeconds.toFixed(1)}s)` : ''}
                    </div>
                  ))}
                  <div className="flex flex-wrap gap-2 pt-1">
                    <a
                      href={activeRun.previewVideoUrl}
                      download
                      target="_blank"
                      rel="noreferrer"
                      className="h-8 px-3 rounded bg-[var(--df-panel-elevated)] border border-[var(--df-border)] inline-flex items-center gap-1.5 font-medium"
                    >
                      <Download className="w-3.5 h-3.5" />
                      <span>Download MP4</span>
                    </a>
                    {activeRun.status === 'AWAITING_APPROVAL' && (
                      <button
                        onClick={onApproved}
                        className="h-8 px-3 rounded bg-[var(--df-success)] text-white inline-flex items-center gap-1.5 font-semibold cursor-pointer"
                      >
                        <Check className="w-3.5 h-3.5" />
                        <span>Approve for Publish</span>
                      </button>
                    )}
                  </div>
                </div>
              </>
            ) : (
              <div className="text-xs text-[var(--df-muted)]">
                No rendered video yet. Click <strong>Render GPU</strong> and start your Kaggle GPU pull-worker to synthesize and upload the MP4.
              </div>
            )}
          </div>
        ) : (
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex gap-1">
                {PLATFORMS.map((p) => (
                  <button
                    key={p}
                    onClick={() => setPlatform(p)}
                    className={`h-7 px-2.5 rounded text-xs font-medium cursor-pointer ${
                      platform === p
                        ? 'bg-[var(--df-accent)] text-black'
                        : 'bg-[var(--df-panel-elevated)] text-[var(--df-muted)]'
                    }`}
                  >
                    {p}
                  </button>
                ))}
              </div>

              <div className="flex gap-2">
                <button
                  onClick={handleGenerateMetadata}
                  disabled={busy !== null}
                  className="h-7 px-3 rounded text-xs font-medium bg-[var(--df-panel-elevated)] border border-[var(--df-border)] inline-flex items-center gap-1.5 cursor-pointer"
                >
                  <Sparkles className="w-3.5 h-3.5 text-[var(--df-accent)]" />
                  <span>{busy === 'meta' ? 'Generating...' : 'Generate AI Copy'}</span>
                </button>
                <button
                  onClick={handlePublishExport}
                  disabled={busy !== null}
                  className="h-7 px-3 rounded text-xs font-semibold bg-[var(--df-success)] text-white cursor-pointer"
                >
                  {busy === 'publish' ? 'Exporting...' : 'Export Bundle'}
                </button>
              </div>
            </div>

            {msg && <div className="text-xs text-[var(--df-accent)]">{msg}</div>}

            {metadata && (
              <div className="p-2.5 rounded bg-[var(--df-code-bg)] border border-[var(--df-border)] space-y-2 text-xs">
                <input
                  type="text"
                  value={metadata.title}
                  onChange={(e) => setMetadata({ ...metadata, title: e.target.value })}
                  className="w-full h-8 px-2 rounded bg-[var(--df-panel)] border border-[var(--df-border)] font-semibold"
                />
                <textarea
                  rows={2}
                  value={metadata.description}
                  onChange={(e) => setMetadata({ ...metadata, description: e.target.value })}
                  className="w-full p-2 rounded bg-[var(--df-panel)] border border-[var(--df-border)]"
                />
                <div className="text-[11px] text-[var(--df-muted)]">
                  <strong>Hashtags:</strong> {metadata.hashtags?.join(' ')} |{' '}
                  <strong>Thumbnail Hook:</strong> {metadata.thumbnailHook}
                </div>
              </div>
            )}

            {records.length > 0 && (
              <div className="space-y-1.5">
                {records.map((rec) => (
                  <div
                    key={rec.id}
                    className="p-2 rounded bg-[var(--df-code-bg)] border border-[var(--df-border)] flex items-center justify-between text-xs"
                  >
                    <div className="flex items-center gap-2">
                      <span className="font-semibold">{rec.platform}</span>
                      <span className="text-[10px] px-2 py-0.5 rounded bg-[var(--df-panel-elevated)]">
                        {rec.status}
                      </span>
                    </div>
                    {rec.externalUrl && (
                      <a
                        href={rec.externalUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="text-[var(--df-accent)] hover:underline text-[11px]"
                      >
                        Open Asset
                      </a>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </section>
  );
}

function ConsoleTabBtn({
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
      className={`h-7 px-2.5 rounded text-xs font-medium inline-flex items-center gap-1.5 cursor-pointer ${
        active
          ? 'bg-[var(--df-panel)] text-[var(--df-text)]'
          : 'text-[var(--df-muted)] hover:text-[var(--df-text)]'
      }`}
    >
      {icon}
      <span>{label}</span>
    </button>
  );
}
