import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
export interface GraphNode { key: string; type: string; objectId?: RpglemaId; name: string; subtype?: string }
export interface GraphEdge { key: string; source: string; target: string; type: string; label?: string; resolutionStatus: string }
export interface GraphResult { taskId: RpglemaId; nodes: GraphNode[]; edges: GraphEdge[]; truncated: boolean; depth: number; nodeLimit: number }
export const getGraph = (projectId: RpglemaId, params: { taskId: RpglemaId; graphType?: string; direction?: string; rootType?: string; rootId?: RpglemaId; depth?: number; nodeLimit?: number }): Promise<GraphResult> => request.get({ url: `/rpglema/projects/${projectId}/graph`, params })
