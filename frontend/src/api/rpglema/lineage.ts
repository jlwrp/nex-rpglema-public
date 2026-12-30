import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface LineageSummary {
  referenceNames?: Record<string, string>

  taskId: RpglemaId
  taskStatus: string
  state: 'AVAILABLE' | 'TASK_NOT_USABLE' | 'NOT_PUBLISHED' | 'UNSUPPORTED_VERSION'
  projectionVersion?: string
  semanticSnapshotCount?: number
  assignCount?: number
  computeCount?: number
  conditionCount?: number
  paramCount?: number
  outputCount?: number
  fieldUseCount?: number
  dataWriteCount?: number
  totalEvidenceCount?: number
  lineageDigest?: string
}
export interface LineageEvidence {
  referenceNames?: Record<string, string>

  id: RpglemaId
  taskId: RpglemaId
  sourceFileId: RpglemaId
  semanticSnapshotId: RpglemaId
  factOrdinal: number
  ownerProgramId: RpglemaId
  ownerProgramName?: string
  ownerProcedureId?: RpglemaId
  relationType: string
  edgeRole: string
  traversableFlag: boolean
  sourceKind?: string
  sourceName?: string
  targetKind?: string
  targetName?: string
  resolvedDbFileId?: RpglemaId
  resolvedDbFileName?: string
  resolvedDbFieldId?: RpglemaId
  resolvedDbFieldName?: string
  resolutionStatus?: string
  candidateCount: number
  operation?: string
  resolutionReasonCode?: string
  resolutionExplanation?: string
  startLine: number
  endLine: number
}
export interface LineageDetail extends LineageEvidence {
  projectId: RpglemaId
  uploadBatchId: RpglemaId
  parseResultId: RpglemaId
  semanticVersion: string
  sourceChecksum: string
  expressionText?: string
  statementText?: string
  expressionTruncated: boolean
  statementTruncated: boolean
  expressionOriginalBytes: number
  statementOriginalBytes: number
  evidenceSource: string
  certainty: string
}
export interface LineageQuery {
  taskId: RpglemaId
  pageNo: number
  pageSize: number
  name?: string
  sourceFileId?: RpglemaId
  ownerProgramId?: RpglemaId
  resolvedDbFileId?: RpglemaId
  resolvedDbFieldId?: RpglemaId
  relationType?: string
  edgeRole?: string
  resolutionStatus?: string
}
const base = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/lineage`
export const getSummary = (projectId: RpglemaId, taskId: RpglemaId): Promise<LineageSummary> =>
  request.get({ url: `${base(projectId)}/summary`, params: { taskId } })
export const getPage = (
  projectId: RpglemaId,
  params: LineageQuery
): Promise<{ list: LineageEvidence[]; total: number }> =>
  request.get({ url: `${base(projectId)}/evidence/page`, params })
export const getDetail = (
  projectId: RpglemaId,
  taskId: RpglemaId,
  id: RpglemaId
): Promise<LineageDetail> =>
  request.get({ url: `${base(projectId)}/evidence/${id}`, params: { taskId } })
