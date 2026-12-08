export type AspectRatio = 'PORTRAIT_9_16' | 'LANDSCAPE_16_9';

export type PipelineStatus =
  | 'CREATED'
  | 'RESEARCHING'
  | 'SCRIPTING'
  | 'CRITIQUE'
  | 'AWAITING_MEDIA'
  | 'RENDERING'
  | 'AWAITING_APPROVAL'
  | 'READY_TO_PUBLISH'
  | 'PUBLISHED'
  | 'FAILED';

export type PlatformType = 'DRY_RUN' | 'YOUTUBE' | 'INSTAGRAM' | 'TIKTOK' | 'X';

export interface TopicBrief {
  title: string;
  angle: string;
  targetAudience: string;
  keyFacts: string[];
  sourceUrls: string[];
}

export interface SceneSpec {
  sceneNumber: number;
  narration: string;
  visualPrompt: string;
  motionPrompt?: string;
  cameraCue: string;
  targetDurationSeconds: number;
}

export interface VideoStoryboard {
  title: string;
  hook: string;
  callToAction: string;
  musicMood: string;
  narrationLanguage?: 'Hindi';
  voice?: string;
  scenes: SceneSpec[];
}

export interface StageExecution {
  id: string;
  pipelineRunId: string;
  stageName: string;
  attempt: number;
  status: string;
  summary: string | null;
  startedAt: string;
  finishedAt: string | null;
}

export interface MediaAsset {
  id: string;
  pipelineRunId: string;
  assetType: 'VIDEO' | 'THUMBNAIL' | 'AUDIO' | 'SUBTITLES';
  storageKey: string;
  contentType: string;
  sizeBytes: number | null;
  durationSeconds: number | null;
  createdAt: string;
}

export interface PipelineRunResponse {
  id: string;
  topicPrompt: string;
  niche: string;
  aspectRatio: AspectRatio;
  status: PipelineStatus;
  autoApprove: boolean;
  researchBriefJson: string | null;
  storyboardJson: string | null;
  criticScore: number | null;
  criticFeedback: string | null;
  errorMessage: string | null;
  previewVideoUrl: string | null;
  previewThumbnailUrl: string | null;
  stages: StageExecution[];
  assets: MediaAsset[];
  createdAt: string;
  updatedAt: string;
}

export interface ProviderStatus {
  geminiConfigured: boolean;
  nvidiaConfigured: boolean;
  anyAiProviderReady: boolean;
  pgvectorRagActive: boolean;
  storageConfigured: boolean;
  geminiModel: string;
  nvidiaModel: string;
}

export interface KnowledgeMatch {
  id: string;
  content: string;
  metadata: Record<string, unknown>;
  score: number | null;
}

export interface PlatformMetadata {
  platform: PlatformType;
  title: string;
  description: string;
  hashtags: string[];
  thumbnailHook: string;
  pinnedComment: string;
}

export interface PublishRecord {
  id: string;
  pipelineRunId: string;
  platform: PlatformType;
  status: 'DRAFT' | 'DRY_RUN_EXPORTED' | 'PUBLISHED' | 'FAILED';
  metadataJson: string | null;
  externalPostId: string | null;
  externalUrl: string | null;
  createdAt: string;
}
