import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export type ReportType = 'SUMMARY' | 'CALL' | 'DATA_ACCESS' | 'FULL'
export type ReportFormat = 'MARKDOWN' | 'HTML'

export interface ReportVO {
  referenceNames?: Record<string, string>
  id: RpglemaId
  projectId: RpglemaId
  taskId: RpglemaId
  reportNo: string
  reportName: string
  reportType: ReportType
  rendererVersion?: string
  reportStatus: string
  projectCode?: string
  projectName?: string
  generatedBy?: RpglemaId
  generatedTime: string
  relationProjectionVersion?: string
  relationDigest?: string
  inputDigest?: string
  markdownBytes?: number
  markdownDigest?: string
  htmlBytes?: number
  htmlDigest?: string
  renderedEvidenceRows?: number
  formats: ReportFormat[]
}

export interface ReportContentVO {
  reportId: RpglemaId
  format: ReportFormat
  content: string
  digest: string
  generatedTime: string
}

export interface ReportComparisonVO {
  reportId: RpglemaId
  taskId: RpglemaId
  state: 'MATCHED' | 'CHANGED' | 'UNKNOWN'
  reason: string
  checkedTime: string
}

export interface ReportPageReqVO extends PageParam {
  taskId?: RpglemaId
  reportType?: ReportType | ''
  generatedTimeStart?: string
  generatedTimeEnd?: string
}

export interface ReportGenerateReqVO {
  taskId: RpglemaId
  reportName: string
  reportType: ReportType
}

const baseUrl = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/reports`

export const getReportPage = (projectId: RpglemaId, params: ReportPageReqVO) =>
  request.get<PageResult<ReportVO[]>>({ url: `${baseUrl(projectId)}/page`, params })

export const getReport = (projectId: RpglemaId, reportId: RpglemaId) =>
  request.get<ReportVO>({ url: `${baseUrl(projectId)}/${reportId}` })

export const compareReport = (projectId: RpglemaId, reportId: RpglemaId) =>
  request.get<ReportComparisonVO>({ url: `${baseUrl(projectId)}/${reportId}/comparison` })

export const getReportContent = (projectId: RpglemaId, reportId: RpglemaId, format: ReportFormat) =>
  request.get<ReportContentVO>({
    url: `${baseUrl(projectId)}/${reportId}/content`,
    params: { format }
  })

export const generateReport = (projectId: RpglemaId, data: ReportGenerateReqVO) =>
  request.post<RpglemaId>({ url: baseUrl(projectId), data })

export const downloadReport = (projectId: RpglemaId, reportId: RpglemaId, format: ReportFormat) =>
  request.download<Blob>({
    url: `${baseUrl(projectId)}/${reportId}/download`,
    params: { format }
  })
