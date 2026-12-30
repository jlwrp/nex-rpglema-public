import type { AnalysisTaskVO } from '@/api/rpglema/analysis'

export const workspaceSections = [
  'overview',
  'source',
  'analysis',
  'program-models',
  'database-models',
  'file-structures',
  'relations',
  'lineage',
  'graph',
  'business-rules',
  'risks',
  'planning',
  'reports',
  'ai',
  'settings',
  'members'
] as const
export type WorkspaceSection = (typeof workspaceSections)[number]

export const workspaceId = (value: unknown): string | undefined => {
  if (typeof value !== 'string' || !/^[1-9]\d{0,18}$/.test(value)) return undefined
  return BigInt(value) <= 9223372036854775807n ? value : undefined
}
export const workspaceSection = (value: unknown): WorkspaceSection =>
  typeof value === 'string' && workspaceSections.includes(value as WorkspaceSection)
    ? (value as WorkspaceSection)
    : 'overview'

export const taskInputLabel = (task?: AnalysisTaskVO): string => {
  if (!task) return '尚未选择分析任务'
  if (task.inputType === 'SOURCE_VERSION' && task.sourceVersionName)
    return `绑定源码 ${task.sourceVersionName}`
  if (task.inputType === 'LEGACY_BATCH') return '历史上传批次（未版本化）'
  return '输入版本待核对'
}
export const taskStatusLabel = (status?: string): string =>
  ({
    PENDING: '待处理',
    RUNNING: '运行中',
    SUCCESS: '成功',
    PARTIAL: '部分完成',
    FAILED: '失败'
  })[status || ''] || '未选择任务'
