import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

interface RelationBaseVO {
  referenceNames?: Record<string, string>
  id: RpglemaId
  projectId: RpglemaId
  taskId: RpglemaId
  sourceFileId: RpglemaId
  uploadBatchId: RpglemaId
  parseResultId: RpglemaId
  parserVersion?: string
  sourceChecksum?: string
  factOrdinal?: number
  sourceLine?: number
  resolutionStatus?: string
  candidateCount?: number
  analysisSource?: string
  createTime: string
}

export interface CopyRelationVO extends RelationBaseVO {
  ownerProgramId?: RpglemaId
  referenceName: string
  qualifiedName?: string
  targetSourceFileId?: RpglemaId
  targetParseResultId?: RpglemaId
  targetSourceChecksum?: string
}

export interface CallRelationVO extends RelationBaseVO {
  callerProgramId?: RpglemaId
  callerProcedureId?: RpglemaId
  callName: string
  externalName?: string
  externalBinding?: string
  prototypeLine?: number
  prototypeSourcePath?: string
  callCategory?: string
  callType?: string
  targetKind?: string
  targetProgramId?: RpglemaId
  targetProcedureId?: RpglemaId
  targetSourceFileId?: RpglemaId
}

export interface FileAccessRelationVO extends RelationBaseVO {
  callerProgramId?: RpglemaId
  callerProcedureId?: RpglemaId
  objectName: string
  accessType?: string
  operation?: string
  targetDbFileId?: RpglemaId
  targetSourceFileId?: RpglemaId
}

export interface DbFileRelationVO extends RelationBaseVO {
  sourceDbFileId?: RpglemaId
  referenceName: string
  relationType?: string
  targetDbFileId?: RpglemaId
  targetSourceFileId?: RpglemaId
}

export interface RelationPageReqVO extends PageParam {
  taskId: RpglemaId
  sourceFileId?: RpglemaId
  ownerProgramId?: RpglemaId
  name?: string
  relationType?: string
  callType?: string
  accessType?: string
  resolutionStatus?: string
}

const baseUrl = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/relations`

const getPage = <T>(projectId: RpglemaId, path: string, params: RelationPageReqVO) =>
  request.get<PageResult<T[]>>({ url: `${baseUrl(projectId)}/${path}/page`, params })

export const getCopyPage = (projectId: RpglemaId, params: RelationPageReqVO) =>
  getPage<CopyRelationVO>(projectId, 'copies', params)

export const getCallPage = (projectId: RpglemaId, params: RelationPageReqVO) =>
  getPage<CallRelationVO>(projectId, 'calls', params)

export const getFileAccessPage = (projectId: RpglemaId, params: RelationPageReqVO) =>
  getPage<FileAccessRelationVO>(projectId, 'file-accesses', params)

export const getDbFileRelationPage = (projectId: RpglemaId, params: RelationPageReqVO) =>
  getPage<DbFileRelationVO>(projectId, 'db-files', params)
