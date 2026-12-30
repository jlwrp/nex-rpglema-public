import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
export interface ProjectOverview { projectId: RpglemaId; taskId: RpglemaId; taskStatus: string; completenessScore?: number; riskScore?: number; programCount: number; dbFileCount: number; callCount: number; fileAccessCount: number; ruleCount: number; riskCount: number; migrationCount: number; testCount: number; roadmapStageCount: number; roadmapItemCount: number; aiAttemptCount: number }
export interface WorkbenchProject { id: RpglemaId; projectCode: string; projectName: string; projectStatus: string; latestTaskId?: RpglemaId; latestAnalysisTime?: string; completenessScore?: number; riskScore?: number }
export interface WorkbenchOverview { projectCount: number; analyzingProjectCount: number; failedProjectCount: number; readyProjectCount: number; recentProjects: WorkbenchProject[] }
export const getWorkbenchOverview = (): Promise<WorkbenchOverview> => request.get({ url: '/rpglema/workbench/overview' })
export const getProjectOverview = (projectId: RpglemaId, taskId: RpglemaId): Promise<ProjectOverview> => request.get({ url: `/rpglema/projects/${projectId}/overview`, params: { taskId } })
