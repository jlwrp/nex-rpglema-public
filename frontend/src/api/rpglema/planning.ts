import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'

export interface MigrationItem { id: RpglemaId; suggestionNo: string; sourceType: string; sourceId: RpglemaId; sourceName: string; targetLayer: string; targetPackage?: string; targetClassName?: string; targetMethodName?: string; suggestionContent: string; codeSnippet?: string; riskNote?: string; confidence: string; confirmStatus: string; manualRemark?: string }
export interface TestItem { id: RpglemaId; caseNo: string; caseName: string; caseType: string; priority: string; testObjective: string; precondition?: string; inputData?: string; testSteps: string; expectedResult: string; sourceBasis: string; confidence: string; confirmStatus: string; manualRemark?: string }
export interface RoadmapStage { id: RpglemaId; stageNo: number; stageName: string; stageGoal: string; stageStatus: string; priority: string; expectedOutput: string; acceptanceCriteria: string; confirmStatus: string; manualRemark?: string }
export interface RoadmapItem { id: RpglemaId; stageId: RpglemaId; itemNo: string; itemType: string; itemCategory: string; itemRefId?: RpglemaId; itemName: string; itemDescription?: string; priority: string; reason: string; manualRemark?: string }
export interface PlanningSnapshot { taskId: RpglemaId; migrations: MigrationItem[]; tests: TestItem[]; stages: RoadmapStage[]; items: RoadmapItem[] }
export interface PlanningPageQuery { taskId: RpglemaId; pageNo: number; pageSize: number }
export interface GenerationOutcome { migrationCount: number; testCount: number; roadmapStageCount: number; roadmapItemCount: number }
export interface ObjectTag { id: RpglemaId; taskId: RpglemaId; objectType: string; objectId?: RpglemaId; objectName: string; tagType: string; tagValue?: string; remark?: string }
export type ObjectTagSave = Omit<ObjectTag, 'id'>

const base = (projectId: RpglemaId) => `/rpglema/projects/${projectId}/planning`
export const getSnapshot = (projectId: RpglemaId, taskId: RpglemaId): Promise<PlanningSnapshot> => request.get({ url: `${base(projectId)}/snapshot`, params: { taskId } })
export const getMigrationPage = (projectId: RpglemaId, params: PlanningPageQuery): Promise<{ list: MigrationItem[]; total: number }> => request.get({ url: `${base(projectId)}/migrations/page`, params })
export const getTestPage = (projectId: RpglemaId, params: PlanningPageQuery): Promise<{ list: TestItem[]; total: number }> => request.get({ url: `${base(projectId)}/tests/page`, params })
export const getItemPage = (projectId: RpglemaId, params: PlanningPageQuery): Promise<{ list: RoadmapItem[]; total: number }> => request.get({ url: `${base(projectId)}/items/page`, params })
export const generate = (projectId: RpglemaId, taskId: RpglemaId, basePackage?: string): Promise<GenerationOutcome> => request.post({ url: `${base(projectId)}/generate`, data: { taskId, basePackage: basePackage?.trim() || undefined } })
export const getTags = (projectId: RpglemaId, params: PlanningPageQuery): Promise<{ list: ObjectTag[]; total: number }> => request.get({ url: `${base(projectId)}/tags`, params })
export const createTag = (projectId: RpglemaId, data: ObjectTagSave): Promise<RpglemaId> => request.post({ url: `${base(projectId)}/tags`, data })
export const updateTag = (projectId: RpglemaId, id: RpglemaId, data: ObjectTagSave): Promise<boolean> => request.put({ url: `${base(projectId)}/tags/${id}`, data })
export const deleteTag = (projectId: RpglemaId, id: RpglemaId): Promise<boolean> => request.delete({ url: `${base(projectId)}/tags/${id}` })
export const confirmMigration = (projectId: RpglemaId, id: RpglemaId, confirmStatus: 'CONFIRMED' | 'IGNORED'): Promise<boolean> => request.put({ url: `${base(projectId)}/migrations/${id}/confirmation`, data: { confirmStatus } })
export const updateMigration = (projectId: RpglemaId, id: RpglemaId, data: Partial<MigrationItem>): Promise<boolean> => request.put({ url: `${base(projectId)}/migrations/${id}`, data })
export const confirmTest = (projectId: RpglemaId, id: RpglemaId, confirmStatus: 'CONFIRMED' | 'IGNORED'): Promise<boolean> => request.put({ url: `${base(projectId)}/tests/${id}/confirmation`, data: { confirmStatus } })
export const updateTest = (projectId: RpglemaId, id: RpglemaId, data: Partial<TestItem>): Promise<boolean> => request.put({ url: `${base(projectId)}/tests/${id}`, data })
export const updateStage = (projectId: RpglemaId, id: RpglemaId, data: Partial<RoadmapStage>): Promise<boolean> => request.put({ url: `${base(projectId)}/stages/${id}`, data })
export const updateItem = (projectId: RpglemaId, id: RpglemaId, data: Partial<RoadmapItem>): Promise<boolean> => request.put({ url: `${base(projectId)}/items/${id}`, data })
