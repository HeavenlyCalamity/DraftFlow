import { X } from 'lucide-react';
import type { PipelineRunResponse, PipelineStatus } from '../types';

interface RunsDrawerProps {
  open: boolean;
  runs: PipelineRunResponse[];
  activeId: string | null;
  onSelect: (id: string) => void;
  onClose: () => void;
}

export function statusColor(status: PipelineStatus): string {
  switch (status) {
    case 'PUBLISHED':
    case 'READY_TO_PUBLISH':
      return 'text-[#2cbb5d] bg-[#2cbb5d]/15';
    case 'FAILED':
      return 'text-[#ef4743] bg-[#ef4743]/15';
    case 'AWAITING_APPROVAL':
    case 'RENDERING':
    case 'AWAITING_MEDIA':
    case 'RESEARCHING':
    case 'SCRIPTING':
    case 'CRITIQUE':
      return 'text-[#ffa116] bg-[#ffa116]/15';
    default:
      return 'text-[var(--df-muted)] bg-[var(--df-panel-elevated)]';
  }
}

export function RunsDrawer({ open, runs, activeId, onSelect, onClose }: RunsDrawerProps) {
  if (!open) return null;

  return (
    <div className="fixed inset-0 z-40 flex">
      <div className="fixed inset-0 bg-black/50" onClick={onClose} />
      <aside className="relative z-50 w-96 max-w-[90vw] h-full bg-[var(--df-panel)] border-r border-[var(--df-border)] flex flex-col">
        <div className="h-12 px-4 border-b border-[var(--df-border)] flex items-center justify-between">
          <span className="font-semibold text-sm">Pipeline Queue ({runs.length})</span>
          <button
            onClick={onClose}
            className="h-7 w-7 rounded flex items-center justify-center hover:bg-[var(--df-panel-elevated)] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto divide-y divide-[var(--df-border)]">
          {runs.length === 0 ? (
            <div className="p-6 text-xs text-[var(--df-muted)]">
              No pipeline runs yet. Create one from the Brief panel.
            </div>
          ) : (
            runs.map((run, idx) => (
              <button
                key={run.id}
                onClick={() => {
                  onSelect(run.id);
                  onClose();
                }}
                className={`w-full text-left px-4 py-3 hover:bg-[var(--df-panel-elevated)] transition cursor-pointer ${
                  activeId === run.id ? 'bg-[var(--df-panel-elevated)] border-l-2 border-l-[var(--df-accent)]' : ''
                }`}
              >
                <div className="flex items-center justify-between gap-2 mb-1">
                  <span className="text-xs font-medium truncate">
                    {idx + 1}. {run.topicPrompt}
                  </span>
                  <span className={`text-[10px] font-semibold px-2 py-0.5 rounded-full shrink-0 ${statusColor(run.status)}`}>
                    {run.status}
                  </span>
                </div>
                <div className="flex items-center gap-3 text-[11px] text-[var(--df-muted)]">
                  <span>{run.niche}</span>
                  <span>{run.aspectRatio === 'PORTRAIT_9_16' ? '9:16' : '16:9'}</span>
                  {run.criticScore != null && <span>Score: {run.criticScore}/100</span>}
                </div>
              </button>
            ))
          )}
        </div>
      </aside>
    </div>
  );
}
