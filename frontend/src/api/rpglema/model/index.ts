import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
import type { DbFileRelationVO } from '@/api/rpglema/relation'

interface ModelBaseVO {
  referenceNames?: Record<string, string>
  id: RpglemaId
  projectId: RpglemaId
  taskId: RpglemaId
  sourceFileId: RpglemaId
  parseResultId: RpglemaId
  parserVersion?: string
  sourceChecksum?: string
  analysisSource?: string
}

export interface ProgramModelVO extends ModelBaseVO {
  uploadBatchId: RpglemaId
  programName: string
  programType?: string
  modelRole?: string
  analysisScope?: string
  sourceRelativePath?: string
  modelEvidence?: string
  lineCount?: number
  procedureCount?: number
  copyReferenceCount?: number
  outboundCallCount?: number
  fileAccessCount?: number
  sqlAccessCount?: number
  sourceParseStatus?: string
  projectionStatus?: string
  diagnosticCode?: string
  createTime: string
}

export interface ProcedureModelVO extends ModelBaseVO {
  programId: RpglemaId
  procedureName: string
  startLine?: number
  endLine?: number
}

export interface DdsDescriptionEvidence { kind: string; recordFormat?: string; values: string[]; raw: string; startLine: number; endLine: number }
export interface DbFileModelVO extends ModelBaseVO {
  fileDescription?: string
  descriptionStatus?: string
  recordDescriptions?: DdsDescriptionEvidence[]
  uploadBatchId: RpglemaId
  objectName: string
  objectType?: string
  lfAccessPathJson?: string
  fieldCount?: number
  keyFieldCount?: number
  sourceParseStatus?: string
  projectionStatus?: string
  diagnosticCode?: string
  createTime: string
}

export interface DbFieldModelVO extends ModelBaseVO {
  inheritanceStatus?: string
  metadataSources?: Record<string, string>
  inheritedDbFileId?: RpglemaId
  inheritedObjectName?: string
  inheritedFieldName?: string
  inheritedRecordFormat?: string
  inheritedSourceLine?: number
  inheritedEvidence?: DdsDescriptionEvidence[]
  fieldOrigin?: { kind: string; physicalFieldName: string; baseFiles: string[]; raw: string; startLine: number }
  columnHeadings?: string[]
  columnHeading?: string
  sourceComment?: string
  descriptionStatus?: string
  descriptionEvidence?: DdsDescriptionEvidence[]
  effectiveNote?: string
  canMaintainNote?: boolean
  noteOverridden?: boolean
  noteRevision?: number
  noteUpdatedAt?: string | number
  dataType?: string
  fieldText?: string
  recordFormat?: string
  dbFileId: RpglemaId
  fieldName: string
  fieldLength?: number
  fieldScale?: number
  keyFlag?: boolean
  keyDirection?: string
  keyOrdinal?: number
  ordinalPosition?: number
  sourceLine?: number
}

export interface ProgramModelPageReqVO extends PageParam {
  taskId: RpglemaId
  keyword?: string
  programType?: string
  modelRole?: string
  analysisScope?: string
  sourceRelativePath?: string
  modelEvidence?: string
}

export interface DbFileModelPageReqVO extends PageParam {
  taskId: RpglemaId
  keyword?: string
  objectType?: string
  lfAccessPathJson?: string
}

export interface DbStructureRow extends DbFileModelVO {
  associatedLfCount?: number
  resolvedBaseCount: number
  needsReview: boolean
  baseRelations: DbFileRelationVO[]
  accessKeys: DbFieldModelVO[]
}
export interface DbStructurePage {
  list: DbStructureRow[]
  total: number
  pfCount: number
  lfCount: number
  attentionCount: number
  relationsAvailable: boolean
}
export const getDbStructurePage = (projectId: RpglemaId, params: PageParam & {
  taskId: RpglemaId; view: 'PF' | 'LF' | 'ATTENTION'; keyword?: string; parentPfId?: RpglemaId
}) => request.get<DbStructurePage>({ url: `${baseUrl(projectId)}/db-structure/page`, params })

