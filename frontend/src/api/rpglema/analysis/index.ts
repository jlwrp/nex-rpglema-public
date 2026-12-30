import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export type AnalysisTaskStatus = 'PENDING' | 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED'

export interface AnalysisTaskVO {
  referenceNames?: Record<string, string>
  id: RpglemaId
  projectId: RpglemaId
  taskNo: string
  taskName?: string
  taskStatus: AnalysisTaskStatus
  progress?: number
  currentStage?: string
  uploadBatchId?: RpglemaId
  sourceVersionId?: RpglemaId
  sourceVersionName?: string
  inputType?: 'SOURCE_VERSION' | 'LEGACY_BATCH' | 'UNKNOWN'
  startTime?: string
  endTime?: string
  durationMs?: number
  totalFileCount?: number
  successFileCount?: number
  partialFileCount?: number
  failedFileCount?: number
  completenessScore?: number
  errorMessage?: string
  createTime: string
}

export interface AnalysisTaskLogVO {
  referenceNames?: Record<string, string>
  id: RpglemaId
  projectId: RpglemaId
  taskId: RpglemaId
  sourceFileId?: RpglemaId
  logLevel?: string
  stage?: string
  message?: string
  detail?: string
  lineNo?: number
  createTime: string
}

export interface AnalysisTaskPageReqVO extends PageParam {
  taskStatus?: string
}

export interface AnalysisTaskCreateReqVO {
  taskName?: string
  uploadBatchId: RpglemaId
}

const baseUrl = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/analysis-tasks`

export const getAnalysisTaskPage = (projectId: RpglemaId, params: AnalysisTaskPageReqVO) =>
  request.get<PageResult<AnalysisTaskVO[]>>({ url: `${baseUrl(projectId)}/page`, params })

export const getAnalysisTask = (projectId: RpglemaId, taskId: RpglemaId) =>
  request.get<AnalysisTaskVO>({ url: `${baseUrl(projectId)}/${taskId}` })

export const getAnalysisTaskLogs = (projectId: RpglemaId, taskId: RpglemaId, params: PageParam) =>
  request.get<PageResult<AnalysisTaskLogVO[]>>({
    url: `${baseUrl(projectId)}/${taskId}/logs`,
    params
  })

export const createAnalysisTask = (projectId: RpglemaId, data: AnalysisTaskCreateReqVO) =>
  request.post<RpglemaId>({ url: baseUrl(projectId), data })

export const rerunAnalysisTask = (projectId: RpglemaId, taskId: RpglemaId) =>
  request.post<RpglemaId>({ url: `${baseUrl(projectId)}/${taskId}/rerun` })
