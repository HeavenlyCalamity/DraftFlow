import { Code2, Layers, Plus, Save } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { PipelineRunResponse, SceneSpec, VideoStoryboard } from '../types';

interface StoryboardEditorPaneProps {
  activeRun: PipelineRunResponse | null;
  onSaveStoryboard: (storyboard: VideoStoryboard) => Promise<void>;
}

type EditorMode = 'visual' | 'json';

const EMPTY_STORYBOARD: VideoStoryboard = {
  title: '',
  hook: '',
  callToAction: '',
  musicMood: 'modern synth',
  narrationLanguage: 'Hindi',
  voice: 'hi-IN-MadhurNeural',
  scenes: [],
};

const HINDI_VOICES = [
  { value: 'hi-IN-SwaraNeural', label: 'Swara · Hindi, female' },
  { value: 'hi-IN-MadhurNeural', label: 'Madhur · Hindi, male' },
];

export function StoryboardEditorPane({ activeRun, onSaveStoryboard }: StoryboardEditorPaneProps) {
  const [mode, setMode] = useState<EditorMode>('visual');
  const [storyboard, setStoryboard] = useState<VideoStoryboard>(EMPTY_STORYBOARD);
  const [rawJson, setRawJson] = useState<string>('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [savedMsg, setSavedMsg] = useState<string | null>(null);

  useEffect(() => {
    setError(null);
    setSavedMsg(null);
    if (!activeRun?.storyboardJson) {
      setStoryboard(EMPTY_STORYBOARD);
      setRawJson(JSON.stringify(EMPTY_STORYBOARD, null, 2));
      return;
    }
    try {
      const parsed = JSON.parse(activeRun.storyboardJson) as VideoStoryboard;
      setStoryboard(parsed);
      setRawJson(JSON.stringify(parsed, null, 2));
    } catch {
      setRawJson(activeRun.storyboardJson);
    }
  }, [activeRun?.id, activeRun?.storyboardJson]);

  function updateScene(index: number, patch: Partial<SceneSpec>) {
    setStoryboard((prev) => {
      const nextScenes = prev.scenes.map((sc, i) => (i === index ? { ...sc, ...patch } : sc));
      const updated = { ...prev, scenes: nextScenes };
      setRawJson(JSON.stringify(updated, null, 2));
      return updated;
    });
  }

  function addScene() {
    setStoryboard((prev) => {
      const nextNum = prev.scenes.length + 1;
      const updated: VideoStoryboard = {
        ...prev,
        scenes: [
          ...prev.scenes,
          {
            sceneNumber: nextNum,
            narration: '',
            visualPrompt: '',
            motionPrompt: '',
            cameraCue: 'zoom in',
            targetDurationSeconds: 4.5,
          },
        ],
      };
      setRawJson(JSON.stringify(updated, null, 2));
      return updated;
    });
  }

  async function handleSave() {
    if (!activeRun) return;
    setError(null);
    setSavedMsg(null);
    let payload = storyboard;
    if (mode === 'json') {
      try {
        payload = JSON.parse(rawJson) as VideoStoryboard;
        setStoryboard(payload);
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Invalid JSON syntax');
        return;
      }
    }
    setSaving(true);
    try {
      await onSaveStoryboard(payload);
      setSavedMsg('Storyboard saved');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save storyboard');
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="h-full flex flex-col bg-[var(--df-panel)] rounded-lg border border-[var(--df-border)] overflow-hidden">
      {/* Editor Header Bar */}
      <div className="h-10 shrink-0 px-2.5 border-b border-[var(--df-border)] bg-[var(--df-panel-elevated)] flex items-center justify-between gap-2">
        <div className="flex items-center gap-1">
          <button
            onClick={() => setMode('visual')}
            className={`h-7 px-2.5 rounded text-xs font-medium inline-flex items-center gap-1.5 cursor-pointer ${
              mode === 'visual' ? 'bg-[var(--df-panel)] text-[var(--df-text)]' : 'text-[var(--df-muted)]'
            }`}
          >
            <Layers className="w-3.5 h-3.5 text-[var(--df-success)]" />
            <span>Storyboard</span>
          </button>
          <button
            onClick={() => {
              setRawJson(JSON.stringify(storyboard, null, 2));
              setMode('json');
            }}
            className={`h-7 px-2.5 rounded text-xs font-medium inline-flex items-center gap-1.5 cursor-pointer ${
              mode === 'json' ? 'bg-[var(--df-panel)] text-[var(--df-text)]' : 'text-[var(--df-muted)]'
            }`}
          >
            <Code2 className="w-3.5 h-3.5 text-[var(--df-accent)]" />
            <span>JSON</span>
          </button>
        </div>

        <div className="flex items-center gap-2">
          {savedMsg && <span className="text-[11px] text-[var(--df-success)]">{savedMsg}</span>}
          {error && <span className="text-[11px] text-[var(--df-danger)]">{error}</span>}
          <button
            onClick={handleSave}
            disabled={!activeRun || saving}
            className="h-7 px-2.5 rounded text-xs font-medium bg-[var(--df-panel)] border border-[var(--df-border)] hover:brightness-110 disabled:opacity-40 inline-flex items-center gap-1.5 cursor-pointer"
          >
            <Save className="w-3.5 h-3.5 text-[var(--df-accent)]" />
            <span>{saving ? 'Saving...' : 'Save'}</span>
          </button>
        </div>
      </div>

      {!activeRun ? (
        <div className="flex-1 flex items-center justify-center text-xs text-[var(--df-muted)] p-6">
          Create or select a pipeline run to inspect and edit its scene storyboard.
        </div>
      ) : mode === 'json' ? (
        <textarea
          value={rawJson}
          onChange={(e) => setRawJson(e.target.value)}
          spellCheck={false}
          className="flex-1 w-full p-3 text-xs font-mono bg-[var(--df-code-bg)] text-[var(--df-text)] resize-none focus:outline-none leading-relaxed"
        />
      ) : (
        <div className="flex-1 overflow-y-auto p-3 space-y-3 bg-[var(--df-code-bg)]">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
            <input
              type="text"
              value={storyboard.title}
              onChange={(e) => setStoryboard({ ...storyboard, title: e.target.value })}
              placeholder="Video Title"
              className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)]"
            />
            <input
              type="text"
              value={storyboard.hook}
              onChange={(e) => setStoryboard({ ...storyboard, hook: e.target.value })}
              placeholder="3-Second Opening Hook"
              className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)]"
            />
            <input
              type="text"
              value={storyboard.callToAction}
              onChange={(e) => setStoryboard({ ...storyboard, callToAction: e.target.value })}
              placeholder="Call to Action (CTA)"
              className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)]"
            />
            <input
              type="text"
              value={storyboard.musicMood}
              onChange={(e) => setStoryboard({ ...storyboard, musicMood: e.target.value })}
              placeholder="Music mood (e.g. modern synth)"
              className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)]"
            />
            <div className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)] flex items-center text-[var(--df-muted)]">
              Hindi narration · हिंदी
            </div>
            <select
              aria-label="Narration voice"
              value={storyboard.voice || HINDI_VOICES[0].value}
              onChange={(e) => setStoryboard({ ...storyboard, voice: e.target.value })}
              className="h-8 px-2.5 rounded text-xs bg-[var(--df-panel)] border border-[var(--df-border)]"
            >
              {HINDI_VOICES.map((voice) => (
                <option key={voice.value} value={voice.value}>{voice.label}</option>
              ))}
            </select>
          </div>

          <div className="space-y-2">
            {storyboard.scenes.map((scene, idx) => (
              <div
                key={idx}
                className="flex gap-2 rounded-md border border-[var(--df-border)] bg-[var(--df-panel)] p-2.5"
              >
                <div className="w-7 shrink-0 text-right font-mono text-[11px] text-[var(--df-muted)] pt-1 select-none">
                  {String(scene.sceneNumber || idx + 1).padStart(2, '0')}
                </div>
                <div className="flex-1 space-y-2">
                  <textarea
                    rows={2}
                    value={scene.narration}
                    onChange={(e) => updateScene(idx, { narration: e.target.value })}
                    placeholder="Spoken narration line..."
                    className="w-full p-2 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                  />
                  <div className="grid grid-cols-1 md:grid-cols-3 gap-2">
                    <input
                      type="text"
                      value={scene.visualPrompt}
                      onChange={(e) => updateScene(idx, { visualPrompt: e.target.value })}
                      placeholder="Visual prompt..."
                      className="md:col-span-2 h-8 px-2 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                    />
                    <div className="flex gap-1.5">
                      <select
                        value={scene.cameraCue || 'zoom in'}
                        onChange={(e) => updateScene(idx, { cameraCue: e.target.value })}
                        className="flex-1 h-8 px-1.5 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                      >
                        <option value="zoom in">zoom in</option>
                        <option value="zoom out">zoom out</option>
                        <option value="pan left">pan left</option>
                        <option value="pan right">pan right</option>
                      </select>
                      <input
                        type="number"
                        step="0.5"
                        min="2"
                        max="20"
                        value={scene.targetDurationSeconds}
                        onChange={(e) =>
                          updateScene(idx, { targetDurationSeconds: Number(e.target.value) || 4 })
                        }
                        className="w-16 h-8 px-1.5 rounded text-xs font-mono bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                      />
                    </div>
                  </div>
                  <textarea
                    rows={2}
                    value={scene.motionPrompt || ''}
                    onChange={(e) => updateScene(idx, { motionPrompt: e.target.value })}
                    placeholder="Animation direction: what moves, how it moves, and how the shot settles..."
                    className="w-full p-2 rounded text-xs bg-[var(--df-code-bg)] border border-[var(--df-border)]"
                  />
                </div>
              </div>
            ))}
          </div>

          <button
            onClick={addScene}
            className="h-8 px-3 rounded text-xs font-medium border border-dashed border-[var(--df-border)] text-[var(--df-muted)] hover:text-[var(--df-text)] inline-flex items-center gap-1.5 cursor-pointer"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>Add Scene</span>
          </button>
        </div>
      )}
    </section>
  );
}
