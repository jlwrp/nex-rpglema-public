<template>
  <el-table :data="rows" stripe row-key="id" empty-text="当前范围没有 LF" :aria-label="label">
    <el-table-column label="LF · 逻辑文件" min-width="200">
      <template #default="{ row }">
        <el-button link type="primary" class="lf-name" @click="emit('open', row)">{{ row.objectName }}</el-button>
        <div>{{ row.fileDescription || (row.descriptionStatus === 'PARSED' ? '未声明记录 TEXT' : '历史未解析') }}</div>
        <div class="source-path" :title="row.referenceNames?.sourceFileId">{{ row.referenceNames?.sourceFileId || '源码路径未提供' }}</div>
      </template>
    </el-table-column>
    <el-table-column label="访问键（按顺序）" min-width="230">
      <template #default="{ row }">
        <div v-if="row.accessKeys.length">
          <div v-for="group in keyGroups(row)" :key="group.format" class="key-group">
            <small class="format-label">{{ group.format || '记录格式未提供' }}</small>
            <div class="key-list"><span v-for="(key, index) in group.keys" :key="String(key.id)" :title="`源码行 ${key.sourceLine || '-'} · ${key.keyDirection || '方向未知'}`">
              <small>{{ key.keyOrdinal ?? index + 1 }}</small> {{ key.fieldName }}<small v-if="key.columnHeading"> · {{ key.columnHeading }}</small> <b>{{ key.keyDirection === 'DESC' ? '↓' : key.keyDirection === 'ASC' ? '↑' : '?' }}</b>
            </span></div>
          </div>
        </div>
        <span v-else class="muted">{{ row.keyFieldCount ? `详情中有 ${row.keyFieldCount} 个访问键` : path(row) ? '无访问键' : '快照未提供访问键' }}</span>
      </template>
    </el-table-column>
    <el-table-column label="基础 PF" min-width="210">
      <template #default="{ row }">
        <div v-for="base in row.baseRelations" :key="String(base.id)" class="base-file">
          <el-button v-if="base.resolutionStatus === 'RESOLVED' && base.targetDbFileId && base.referenceNames?.targetDbFileId" link type="primary" @click="emit('open', { id: base.targetDbFileId })">
            {{ base.referenceNames.targetDbFileId }}
          </el-button>
          <span v-else>{{ base.referenceName }} <el-tag size="small" type="warning">{{ base.resolutionStatus === 'AMBIGUOUS' ? `歧义 · ${base.candidateCount ?? '?'} 个候选` : '未关联' }}</el-tag></span>
          <small class="muted"> 行 {{ base.sourceLine ?? '-' }}</small>
        </div>
        <span v-if="!row.baseRelations.length" class="muted">未提供关联证据</span>
      </template>
    </el-table-column>
    <el-table-column label="访问特性" min-width="175">
      <template #default="{ row }">
        <div class="feature-tags" v-if="path(row)">
          <el-tag size="small" :type="path(row)?.uniqueState === 'DECLARED' ? 'primary' : 'info'">{{ path(row)?.uniqueState === 'DECLARED' ? 'UNIQUE 声明' : path(row)?.uniqueState === 'NOT_DECLARED' ? '未声明 UNIQUE' : '唯一性未知' }}</el-tag>
          <el-tag size="small" :type="path(row)?.filteringState === 'PRESENT' ? 'warning' : 'info'">{{ path(row)?.filteringState === 'PRESENT' ? `${path(row)?.filters?.length || 0} 条筛选` : path(row)?.filteringState === 'NONE' ? '无记录筛选' : '筛选状态未知' }}</el-tag>
          <el-tag v-if="path(row)?.dynamicSelection" size="small" type="warning">DYNSLT</el-tag>
        </div>
        <span v-else class="muted">历史快照未提供</span>
        <div v-if="baseCount(row) > 1" class="multi-base">多基础文件 · {{ row.resolvedBaseCount }}/{{ baseCount(row) }} 个已关联</div>
      </template>
    </el-table-column>
    <el-table-column label="关联状态" width="120">
      <template #default="{ row }"><el-tag :type="row.needsReview ? 'warning' : 'success'">{{ row.needsReview ? '待核对' : '已关联' }}</el-tag></template>
    </el-table-column>
    <el-table-column label="操作" width="90" fixed="right">
      <template #default="{ row }"><el-button link type="primary" @click="emit('open', row)">访问路径</el-button></template>
    </el-table-column>
  </el-table>
</template>
<script setup lang="ts">
import type { DbStructureRow, DbFieldModelVO } from '@/api/rpglema/model'
import type { RpglemaId } from '@/api/rpglema/project'
defineProps<{ rows: DbStructureRow[]; label?: string }>()
const emit = defineEmits<{ open: [model: { id: RpglemaId }] }>()
const baseCount = (row: DbStructureRow) => new Set(row.baseRelations.map(base => base.referenceName)).size
const keyGroups = (row: DbStructureRow) => {
  const groups = new Map<string, DbFieldModelVO[]>()
  row.accessKeys.forEach(key => {
    const format = key.recordFormat || ''
    if (!groups.has(format)) groups.set(format, [])
    groups.get(format)!.push(key)
  })
  return Array.from(groups, ([format, keys]) => ({ format, keys }))
}
interface Path { uniqueState?: string; filteringState?: string; dynamicSelection?: boolean; filters?: unknown[] }
const pathCache = new WeakMap<DbStructureRow, Path | undefined>()
const path = (row: DbStructureRow) => {
  if (pathCache.has(row)) return pathCache.get(row)
  let value: Path | undefined
  try { value = row.lfAccessPathJson ? JSON.parse(row.lfAccessPathJson) : undefined } catch { value = undefined }
  pathCache.set(row, value)
  return value
}
</script>
<style scoped>
.lf-name { font-weight: 600; font-size: 14px; }
.source-path { color: var(--el-text-color-secondary); font-size: 12px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.key-list, .feature-tags { display: flex; flex-wrap: wrap; gap: 5px; }
.key-group + .key-group { margin-top: 6px; }
.format-label { display: block; margin-bottom: 3px; color: var(--el-text-color-secondary); font-size: 11px; }
.key-list span { background: var(--el-fill-color-light); border-radius: 4px; padding: 2px 6px; font-size: 12px; }
.key-list small { color: var(--el-text-color-secondary); }
.base-file + .base-file { margin-top: 4px; }
.multi-base { margin-top: 5px; color: var(--el-color-primary); font-size: 12px; }
</style>
