import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface BusinessRuleSummary {
  taskId: RpglemaId
  taskStatus: string
  state: 'AVAILABLE' | 'TASK_NOT_USABLE' | 'NOT_PUBLISHED' | 'UNSUPPORTED_VERSION'
  projectionVersion?: string
  candidateCount?: number
  pendingCount?: number
  confirmedCount?: number
  rejectedCount?: number
  ruleDigest?: string
}
export interface BusinessRule {
  referenceNames?: Record<string, string>;

  id: RpglemaId
  taskId: RpglemaId
  sourceFileId: RpglemaId
  ownerProgramId: RpglemaId
  ownerProcedureId?: RpglemaId
  ruleOrdinal: number
  ruleNo: string
  ruleType: string
  ruleTitle: string
  ruleSummary: string
  relatedFields?: string
  relatedObjects?: string
  startLine: number
  endLine: number
  certainty: string
  decisionStatus: 'PENDING' | 'CONFIRMED' | 'REJECTED'
  manualTitle?: string
  manualSummary?: string
  manualRemark?: string
  decidedBy?: RpglemaId
  decidedTime?: string
}
export interface BusinessRuleDetail extends BusinessRule {
  projectId: RpglemaId
  lineageManifestId: RpglemaId
  lineageEvidenceId: RpglemaId
  conditionText?: string
  statementText?: string
  evidenceSource: string
}
export interface BusinessRuleQuery {
  taskId: RpglemaId
  pageNo: number
  pageSize: number
  ownerProgramId?: RpglemaId
  ruleType?: string
  certainty?: string
  keyword?: string
}
export interface BusinessRuleDecision {
  decisionStatus: 'CONFIRMED' | 'REJECTED'
  manualTitle?: string
  manualSummary?: string
  manualRemark?: string
}
const base = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/business-rules`
export const getSummary = (projectId: RpglemaId, taskId: RpglemaId): Promise<BusinessRuleSummary> =>
  request.get({ url: `${base(projectId)}/summary`, params: { taskId } })
export const getPage = (
  projectId: RpglemaId,
  params: BusinessRuleQuery
): Promise<{ list: BusinessRule[]; total: number }> =>
  request.get({ url: `${base(projectId)}/page`, params })
export const getDetail = (
  projectId: RpglemaId,
  taskId: RpglemaId,
  candidateId: RpglemaId
): Promise<BusinessRuleDetail> =>
  request.get({ url: `${base(projectId)}/${candidateId}`, params: { taskId } })
export const decide = (
  projectId: RpglemaId,
  taskId: RpglemaId,
  candidateId: RpglemaId,
  data: BusinessRuleDecision
) => request.put({ url: `${base(projectId)}/${candidateId}/decision`, params: { taskId }, data })
