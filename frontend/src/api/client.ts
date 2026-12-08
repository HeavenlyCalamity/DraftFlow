import type {
  AspectRatio,
  KnowledgeMatch,
  PipelineRunResponse,
  PlatformMetadata,
  PlatformType,
  ProviderStatus,
  PublishRecord,
  VideoStoryboard,
} from '../types';

const API_URL_STORAGE_KEY = 'draftflow.apiBaseUrl';

export function getApiBaseUrl(): string {
  const saved = typeof window !== 'undefined' ? localStorage.getItem(API_URL_STORAGE_KEY) : null;
  const fallback = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';
  return (saved && saved.trim() ? saved.trim() : fallback).replace(/\/+$/, '');
}

export function setApiBaseUrl(url: string): void {
  localStorage.setItem(API_URL_STORAGE_KEY, url.trim().replace(/\/+$/, ''));
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const res = await fetch(`${getApiBaseUrl()}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  });

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const errBody = await res.json();
      if (errBody?.detail) message = errBody.detail;
    } catch {
      // ignore non-json errors
    }
    throw new Error(message);
  }

  if (res.status === 204) {
    return undefined as T;
  }
  return res.json() as Promise<T>;
}

export const api = {
  getProviderStatus: () => request<ProviderStatus>('/api/providers/status'),

  listPipelines: () => request<PipelineRunResponse[]>('/api/pipelines'),

  getPipeline: (id: string) => request<PipelineRunResponse>(`/api/pipelines/${id}`),

  createPipeline: (payload: {
    topicPrompt: string;
    niche: string;
    aspectRatio: AspectRatio;
    autoApprove: boolean;
    startImmediately: boolean;
  }) =>
    request<PipelineRunResponse>('/api/pipelines', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  runEditorial: (id: string, autoEnqueueRender = true) =>
    request<{ pipelineRunId: string; status: string }>(
      `/api/pipelines/${id}/run?autoEnqueueRender=${autoEnqueueRender}`,
      { method: 'POST' },
    ),

  enqueueRender: (id: string) =>
    request<{ jobId: string; status: string }>(`/api/pipelines/${id}/enqueue-render`, {
      method: 'POST',
    }),

  updateStoryboard: (id: string, storyboard: VideoStoryboard) =>
    request<PipelineRunResponse>(`/api/pipelines/${id}/storyboard`, {
      method: 'PUT',
      body: JSON.stringify(storyboard),
    }),

  approvePipeline: (id: string) =>
    request<PipelineRunResponse>(`/api/pipelines/${id}/approve`, { method: 'POST' }),

  ingestKnowledge: (payload: {
    title: string;
    content: string;
    category: string;
    sourceUrl?: string;
  }) =>
    request<{ chunksIngested: number; title: string }>('/api/knowledge/documents', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  searchKnowledge: (q: string, topK = 5, category = '') => {
    const params = new URLSearchParams({ q, topK: String(topK) });
    if (category) params.set('category', category);
    return request<KnowledgeMatch[]>(`/api/knowledge/search?${params.toString()}`);
  },

  generateMetadata: (id: string, platform: PlatformType) =>
    request<PlatformMetadata>(`/api/pipelines/${id}/metadata?platform=${platform}`, {
      method: 'POST',
    }),

  publishRun: (id: string, payload: { platform: PlatformType; dryRun: boolean; metadataJson?: string }) =>
    request<PublishRecord>(`/api/pipelines/${id}/publish`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  listPublishRecords: (id: string) =>
    request<PublishRecord[]>(`/api/pipelines/${id}/publish-records`),
};

export function subscribePipelineSse(
  id: string,
  onUpdate: (run: PipelineRunResponse) => void,
  onError?: () => void,
): () => void {
  const source = new EventSource(`${getApiBaseUrl()}/api/pipelines/${id}/events`);
  source.addEventListener('pipeline', (event) => {
    try {
      const parsed = JSON.parse((event as MessageEvent).data) as PipelineRunResponse;
      onUpdate(parsed);
    } catch {
      // ignore malformed event frames
    }
  });
  source.onerror = () => {
    source.close();
    onError?.();
  };
  return () => source.close();
}
