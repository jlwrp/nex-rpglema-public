import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface RiskSummary {
  taskId: RpglemaId; taskStatus: string; state: string; projectionVersion?: string
  riskCount?: number; criticalCount?: number; highCount?: number; mediumCount?: number; lowCount?: number
  pendingCount?: number; confirmedCount?: number; ignoredCount?: number; resolvedCount?: number
  riskScore?: number; riskDigest?: string
}
export interface RiskItem {
  referenceNames?: Record<string, string>;

  id: RpglemaId; taskId: RpglemaId; sourceFileId?: RpglemaId; ownerProgramId?: RpglemaId
  riskOrdinal: number; riskNo: string; riskCategory: string; riskLevel: string; effectiveLevel: string
  riskTitle: string; riskDescription: string; impact?: string; suggestion?: string
  evidenceType: string; evidenceId: RpglemaId; sourceLine?: number; confidence: string
  decisionStatus: 'PENDING' | 'CONFIRMED' | 'IGNORED' | 'RESOLVED'
  manualLevel?: string; manualRemark?: string; handledBy?: RpglemaId; handledTime?: string
}
export interface RiskDetail extends RiskItem { projectId: RpglemaId; statementText?: string }
export interface RiskQuery { taskId: RpglemaId; pageNo: number; pageSize: number; riskCategory?: string; riskLevel?: string; decisionStatus?: string; keyword?: string }
export interface RiskDecision { decisionStatus: 'CONFIRMED' | 'IGNORED' | 'RESOLVED'; manualLevel?: string; manualRemark?: string }
const base = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/risks`
export const getSummary = (projectId: RpglemaId, taskId: RpglemaId): Promise<RiskSummary> => request.get({ url: `${base(projectId)}/summary`, params: { taskId } })
export const getPage = (projectId: RpglemaId, params: RiskQuery): Promise<{ list: RiskItem[]; total: number }> => request.get({ url: `${base(projectId)}/page`, params })
export const getDetail = (projectId: RpglemaId, taskId: RpglemaId, candidateId: RpglemaId): Promise<RiskDetail> => request.get({ url: `${base(projectId)}/${candidateId}`, params: { taskId } })
export const handle = (projectId: RpglemaId, taskId: RpglemaId, candidateId: RpglemaId, data: RiskDecision): Promise<number> => request.put({ url: `${base(projectId)}/${candidateId}/decision`, params: { taskId }, data })
export const recalculate = (projectId: RpglemaId, taskId: RpglemaId): Promise<number> => request.post({ url: `${base(projectId)}/recalculate`, params: { taskId } })