const baseUrl = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/models`

export const getProgramPage = (projectId: RpglemaId, params: ProgramModelPageReqVO) =>
  request.get<PageResult<ProgramModelVO[]>>({ url: `${baseUrl(projectId)}/programs/page`, params })

export const getProgram = (projectId: RpglemaId, programId: RpglemaId, taskId: RpglemaId) =>
  request.get<ProgramModelVO>({
    url: `${baseUrl(projectId)}/programs/${programId}`,
    params: { taskId }
  })

export type ProgramSection = 'PARAMETERS' | 'STRUCTURE' | 'FILES' | 'CALLS' | 'COPIES'
export interface ParameterDefinition {
  name: string; kind: string; dataType?: string; length?: number; lengthUnit?: string; scale?: number
  dimension?: number; dimensionExpression?: string; fromPosition?: number; toPosition?: number
  varying: boolean; likeName?: string; likeDs?: string; externalFile?: string; basedOn?: string
  status?: string; message?: string; options: string[]; fieldCount: number
  sourceFileId?: RpglemaId; sourcePath?: string; sourceChecksum?: string; startLine: number; endLine: number
}
export interface ProgramWorkbenchRow {
  declarationForm?: string; fileType?: string; fileDesignation?: string; fileAddition?: boolean; keyed?: boolean
  fileDevice?: string; declaredUsage?: string[]; usageStatus?: string
  ordinal?: number; level?: number; parameterDefinition?: ParameterDefinition
  key: string; name: string; kind: string; status: string
  sourcePath?: string; sourceFileId: RpglemaId; sourceChecksum?: string
  startLine?: number; endLine?: number; imported: boolean; occurrences: number; operations: string[]; opcode?: string; recordFormat?: string; operationCounts?: Record<string, number>
  targetSourceFileId?: RpglemaId; targetChecksum?: string; targetPath?: string
  targetProgramId?: RpglemaId; targetDbFileId?: RpglemaId; targetLine?: number
}
export interface ProgramWorkbenchPage {
  list: ProgramWorkbenchRow[]; total: number; unfilteredTotal: number
  counts: Record<string, number>; available: boolean; message?: string; parameterDefinition?: ParameterDefinition
}
export interface ProgramWorkbenchQuery extends PageParam {
  taskId: RpglemaId; kind: ProgramSection; keyword?: string; filter?: string
  groupKey?: string; sourceFileId?: RpglemaId
}
export const getProgramWorkbench = (projectId: RpglemaId, programId: RpglemaId, params: ProgramWorkbenchQuery) =>
  request.get<ProgramWorkbenchPage>({
    url: `${baseUrl(projectId)}/programs/${programId}/workbench/${params.kind === 'PARAMETERS' ? 'parameters' : params.kind === 'STRUCTURE' ? 'structure' : 'dependencies'}`, params
  })
export const getProgramSource = (projectId: RpglemaId, programId: RpglemaId,
  params: { taskId: RpglemaId; sourceFileId: RpglemaId; line: number; endLine: number }) =>
  request.get<import('@/api/rpglema/source').SourceContentVO>({ url: `${baseUrl(projectId)}/programs/${programId}/workbench/source`, params })

export const getProcedures = (projectId: RpglemaId, programId: RpglemaId, taskId: RpglemaId) =>
  request.get<ProcedureModelVO[]>({
    url: `${baseUrl(projectId)}/programs/${programId}/procedures`,
    params: { taskId }
  })

export const getDbFilePage = (projectId: RpglemaId, params: DbFileModelPageReqVO) =>
  request.get<PageResult<DbFileModelVO[]>>({ url: `${baseUrl(projectId)}/db-files/page`, params })

export const getDbFile = (projectId: RpglemaId, dbFileId: RpglemaId, taskId: RpglemaId) =>
  request.get<DbFileModelVO>({
    url: `${baseUrl(projectId)}/db-files/${dbFileId}`,
    params: { taskId }
  })

export const getDbFields = (
  projectId: RpglemaId,
  dbFileId: RpglemaId,
  params: PageParam & { taskId: RpglemaId; keyword?: string }
) =>
  request.get<PageResult<DbFieldModelVO[]>>({
    url: `${baseUrl(projectId)}/db-files/${dbFileId}/fields/page`,
    params
  })

export const saveFieldNote = (projectId: RpglemaId, dbFileId: RpglemaId, fieldId: RpglemaId,
  data: { taskId: RpglemaId; revision: number; reset: boolean; note?: string }) =>
  request.put<DbFieldModelVO>({ url: `${baseUrl(projectId)}/db-files/${dbFileId}/fields/${fieldId}/note`, data })
