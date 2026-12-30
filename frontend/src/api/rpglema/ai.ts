import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
export interface AiStatus { enabled: boolean; provider: string; model: string; apiKeyConfigured: boolean; timeoutSeconds: number; maxInputChars: number; maxOutputChars: number }
export interface AiRecord {
  referenceNames?: Record<string, string>;
 id: RpglemaId; taskId: RpglemaId; targetType: string; targetId?: RpglemaId; generationType: string; modelProvider?: string; modelName?: string; promptSummary: string; outputContent?: string; sourceRefs?: string; generationStatus: string; errorMessage?: string; confirmStatus: string; retryOfId?: RpglemaId; confirmedBy?: RpglemaId; confirmedTime?: string; manualRemark?: string }
const base = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/ai`
export const getStatus = (projectId: RpglemaId): Promise<AiStatus> => request.get({ url: `${base(projectId)}/status` })
export const getRecords = (projectId: RpglemaId, taskId: RpglemaId): Promise<AiRecord[]> => request.get({ url: `${base(projectId)}/records`, params: { taskId } })
export const generate = (projectId: RpglemaId, data: { taskId: RpglemaId; targetType: string; targetId?: RpglemaId; generationType: string; promptSummary: string }): Promise<AiRecord> => request.post({ url: `${base(projectId)}/generate`, data })
export const retry = (projectId: RpglemaId, id: RpglemaId): Promise<AiRecord> => request.post({ url: `${base(projectId)}/records/${id}/retry` })
export const confirm = (projectId: RpglemaId, id: RpglemaId, data: { confirmStatus: 'CONFIRMED' | 'IGNORED'; manualRemark?: string }): Promise<boolean> => request.put({ url: `${base(projectId)}/records/${id}/confirmation`, data })
