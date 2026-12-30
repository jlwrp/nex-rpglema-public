import type { LineageEvidence } from '@/api/rpglema/lineage'

export const factLabels: Record<string, string> = {
  ASSIGN: '赋值',
  COMPUTE: '计算',
  CONDITION: '条件判断',
  PARAM: '参数关联',
  OUTPUT: '返回输出',
  FILE_FIELD_USE: '字段使用',
  DATA_WRITE: '写入/更新/删除'
}
export const roleLabels: Record<string, string> = {
  DATA_FLOW: '显式数据流',
  CONTROL_USE: '条件使用',
  FIELD_USE: '字段使用',
  WRITE_SINK: '数据变更目标'
}
export const factShortHints: Record<string, string> = {
  ASSIGN: '赋值方式见原始语句',
  COMPUTE: '单个参与来源；完整公式见语句',
  CONDITION: '条件使用，不表示赋值',
  PARAM: '参数语法证据，需核对声明或调用',
  OUTPUT: '返回表达式，未追踪到调用方',
  FILE_FIELD_USE: '字段引用，不证明值的流向',
  DATA_WRITE: '数据变更目标，未细分字段值来源'
}
export const factHints: Record<string, string> = {
  ASSIGN: '记录该来源参与目标赋值；具体赋值方式以原始语句为准。',
  COMPUTE: '记录一个参与计算的来源；完整表达式及其他操作数见原始语句。',
  CONDITION: '记录数据参与条件判断，不表示数据被赋给条件或其他字段。',
  PARAM: '包含参数声明与调用实参证据；不推断跨程序的实参与形参绑定。',
  OUTPUT: '这里的输出指 RETURN 返回值，不是屏幕或打印输出，也不代表已追踪到调用方。',
  FILE_FIELD_USE: '记录限定名称或静态 SQL 中的字段引用；是否关联数据库模型需单独核对。',
  DATA_WRITE:
    '包含 WRITE、INSERT、UPDATE、DELETE、MERGE；仅证明操作了该目标，不代表已识别每个字段的值来源。'
}
export const operationLabels: Record<string, string> = {
  WRITE: '写入',
  INSERT: '新增',
  UPDATE: '更新',
  DELETE: '删除',
  MERGE: '合并'
}
export const factLabel = (row: LineageEvidence) =>
  row.relationType === 'DATA_WRITE'
    ? operationLabels[row.operation || ''] || '数据变更'
    : factLabels[row.relationType] || row.relationType
const sourceLabel = (row: LineageEvidence) =>
  row.sourceKind === 'LITERAL' ? '常量（值见原始语句）' : row.sourceName || '未记录来源'
export function usageText(row: LineageEvidence): string {
  const source = sourceLabel(row),
    target = row.targetName || '未记录目标'
  switch (row.relationType) {
    case 'ASSIGN':
      return `${source} 参与对 ${target} 的赋值`
    case 'COMPUTE':
      return `${source} 参与计算，结果用于 ${target}`
    case 'CONDITION':
      return `${source} 用于第 ${row.startLine} 行的条件判断`
    case 'PARAM': {
      const argument = row.targetKind === 'CALL_ARGUMENT' && /^(.*)\.ARG\.(\d+)$/.exec(target)
      if (argument) return `${source} 用于 ${argument[1]} 的第 ${argument[2]} 个实参位置`
      const declaration = /^(.*)\.PARAM\.(.+)$/.exec(target)
      if (declaration) return `${declaration[1]} 的参数声明涉及 ${source}`
      return `参数关联：${source} 与 ${target}`
    }
    case 'OUTPUT':
      return `${source} 参与 ${target.replace(/\.RETURN$/, '')} 的返回输出`
    case 'FILE_FIELD_USE':
      return `引用 ${row.sourceName || '未记录限定对象'}.${target}`
    case 'DATA_WRITE':
      return `${operationLabels[row.operation || ''] || '数据变更'}操作的目标：${target}`
    default:
      return `${source}；涉及目标 ${target}`
  }
}
export function databaseText(row: LineageEvidence): string {
  if (!row.resolutionStatus) return '不涉及数据库对象匹配'
  if (row.resolutionStatus === 'RESOLVED') return '已唯一关联'
  if (row.resolutionStatus === 'UNRESOLVED') return '未找到匹配对象'
  if (row.resolutionStatus === 'AMBIGUOUS') return `有 ${row.candidateCount} 个候选，待核对`
  return '关联状态待核对'
}
