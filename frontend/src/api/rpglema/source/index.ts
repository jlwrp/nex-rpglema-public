import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface UploadBatchVO {
  id: RpglemaId
  projectId: RpglemaId
  batchNo: string
  uploadType: 'ZIP' | 'DIRECTORY'
  originalFileName?: string
  fileCount: number
  totalSize: number
  uploadStatus: string
  createTime: string
}

export interface SourceFileVO {
  id: RpglemaId
  projectId: RpglemaId
  uploadBatchId: RpglemaId
  sourceVersionId?: RpglemaId
  relativePath: string
  fileName: string
  memberName?: string
  moduleName?: string
  sourceFileName?: string
  libraryName?: string
  fileType?: string
  manualFileType?: string
  encoding?: string
  fileSize: number
  lineCount?: number
  codeLineCount?: number
  commentLineCount?: number
  blankLineCount?: number
  parseStatus?: string
  parseMessage?: string
  checksum: string
  description?: string
  createTime: string
  updateTime: string
}

export interface SourceTreeNodeVO {
  key: string
  title: string
  directory: boolean
  sourceFileId?: RpglemaId
  relativePath: string
  fileType?: string
  children: SourceTreeNodeVO[]
}

export interface SourceContentVO {
  id: RpglemaId
  relativePath: string
  fileName: string
  fileType?: string
  encoding?: string
  lineCount: number
  lines: Array<{ lineNo: number; content: string }>
}

export interface SourceFilePageReqVO extends PageParam {
  keyword?: string
  fileType?: string
  parseStatus?: string
}

export interface SourceFileUpdateReqVO {
  manualFileType: string
  encoding?: string
  description?: string
}

const baseUrl = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/sources`
// Upload includes server-side validation and registration of every source file.
const sourceUploadTimeout = 5 * 60 * 1000

export const uploadZip = (projectId: RpglemaId, file: File) => {
  const data = new FormData()
  data.append('file', file)
  return request.post<UploadBatchVO>({
    url: `${baseUrl(projectId)}/upload-zip`,
    timeout: sourceUploadTimeout,
    data,
    headersType: 'multipart/form-data'
  })
}

export const uploadDirectory = (projectId: RpglemaId, files: File[]) => {
  const data = new FormData()
  files.forEach((file) => {
    data.append('files', file)
    data.append('relativePaths', file.webkitRelativePath || file.name)
  })
  return request.post<UploadBatchVO>({
    url: `${baseUrl(projectId)}/upload-directory`,
    timeout: sourceUploadTimeout,
    data,
    headersType: 'multipart/form-data'
  })
}

export const getSourceFilePage = (projectId: RpglemaId, params: SourceFilePageReqVO) =>
  request.get<PageResult<SourceFileVO[]>>({ url: `${baseUrl(projectId)}/page`, params })

export const getSourceTree = (projectId: RpglemaId) =>
  request.get<SourceTreeNodeVO[]>({ url: `${baseUrl(projectId)}/tree` })

export const getUploadBatches = (projectId: RpglemaId) =>
  request.get<UploadBatchVO[]>({ url: `${baseUrl(projectId)}/batches` })

export const getSourceFile = (projectId: RpglemaId, sourceFileId: RpglemaId) =>
  request.get<SourceFileVO>({ url: `${baseUrl(projectId)}/${sourceFileId}` })

export const getSourceContent = (
  projectId: RpglemaId,
  sourceFileId: RpglemaId,
  line = 1,
  endLine = 500
) =>
  request.get<SourceContentVO>({
    url: `${baseUrl(projectId)}/${sourceFileId}/content`,
    params: { line, endLine }
  })

export const updateSourceFile = (
  projectId: RpglemaId,
  sourceFileId: RpglemaId,
  data: SourceFileUpdateReqVO
) => request.put<boolean>({ url: `${baseUrl(projectId)}/${sourceFileId}`, data })

export const prepareMetadataVersion = (projectId: RpglemaId, sourceFileId: RpglemaId, data: SourceFileUpdateReqVO) =>
  request.post<RpglemaId>({ url: `/rpglema/projects/${projectId}/source-versions/metadata/${sourceFileId}`, data, timeout: 300000 })

export interface SourceVersionVO { id: RpglemaId; versionName: string; versionStatus: string; analysisBatchId?: RpglemaId }
export const getSourceVersions = (projectId: RpglemaId) => request.get<SourceVersionVO[]>({url: `/rpglema/projects/${projectId}/source-versions`})
