import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface FileStructureFacts {
  scope: string
  records: { name: string; line: number; description?: string; keywords: string[] }[]
  fields: {
    name: string
    recordFormat: string
    line: number
    length?: number
    scale?: number
    dataType?: string
    usage?: string
    conditional: boolean
    description?: string
    reference?: string
    keywords: string[]
  }[]
  bindings: { kind: string; value?: string; level?: string; line: number; endLine: number }[]
}
export interface FileStructureEntry {
  sourceFileId: string
  name: string
  path?: string
  type: string
  parserVersion: string
  state: string
  facts?: FileStructureFacts
  diagnostics: { code: string; line: number }[]
  truncated: boolean
}
export interface FileStructureResult {
  state: string
  files: FileStructureEntry[]
  truncated: boolean
}
export const getFileStructures = (projectId: RpglemaId, taskId: RpglemaId) =>
  request.get<FileStructureResult>({
    url: '/rpglema/projects/' + projectId + '/analysis-tasks/' + taskId + '/file-structures'
  })
