import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
import type { SourceContentVO } from '@/api/rpglema/source'

export interface DependencyNode {
  key: string
  type: string
  objectId?: RpglemaId
  sourceFileId?: RpglemaId
  name: string
  sourcePath: string
  status?: string
}
export interface DependencyEdge {
  key: string
  source: string
  target: string
  type: string
  operation?: string
  status: string
  sourceFileId?: RpglemaId
  sourcePath: string
  sourceLine?: number
}
export interface DependencyResult {
  taskId: RpglemaId
  direction: string
  nodes: DependencyNode[]
  edges: DependencyEdge[]
  reaches: { nodeKey: string; distance: number; path: string[] }[]
  depthLimited: boolean
  nodeLimited: boolean
  edgeLimited: boolean
  cycleDetected: boolean
  warnings: string[]
}
export interface DependencySeed {
  sourcePath?: string
  key: string
  name: string
  direction: string
  nonce: number
}
const url = (project: RpglemaId) => `/rpglema/projects/${project}/dependencies`
export const getObjects = (
  project: RpglemaId,
  params: { taskId: RpglemaId; type: string; keyword: string; pageNo: number }
) => request.get<PageResult<DependencyNode[]>>({ url: `${url(project)}/objects`, params })
export const getDependencies = (
  project: RpglemaId,
  params: {
    taskId: RpglemaId
    rootKey: string
    direction: string
    depth: number
    nodeLimit: number
  }
) => request.get<DependencyResult>({ url: url(project), params })
export const getDependencySource = (
  project: RpglemaId,
  params: { taskId: RpglemaId; sourceFileId: RpglemaId; line: number }
) => request.get<SourceContentVO>({ url: `${url(project)}/source`, params })
