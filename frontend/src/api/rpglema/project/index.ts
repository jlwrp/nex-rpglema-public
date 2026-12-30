import request from '@/config/axios'

export type RpglemaId = string

export interface ProjectPermission {
  canEdit: boolean
  canUpload: boolean
  canAnalyze: boolean
  canConfirm: boolean
  canExportReport: boolean
}

export interface ProjectVO {
  id: RpglemaId
  projectCode: string
  projectName: string
  systemName?: string
  subsystemName?: string
  sourceOrigin?: string
  defaultEncoding?: string
  projectStatus: string
  latestTaskId?: RpglemaId
  latestAnalysisTime?: string
  completenessScore?: number
  createTime: string
}

export interface ProjectDetailVO extends ProjectVO {
  description?: string
  basePackage?: string
  remark?: string
  permission: ProjectPermission
}

export interface ProjectSaveReqVO {
  projectCode: string
  projectName: string
  systemName?: string
  subsystemName?: string
  description?: string
  sourceOrigin?: string
  defaultEncoding?: string
  basePackage?: string
  remark?: string
}

export interface ProjectPageReqVO extends PageParam {
  keyword?: string
  projectStatus?: string
  sourceOrigin?: string
}

export interface ProjectMemberVO {
  id: RpglemaId
  userId: RpglemaId
  nickname: string
  projectRole: 'PROJECT_OWNER' | 'VIEWER'
  enabled: boolean
  remark?: string
}

export interface ProjectMemberSaveReqVO {
  userId: RpglemaId
  projectRole: 'PROJECT_OWNER' | 'VIEWER'
  enabled: boolean
  remark?: string
}

export const getProjectPage = (params: ProjectPageReqVO) =>
  request.get<PageResult<ProjectVO[]>>({ url: '/rpglema/projects/page', params })

export const getProject = (id: RpglemaId) =>
  request.get<ProjectDetailVO>({ url: `/rpglema/projects/${id}` })

export const createProject = (data: ProjectSaveReqVO) =>
  request.post<RpglemaId>({ url: '/rpglema/projects', data })

export const updateProject = (id: RpglemaId, data: ProjectSaveReqVO) =>
  request.put<boolean>({ url: `/rpglema/projects/${id}`, data })

export const deleteProject = (id: RpglemaId) =>
  request.delete<boolean>({ url: `/rpglema/projects/${id}` })

export const getProjectMembers = (projectId: RpglemaId) =>
  request.get<ProjectMemberVO[]>({ url: `/rpglema/projects/${projectId}/members` })

export const saveProjectMember = (projectId: RpglemaId, data: ProjectMemberSaveReqVO) =>
  request.post<RpglemaId>({ url: `/rpglema/projects/${projectId}/members`, data })

export const deleteProjectMember = (projectId: RpglemaId, memberId: RpglemaId) =>
  request.delete<boolean>({ url: `/rpglema/projects/${projectId}/members/${memberId}` })
