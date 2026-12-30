<template>
  <section
    ref="rootElement"
    class="program-workbench"
    v-loading="navigating"
    @keydown.esc.stop="closeInspector"
  >
    <header class="program-heading">
      <div>
        <el-button link @click="backProgram"
          >← {{ navigation.length ? '返回上级程序' : '返回程序列表' }}</el-button
        >
        <h2
          >{{ program.programName }}
          <el-tag size="small" type="info">{{ program.programType }}</el-tag></h2
        >
        <p class="muted"
          >{{ program.sourceRelativePath || '源路径未记录' }} ·
          {{ taskName || '当前选定分析任务' }}</p
        >
      </div>
      <div>
        <el-button
          v-if="canReadRelations"
          @click="
            emit('explore', {
              key: `PROGRAM:${program.id}`,
              name: program.programName,
              sourcePath: program.sourceRelativePath,
              direction: 'FORWARD',
              nonce: Date.now()
            })
          "
          >查看依赖</el-button
        >
        <el-button
          v-if="canReadRelations"
          @click="
            emit('explore', {
              key: `PROGRAM:${program.id}`,
              name: program.programName,
              sourcePath: program.sourceRelativePath,
              direction: 'REVERSE',
              nonce: Date.now()
            })
          "
          >查看影响</el-button
        >
        <el-button v-if="canViewSource" @click="openProgramSource">查看完整源码</el-button>
      </div>
    </header>
    <el-alert
      v-if="taskStatus === 'PARTIAL'"
      type="warning"
      :closable="false"
      title="当前任务部分完成，以下静态分析结果可能不完整。"
    />
    <el-alert
      v-if="program.analysisScope === 'IDENTIFICATION_ONLY'"
      :closable="false"
      title="此资产仅识别符号；调用、文件读写及业务语义未分析。"
    />
    <div class="program-metrics">
      <button type="button" @click="selectSection('PARAMETERS')"
        ><span>入口参数</span><strong>{{ metric('PARAMETERS', 'parameters') }}</strong></button
      >
      <button type="button" @click="selectSection('STRUCTURE', 'SUBROUTINE')"
        ><span>本源子例程</span><strong>{{ metric('STRUCTURE', 'subroutines') }}</strong></button
      >
      <button type="button" @click="selectSection('STRUCTURE', 'PROCEDURE')"
        ><span>本源过程 / 符号</span
        ><strong>{{ metric('STRUCTURE', 'procedures') }}</strong></button
      >
      <button type="button" :disabled="!canReadRelations" @click="selectSection('FILES')"
        ><span>声明引用文件</span><strong>{{ sectionMetric('FILES') }}</strong></button
      >
      <button type="button" :disabled="!canReadRelations" @click="selectSection('CALLS')"
        ><span>已识别外部调用目标</span
        ><strong>{{ metric('CALLS', 'externalTargets') }}</strong></button
      >
      <button type="button" :disabled="!canReadRelations" @click="selectSection('COPIES')"
        ><span>直接 COPY 成员</span
        ><strong>{{ metric('COPIES', 'resolvedTargets') }}</strong></button
      >
    </div>
    <details class="analysis-details"
      ><summary>分析依据</summary>
      <p
        >资产角色：{{ program.modelRole }} · 识别依据：{{ program.modelEvidence }} · 版本：{{
          program.parserVersion
        }}</p
      >
      <p
        >解析状态：{{ program.sourceParseStatus }} · 投影状态：{{ program.projectionStatus }} ·
        诊断：{{ program.diagnosticCode || '无' }}</p
      >
      <p>源码校验和：{{ program.sourceChecksum }}</p
      ><p
        >程序 ID：{{ program.id }} · 任务 ID：{{ taskId }} · 解析结果 ID：{{
          program.parseResultId
        }}</p
      >
    </details>
    <el-tabs v-model="activeTab" @tab-change="tabChanged">
      <el-tab-pane label="总览" name="OVERVIEW" />
      <el-tab-pane label="入口参数" name="PARAMETERS" />
      <el-tab-pane label="子例程与过程" name="STRUCTURE" />
      <el-tab-pane label="引用文件" name="FILES" :disabled="!canReadRelations" />
      <el-tab-pane label="调用程序" name="CALLS" :disabled="!canReadRelations" />
      <el-tab-pane label="COPY 引用" name="COPIES" :disabled="!canReadRelations" />
    </el-tabs>
    <div
      class="workbench-layout"
      :class="{ 'has-inspector': inspector, 'reading-expanded': expanded }"
    >
      <main>
        <div v-if="activeTab === 'OVERVIEW'" class="overview-grid">
          <section
            v-for="kind in visibleSections"
            :key="kind"
            class="overview-section"
            v-loading="!summaries[kind] && sections[kind].loading"
          >
            <div class="section-heading"
              ><h3>{{ labels[kind] }}</h3
              ><el-button link type="primary" @click="selectSection(kind)"
                >查看全部 →</el-button
              ></div
            >
            <p v-if="!summaries[kind] && sections[kind].error" class="failure"
              >加载失败
              <el-button link type="primary" @click="loadSection(kind)">重试</el-button></p
            >
            <p v-else-if="summaries[kind]?.message" class="muted">{{ summaries[kind]?.message }}</p>
            <div
              v-for="row in summaries[kind]?.list.slice(0, 5) || []"
              :key="row.key"
              class="preview-row"
            >
              <el-button link type="primary" @click="inspectRow(row, kind)">{{
                row.name
              }}</el-button>
              <span class="muted">{{
                kind === 'PARAMETERS'
                  ? parameterType(row.parameterDefinition)
                  : kind === 'STRUCTURE'
                    ? kindLabel(row.kind)
                    : row.operations.join(' / ') || statusLabel(row.status)
              }}</span>
            </div>
            <p
              v-if="
                !sections[kind].loading &&
                !sections[kind].error &&
                summaries[kind]?.available &&
                !summaries[kind]?.list.length
              "
              class="muted"
              >未发现{{ labels[kind] }}记录</p
            >
            <p
              v-if="!['STRUCTURE', 'PARAMETERS'].includes(kind) && summaries[kind]?.available"
              class="section-foot"
              >{{ summaries[kind]?.counts.positions ?? 0 }} 个静态位置 ·
              {{ summaries[kind]?.counts.unresolved ?? 0 }} 项待核对</p
            >
          </section>
          <p v-if="!canReadRelations" class="muted">查看文件使用、调用和 COPY 需要关系查询权限。</p>
        </div>
        <template v-else>
          <div v-if="activeTab === 'COPIES'" class="copy-breadcrumb">
            <el-button link type="primary" @click="copyAncestor(-1)">{{
              program.programName
            }}</el-button>
            <template v-for="(node, index) in copyTrail" :key="String(node.id)"
              ><span>/</span
              ><el-button link @click="copyAncestor(index)">{{ node.name }}</el-button></template
            >
            <span class="muted">当前层引用 · 点击“展开依赖”逐级查看</span>
          </div>
          <el-form inline class="section-filters" @submit.prevent="searchSection">
            <el-form-item label="名称 / 路径"
              ><el-input
                v-model="current.query.keyword"
                clearable
                placeholder="搜索当前范围"
                @clear="searchSection"
            /></el-form-item>
            <el-form-item label="筛选"
              ><el-select
                v-model="current.query.filter"
                clearable
                style="width: 155px"
                @change="searchSection"
              >
                <el-option
                  v-for="item in filterOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                /> </el-select
            ></el-form-item>
            <el-form-item
              ><el-button type="primary" native-type="submit">查询</el-button></el-form-item
            >
          </el-form>
          <el-alert
            v-if="current.data?.message"
            :title="current.data.message"
            :closable="false"
            class="mb-12px"
          />
          <div v-if="current.error" class="failure"
            >该区域加载失败
            <el-button link @click="loadSection(activeSection)">重试</el-button></div
          >
          <p v-if="activeTab === 'FILES' && current.data?.counts.unmatched" class="muted"
            >另有 {{ current.data.counts.unmatched }} 个 SQL 或未唯一关联声明的使用位置。<el-button
              link
              type="primary"
              @click="openUnmatchedFiles"
              >查看其他使用记录</el-button
            ></p
          >
          <el-table
            v-if="!current.error"
            v-loading="current.loading"
            :data="current.data?.list || []"
            row-key="key"
            :current-row-key="selectedKey"
            highlight-current-row
            @row-click="(row: Row) => (selectedKey = row.key)"
          >
            <el-table-column
              v-if="activeTab === 'PARAMETERS'"
              prop="ordinal"
              label="顺序"
              width="65"
            />
            <el-table-column label="名称" min-width="180"
              ><template #default="{ row }"
                ><el-button link type="primary" @click="inspectRow(row, activeSection)">{{
                  row.name
                }}</el-button
                ><small v-if="row.imported" class="muted block">COPY 引入</small></template
              ></el-table-column
            >
            <el-table-column v-if="activeTab === 'STRUCTURE'" label="类型" width="90"
              ><template #default="{ row }">{{ kindLabel(row.kind) }}</template></el-table-column
            >
            <el-table-column v-if="activeTab === 'STRUCTURE'" label="代码位置" min-width="155"
              ><template #default="{ row }"
                ><span class="muted">{{ row.sourcePath }}</span
                ><div>{{ row.startLine }}–{{ row.endLine || '?' }} 行</div></template
              ></el-table-column
            >
            <el-table-column v-else-if="activeTab === 'FILES'" label="声明方式" min-width="170"
              ><template #default="{ row }"
                ><strong>{{ fileUsageLabel(row) }}</strong
                ><small class="muted block"
                  >{{ row.fileDevice || '设备未记录' }} · {{ row.startLine }} 行<span
                    v-if="row.keyed"
                  >
                    · K 键控</span
                  ></small
                ></template
              ></el-table-column
            >
            <el-table-column
              v-else-if="activeTab === 'PARAMETERS'"
              label="类型 / 属性"
              min-width="180"
              ><template #default="{ row }"
                >{{ parameterType(row.parameterDefinition)
                }}<small v-if="row.parameterDefinition?.sourcePath" class="muted block">{{
                  row.parameterDefinition.sourcePath
                }}</small></template
              ></el-table-column
            >
            <el-table-column v-else label="使用方式 / 类别" min-width="150"
              ><template #default="{ row }"
                ><el-button
                  v-for="op in row.operations"
                  :key="op"
                  size="small"
                  text
                  type="primary"
                  class="operation-tag"
                  @click="openEvidence(row, activeSection, op)"
                  >{{ op
                  }}{{
                    row.operationCounts?.[op] ? ` ${row.operationCounts[op]}处` : ''
                  }}</el-button
                ><small v-if="activeTab === 'CALLS'" class="muted block">{{
                  kindLabel(row.kind)
                }}</small></template
              ></el-table-column
            >
            <el-table-column v-if="activeTab === 'FILES'" label="实际使用" min-width="180"
              ><template #default="{ row }"
                ><el-button
                  v-for="op in row.operations"
                  :key="op"
                  size="small"
                  text
                  type="primary"
                  @click="openEvidence(row, 'FILES', op)"
                  >{{ op }} {{ row.operationCounts?.[op] || 0 }}处</el-button
                ><span v-if="!row.operations.length" class="muted">{{
                  current.data?.counts.positions == null ? '尚无使用结果' : '未见静态使用'
                }}</span></template
              ></el-table-column
            >
            <el-table-column label="状态" min-width="130"
              ><template #default="{ row }"
                ><el-tag
                  :type="
                    ['RESOLVED', 'COMPLETE', 'EXTERNAL'].includes(row.status) ? 'info' : 'warning'
                  "
                  size="small"
                  >{{ statusLabel(row.status) }}</el-tag
                ><small v-if="row.targetPath" class="muted block">{{
                  row.targetPath
                }}</small></template
              ></el-table-column
            >
            <el-table-column
              v-if="!['STRUCTURE', 'PARAMETERS'].includes(activeTab)"
              label="静态位置"
              width="95"
              ><template #default="{ row }"
                ><el-button link type="primary" @click="openEvidence(row, activeSection)"
                  >{{ row.occurrences }} 处</el-button
                ></template
              ></el-table-column
            >
            <el-table-column label="操作" min-width="180"
              ><template #default="{ row }">
                <el-button
                  v-if="canViewSource && activeTab === 'FILES'"
                  link
                  type="primary"
                  @click="openOrigin(row)"
                  >声明代码</el-button
                >
                <el-button
                  v-if="activeTab === 'PARAMETERS'"
                  link
                  type="primary"
                  @click="inspectRow(row, 'PARAMETERS')"
                  >{{ row.kind === 'DS' ? '查看结构' : '查看属性' }}</el-button
                >
                <el-button
                  v-if="canViewSource && activeTab === 'STRUCTURE'"
                  link
                  type="primary"
                  @click="openFragment(row)"
                  >查看片段</el-button
                >
                <el-button
                  v-if="activeTab === 'FILES' && row.targetDbFileId"
                  link
                  type="primary"
                  @click="openDefinition(row)"
                  >文件定义</el-button
                >
                <el-button
                  v-if="
                    canViewSource &&
                    !['STRUCTURE', 'PARAMETERS'].includes(activeTab) &&
                    row.targetSourceFileId
                  "
                  link
                  type="primary"
                  @click="openTarget(row)"
                  >{{
                    activeTab === 'COPIES'
                      ? '成员源码'
                      : activeTab === 'CALLS'
                        ? '被调用源码'
                        : '定义源码'
                  }}</el-button
                >
                <el-button
                  v-if="activeTab === 'CALLS' && row.targetProgramId"
                  link
                  type="primary"
                  @click="navigateProgram(row)"
                  >程序全览</el-button
                >
                <el-button
                  v-if="activeTab === 'COPIES' && row.targetSourceFileId"
                  link
                  type="primary"
                  @click="expandCopy(row)"
                  >展开依赖</el-button
                >
              </template></el-table-column
            >
          </el-table>
          <p class="muted"
            >匹配 {{ current.data?.total ?? 0 }} / 全部
            {{ current.data?.unfilteredTotal ?? 0 }} 项<span v-if="activeTab !== 'PARAMETERS'"
              >；位置数为静态代码位置，非运行次数。</span
            ></p
          >
          <Pagination
            v-model:page="current.query.pageNo"
            v-model:limit="current.query.pageSize"
            :total="current.data?.total || 0"
            @pagination="loadSection(activeSection)"
          />
        </template>
      </main>
      <aside
        v-if="inspector"
        class="inspector"
        tabindex="-1"
        ref="inspectorElement"
        aria-label="程序详情检查区"
      >
        <div class="inspector-heading"
          ><el-button v-if="inspectorHistory.length" link @click="backInspector">← 上一层</el-button
          ><strong>{{ inspector.title }}</strong
          ><div
            ><el-button link @click="expanded = !expanded">{{
              expanded ? '收起' : '展开阅读'
            }}</el-button
            ><el-button link aria-label="关闭详情" @click="closeInspector">关闭</el-button></div
          ></div
        >
        <div v-if="inspector.error" class="failure"
          >{{ inspector.error }} <el-button link @click="loadInspector">重试</el-button></div
        >
        <div v-loading="inspector.loading">
          <template v-if="inspector.mode === 'source'">
            <p class="muted break-path">{{ inspector.content?.relativePath || inspector.path }}</p>
            <p v-if="inspector.boundaryUnknown" class="muted"
              >结束边界未确认，仅展示入口附近上下文。</p
            >
            <div class="reader-toolbar"
              ><span class="muted"
                >{{ inspector.start }}–{{
                  inspector.content?.lines.at(-1)?.lineNo || inspector.start
                }}
                / {{ inspector.content?.lineCount || '?' }} 行</span
              ><div>
                <el-button
                  size="small"
                  :disabled="inspector.loading || inspector.start <= inspector.min"
                  @click="sourcePage(-1)"
                  >上一段</el-button
                >
                <el-button
                  size="small"
                  :disabled="inspector.loading || !canNextSource"
                  @click="sourcePage(1)"
                  >下一段</el-button
                >
                <el-button v-if="inspector.fragment" size="small" @click="sourceContext"
                  >查看上下文</el-button
                >
              </div></div
            >
            <div class="code-reader"
              ><div
                v-for="line in inspector.content?.lines || []"
                :key="line.lineNo"
                class="code-line"
                :class="{ 'target-line': line.lineNo === inspector.highlight }"
                ><span>{{ line.lineNo }}</span
                ><code>{{ line.content }}</code></div
              ></div
            >
          </template>
          <template v-else-if="inspector.mode === 'parameter'">
            <template v-if="inspector.evidence?.parameterDefinition">
              <el-descriptions :column="1" border size="small">
                <el-descriptions-item label="类型 / 属性">{{
                  parameterType(inspector.evidence.parameterDefinition)
                }}</el-descriptions-item>
                <el-descriptions-item label="定义状态">{{
                  statusLabel(inspector.evidence.parameterDefinition.status || '')
                }}</el-descriptions-item>
                <el-descriptions-item
                  v-if="inspector.evidence.parameterDefinition.message"
                  label="说明"
                  >{{ inspector.evidence.parameterDefinition.message }}</el-descriptions-item
                >
                <el-descriptions-item label="定义来源"
                  >{{ inspector.evidence.parameterDefinition.sourcePath || '尚未确认'
                  }}<span v-if="inspector.evidence.parameterDefinition.sourcePath">
                    · 第 {{ inspector.evidence.parameterDefinition.startLine }} 行</span
                  ></el-descriptions-item
                >
                <el-descriptions-item
                  v-if="
                    inspector.evidence.parameterDefinition.likeDs ||
                    inspector.evidence.parameterDefinition.likeName ||
                    inspector.evidence.parameterDefinition.externalFile
                  "
                  label="引用定义"
                  >{{
                    inspector.evidence.parameterDefinition.likeDs ||
                    inspector.evidence.parameterDefinition.likeName ||
                    inspector.evidence.parameterDefinition.externalFile
                  }}</el-descriptions-item
                >
                <el-descriptions-item
                  v-if="inspector.evidence.parameterDefinition.basedOn"
                  label="基于指针"
                  >{{ inspector.evidence.parameterDefinition.basedOn }}</el-descriptions-item
                >
                <el-descriptions-item
                  v-if="inspector.evidence.parameterDefinition.options.length"
                  label="声明选项"
                  >{{
                    inspector.evidence.parameterDefinition.options.join(' · ')
                  }}</el-descriptions-item
                >
              </el-descriptions>
              <div class="reader-toolbar">
                <el-button
                  v-if="canViewSource && inspector.row"
                  link
                  type="primary"
                  @click="openOrigin(inspector.row)"
                  >入口声明代码</el-button
                >
                <el-button
                  v-if="canViewSource && inspector.evidence.parameterDefinition.sourceFileId"
                  link
                  type="primary"
                  @click="openParameterSource(inspector.evidence.parameterDefinition)"
                  >定义代码</el-button
                >
              </div>
              <template v-if="inspector.evidence.parameterDefinition.kind === 'DS'">
                <p class="muted"
                  >{{
                    inspector.evidence.parameterDefinition.fieldCount
                  }}
                  个已记录结构成员；嵌套成员按完整路径展示。</p
                >
                <el-form inline @submit.prevent="searchFields"
                  ><el-form-item label="成员名称"
                    ><el-input v-model="inspector.fieldKeyword" clearable /></el-form-item
                  ><el-form-item
                    ><el-button native-type="submit">查询成员</el-button></el-form-item
                  ></el-form
                >
                <el-table :data="inspector.evidence.list" size="small">
                  <el-table-column label="成员" min-width="170"
                    ><template #default="{ row }"
                      ><span :style="{ paddingLeft: `${Math.min(row.level || 0, 4) * 10}px` }">{{
                        row.name
                      }}</span></template
                    ></el-table-column
                  >
                  <el-table-column label="类型 / 属性" min-width="140"
                    ><template #default="{ row }">{{
                      parameterType(row.parameterDefinition)
                    }}</template></el-table-column
                  >
                  <el-table-column label="状态" min-width="105"
                    ><template #default="{ row }">{{
                      statusLabel(row.status)
                    }}</template></el-table-column
                  >
                  <el-table-column v-if="canViewSource" label="定义" width="80"
                    ><template #default="{ row }"
                      ><el-button
                        v-if="row.parameterDefinition.sourceFileId"
                        link
                        type="primary"
                        @click="openParameterSource(row.parameterDefinition)"
                        >代码</el-button
                      ></template
                    ></el-table-column
                  >
                </el-table>
                <Pagination
                  v-model:page="inspector.page"
                  v-model:limit="inspector.pageSize"
                  :total="inspector.evidence.total"
                  @pagination="loadInspector"
                />
              </template>
            </template>
          </template>
          <template v-else-if="inspector.mode === 'evidence'">
            <p class="muted">{{ inspector.evidence?.total || 0 }} 个静态位置</p>
            <div
              v-for="(row, index) in inspector.evidence?.list || []"
              :key="`${row.key}:${index}`"
              class="evidence-row"
              ><div
                ><strong>{{ row.opcode || row.operations.join(' / ') || row.name }}</strong
                ><small v-if="row.recordFormat" class="muted"> · {{ row.recordFormat }}</small
                ><p class="muted">{{ row.sourcePath }} · 第 {{ row.startLine }} 行</p></div
              ><el-button v-if="canViewSource" link type="primary" @click="openOrigin(row)"
                >查看代码</el-button
              ></div
            >
            <Pagination
              v-model:page="inspector.page"
              v-model:limit="inspector.pageSize"
              :total="inspector.evidence?.total || 0"
              @pagination="loadInspector"
            />
          </template>
          <template v-else-if="inspector.definition">
            <p
              >{{ inspector.definition.fileDescription || '文件说明未提供' }} ·
              {{ inspector.definition.objectType }}</p
            >
            <p v-if="inspector.definition.objectType === 'DDS_LF'" class="muted"
              >LF 展示访问键；UNIQUE 声明不等同于业务主键。</p
            >
            <template v-if="lfPath"
              ><p
                >基础文件：<el-button
                  v-for="base in lfBases"
                  :key="String(base.id)"
                  link
                  type="primary"
                  @click="openBaseDefinition(base)"
                  >{{ base.referenceName }}</el-button
                ><span v-if="!lfBases.length">{{
                  lfPath.baseFiles?.map((f) => f.qualifiedName).join(', ') || '未提供'
                }}</span></p
              ><p
                >UNIQUE：{{
                  lfPath.uniqueState === 'DECLARED'
                    ? '已声明'
                    : lfPath.uniqueState === 'NOT_DECLARED'
                      ? '未声明'
                      : '未知'
                }}
                · 筛选 {{ lfPath.filters?.length || 0 }} 条 · DYNSLT
                {{ lfPath.dynamicSelection ? '已声明' : '未声明' }}</p
              ><el-table v-if="lfPath.filters?.length" :data="lfPath.filters" size="small"
                ><el-table-column label="格式" prop="recordFormat" /><el-table-column
                  label="选择/排除"
                  prop="action" /><el-table-column label="字段" prop="fieldName" /><el-table-column
                  label="条件"
                  prop="expression" /></el-table
            ></template>
            <el-form inline @submit.prevent="searchFields"
              ><el-form-item label="字段名"
                ><el-input v-model="inspector.fieldKeyword" clearable /></el-form-item
              ><el-form-item
                ><el-button native-type="submit">查询</el-button></el-form-item
              ></el-form
            >
            <el-table :data="inspector.fields?.list || []" size="small"
              ><el-table-column label="字段 / 格式" min-width="130"
                ><template #default="{ row }"
                  >{{ row.fieldName
                  }}<small class="muted block">{{ row.recordFormat }}</small></template
                ></el-table-column
              ><el-table-column label="类型 / 长度" min-width="95"
                ><template #default="{ row }"
                  >{{ row.dataType || '?' }} {{ row.fieldLength ?? '?'
                  }}{{ row.fieldScale ? `,${row.fieldScale}` : '' }}</template
                ></el-table-column
              ><el-table-column label="键序" width="85"
                ><template #default="{ row }"
                  >{{ row.keyOrdinal ?? (row.keyFlag ? '键' : '—') }}
                  {{ row.keyDirection }}</template
                ></el-table-column
              ><el-table-column label="列标题" min-width="180"
                ><template #default="{ row }"
                  >{{
                    row.columnHeading ||
                    (row.descriptionStatus === 'PARSED' ? '未提供' : '历史未解析')
                  }}<small
                    v-if="row.metadataSources?.columnHeading?.startsWith('PF ')"
                    class="muted block"
                    >{{ row.metadataSources.columnHeading }}</small
                  ></template
                ></el-table-column
              >
              <el-table-column label="字段说明" min-width="180" show-overflow-tooltip
                ><template #default="{ row }"
                  >{{ row.effectiveNote || '—'
                  }}<small
                    v-if="row.metadataSources?.effectiveNote?.startsWith('PF ')"
                    class="muted block"
                    >{{ row.metadataSources.effectiveNote }}</small
                  ><el-tag v-if="row.noteOverridden" size="small" type="warning"
                    >人工</el-tag
                  ></template
                ></el-table-column
              >
              <el-table-column label="操作" width="75"
                ><template #default="{ row }"
                  ><el-button link type="primary" @click="selectedField = row"
                    >详情</el-button
                  ></template
                ></el-table-column
              >
            </el-table>
            <Pagination
              v-model:page="inspector.page"
              v-model:limit="inspector.pageSize"
              :total="inspector.fields?.total || 0"
              @pagination="loadInspector"
            />
            <el-button v-if="canViewSource" @click="openDefinitionSource">查看 DDS 源码</el-button>
          </template>
        </div>
      </aside>
    </div>
    <FieldDocumentation
      :project-id="projectId"
      :field="selectedField"
      @close="selectedField = undefined"
      @saved="fieldSaved"
    />
  </section>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import FieldDocumentation from './FieldDocumentation.vue'
import { checkPermi } from '@/utils/permission'
import type { RpglemaId } from '@/api/rpglema/project'
import type { SourceContentVO } from '@/api/rpglema/source'
import type { DbFileRelationVO } from '@/api/rpglema/relation'
import { getDbFileRelationPage } from '@/api/rpglema/relation'
import * as Api from '@/api/rpglema/model'
type Kind = Api.ProgramSection
type Row = Api.ProgramWorkbenchRow
interface Section {
  query: Api.ProgramWorkbenchQuery
  data?: Api.ProgramWorkbenchPage
  loading: boolean
  error: boolean
  generation: number
}
interface Inspector {
  operationFilter?: string
  mode: 'source' | 'evidence' | 'definition' | 'parameter'
  title: string
  loading: boolean
  error?: string
  sourceId?: RpglemaId
  path?: string
  start: number
  min: number
  max?: number
  highlight?: number
  fragment?: boolean
  boundaryUnknown?: boolean
  content?: SourceContentVO
  row?: Row
  section?: Kind
  page: number
  pageSize: number
  evidence?: Api.ProgramWorkbenchPage
  definition?: Api.DbFileModelVO
  fields?: PageResult<Api.DbFieldModelVO[]>
  fieldKeyword?: string
  bases?: DbFileRelationVO[]
}
interface Trail {
  id: RpglemaId
  name: string
  parent: Section
  selected: string
  scroll: number
}
const props = defineProps<{
  projectId: RpglemaId
  taskId: RpglemaId
  taskStatus?: string
  taskName?: string
  initialProgram: Api.ProgramModelVO
  canViewSource: boolean
  initialSource?: boolean
}>()
const selectedField = ref<Api.DbFieldModelVO>()
const fieldSaved = (field: Api.DbFieldModelVO) => {
  selectedField.value = field
  const list = inspector.value?.fields?.list
  const index = list?.findIndex((item) => String(item.id) === String(field.id)) ?? -1
  if (list && index >= 0) list[index] = field
}
const emit = defineEmits<{
  close: []
  explore: [seed: import('@/api/rpglema/dependency').DependencySeed]
}>()
const rootElement = ref<HTMLElement>()
const scrollHost = () => rootElement.value?.closest('[data-workspace-scroll], .el-drawer__body')
const program = ref(props.initialProgram)
const navigating = ref(false)
const canReadRelations = computed(() => checkPermi(['rpglema:relation:query']))
const labels: Record<Kind, string> = {
  PARAMETERS: '入口参数',
  STRUCTURE: '子例程与过程',
  FILES: '引用文件（F 规格）',
  CALLS: '调用程序',
  COPIES: 'COPY 引用'
}
const visibleSections = computed(
  () =>
    (canReadRelations.value
      ? ['PARAMETERS', 'STRUCTURE', 'FILES', 'CALLS', 'COPIES']
      : ['PARAMETERS', 'STRUCTURE']) as Kind[]
)
const createSections = (): Record<Kind, Section> =>
  Object.fromEntries(
    (Object.keys(labels) as Kind[]).map((kind) => [
      kind,
      {
        query: { taskId: props.taskId, kind, pageNo: 1, pageSize: 20, keyword: '', filter: '' },
        loading: false,
        error: false,
        generation: 0
      }
    ])
  ) as Record<Kind, Section>
const sections = ref(createSections())
const summaries = ref<Partial<Record<Kind, Api.ProgramWorkbenchPage>>>({})
const activeTab = ref('OVERVIEW')
const activeSection = computed(
  () => (activeTab.value === 'OVERVIEW' ? 'STRUCTURE' : activeTab.value) as Kind
)
const current = computed(() => sections.value[activeSection.value])
const selectedKey = ref('')
const copyTrail = ref<Trail[]>([])
const inspector = ref<Inspector>()
const inspectorHistory = ref<Inspector[]>([])
const inspectorElement = ref<HTMLElement>()
const expanded = ref(false)
let focusTrigger: HTMLElement | undefined
let epoch = 0
let readerGeneration = 0
const navigation = ref<
  {
    program: Api.ProgramModelVO
    sections: Record<Kind, Section>
    tab: string
    copies: Trail[]
    selected: string
    scroll: number
    summaries: Partial<Record<Kind, Api.ProgramWorkbenchPage>>
  }[]
>([])
const metric = (kind: Kind, key: string) =>
  !canReadRelations.value && !['STRUCTURE', 'PARAMETERS'].includes(kind)
    ? '无权限'
    : (summaries.value[kind]?.counts[key] ?? '未分析')
const sectionMetric = (kind: Kind) =>
  !canReadRelations.value
    ? '无权限'
    : summaries.value[kind]?.available
      ? (summaries.value[kind]?.unfilteredTotal ?? '未分析')
      : '未分析'
const kindLabel = (s: string) =>
  ({
    SUBROUTINE: '子例程',
    PROCEDURE: '过程',
    SYMBOL: '函数符号',
    LOCAL_PROCEDURE: '本地过程',
    SYSTEM_PROGRAM: '系统程序',
    LOCAL: '本地有源码目标',
    RUNTIME_FUNCTION: '运行时函数',
    COMPILER_BUILTIN: '编译内建',
    RUNTIME_BUILTIN: '运行时内建',
    DYNAMIC: '动态调用',
    UNKNOWN_EXTERNAL: '未知外部',
    APPLICATION_PROGRAM: '应用程序',
    EXTERNAL_PROCEDURE: '外部过程'
  })[s] || s
const statusLabel = (s: string) =>
  ({
    PARTIAL: '属性待核对',
    CONDITIONAL: '条件编译未确定',
    INCOMPLETE: '声明不完整',
    CYCLE_OR_LIMIT: '引用循环 / 超限',
    EXTERNAL: '已识别外部依赖',
    RESOLVED: '已关联',
    COMPLETE: '边界完整',
    BOUNDARY_UNKNOWN: '边界未确认',
    UNRESOLVED: '目标未确认',
    AMBIGUOUS: '同名歧义',
    DECLARED_ONLY: '仅声明，未见访问',
    DYNAMIC: '动态目标',
    SYSTEM: '系统依赖',
    BUILTIN: '运行时内建'
  })[s] || s
const filterOptions = computed(() =>
  activeTab.value === 'PARAMETERS'
    ? [
        { label: '单字段', value: 'FIELD' },
        { label: 'DS 结构', value: 'DS' },
        { label: '属性待核对', value: 'PARTIAL' },
        { label: '未确认', value: 'UNRESOLVED' }
      ]
    : activeTab.value === 'STRUCTURE'
      ? [
          { label: '子例程', value: 'SUBROUTINE' },
          { label: '过程', value: 'PROCEDURE' },
          { label: '函数符号', value: 'SYMBOL' },
          { label: '边界未确认', value: 'BOUNDARY_UNKNOWN' }
        ]
      : activeTab.value === 'FILES'
        ? [
            'I',
            'O',
            'U',
            'C',
            'A',
            '*INPUT',
            '*OUTPUT',
            '*UPDATE',
            '*DELETE',
            'READ',
            'WRITE',
            'UPDATE',
            'DELETE',
            'CHAIN',
            'SETLL',
            'EXFMT'
          ].map((value) => ({
            label: value,
            value
          }))
        : [
            { label: '已关联', value: 'RESOLVED' },
            { label: '同名歧义', value: 'AMBIGUOUS' },
            { label: '目标未确认', value: 'UNRESOLVED' },
            { label: '系统程序', value: 'SYSTEM_PROGRAM' },
            { label: '动态调用', value: 'DYNAMIC' },
            { label: '本地过程', value: 'LOCAL_PROCEDURE' }
          ]
)
const loadSection = async (kind: Kind) => {
  if (!['STRUCTURE', 'PARAMETERS'].includes(kind) && !canReadRelations.value) return
  const scope = epoch,
    state = sections.value[kind],
    request = ++state.generation
  state.loading = true
  state.error = false
  try {
    const data = await Api.getProgramWorkbench(props.projectId, program.value.id, {
      ...state.query
    })
    if (epoch !== scope || request !== state.generation) return
    state.data = data
    if (
      !summaries.value[kind] &&
      !state.query.sourceFileId &&
      !state.query.filter &&
      !state.query.keyword
    )
      summaries.value[kind] = data
  } catch {
    if (epoch === scope && request === state.generation) {
      state.data = undefined
      state.error = true
    }
  } finally {
    if (epoch === scope && request === state.generation) state.loading = false
  }
}
const selectSection = (kind: Kind, filter = '') => {
  activeTab.value = kind
  sections.value[kind].query.filter = filter
  sections.value[kind].query.pageNo = 1
  loadSection(kind)
}
const tabChanged = () => {
  if (activeTab.value !== 'OVERVIEW' && !current.value.data) loadSection(activeSection.value)
}
const searchSection = () => {
  current.value.query.pageNo = 1
  loadSection(activeSection.value)
}
const setInspector = async (view: Inspector) => {
  if (inspector.value) inspectorHistory.value.push(inspector.value)
  else
    focusTrigger =
      document.activeElement instanceof HTMLElement ? document.activeElement : undefined
  inspector.value = view
  expanded.value = false
  await nextTick()
  inspectorElement.value?.focus()
  await loadInspector()
}
const blankInspector = (mode: Inspector['mode'], title: string): Inspector => ({
  mode,
  title,
  start: 1,
  min: 1,
  page: 1,
  pageSize: 20,
  loading: false
})
const closeInspector = () => {
  selectedField.value = undefined
  readerGeneration++
  inspector.value = undefined
  inspectorHistory.value = []
  expanded.value = false
  focusTrigger?.focus()
}
const backInspector = () => {
  readerGeneration++
  inspector.value = inspectorHistory.value.pop()
  if (inspector.value?.loading) loadInspector()
}
const openSource = (
  sourceId: RpglemaId,
  path: string,
  line = 1,
  end?: number,
  fragment = false,
  boundaryUnknown = false
) => {
  if (!props.canViewSource) return
  const view = blankInspector('source', fragment ? '代码片段' : '源代码')
  Object.assign(view, {
    sourceId,
    path,
    start: fragment ? line : Math.max(1, line - 8),
    min: fragment ? line : 1,
    max: fragment ? (end ?? line + 39) : undefined,
    highlight: line,
    fragment,
    boundaryUnknown
  })
  return setInspector(view)
}
const parameterType = (d?: Api.ParameterDefinition) => {
  if (!d) return '属性未确认'
  const parts = [d.kind === 'DS' ? `DS · ${d.fieldCount} 个成员` : d.dataType || '类型未确认']
  if (d.length != null)
    parts.push(
      `${d.length}${d.lengthUnit === 'digits' ? ' 位' : d.lengthUnit === 'characters' ? ' 字符' : ''}`
    )
  if (d.scale != null) parts.push(`小数 ${d.scale} 位`)
  if (d.fromPosition != null) parts.push(`位置 ${d.fromPosition}–${d.toPosition ?? '?'}`)
  if (d.dimensionExpression) parts.push(`DIM(${d.dimensionExpression})`)
  if (d.varying) parts.push('可变长')
  return parts.join(' · ')
}
const openParameterSource = (d: Api.ParameterDefinition) =>
  d.sourceFileId && openSource(d.sourceFileId, d.sourcePath || d.name, d.startLine || 1)
const openProgramSource = () =>
  openSource(
    program.value.sourceFileId,
    program.value.sourceRelativePath || program.value.programName
  )
const openFragment = (row: Row) =>
  openSource(
    row.sourceFileId,
    row.sourcePath || row.name,
    row.startLine || 1,
    row.status === 'COMPLETE' ? row.endLine : undefined,
    true,
    row.status !== 'COMPLETE'
  )
const openOrigin = (row: Row) =>
  openSource(row.sourceFileId, row.sourcePath || row.name, row.startLine || 1)
const openTarget = (row: Row) =>
  row.targetSourceFileId &&
  openSource(row.targetSourceFileId, row.targetPath || row.name, row.targetLine || 1)
const inspectRow = (row: Row, kind: Kind) => {
  selectedKey.value = row.key
  if (kind === 'PARAMETERS') {
    const view = blankInspector(
      'parameter',
      `${row.name} · ${row.kind === 'DS' ? '结构信息' : '字段属性'}`
    )
    view.row = row
    setInspector(view)
  } else if (kind === 'STRUCTURE') openFragment(row)
  else if (kind === 'FILES' && row.targetDbFileId) openDefinition(row)
  else if (row.targetSourceFileId && props.canViewSource) openTarget(row)
  else openEvidence(row, kind)
}
const fileUsageLabel = (row: Row) => {
  if (!row.usageStatus) return '旧任务未记录声明属性'
  if (['CONDITIONAL', 'INCOMPLETE', 'UNKNOWN', 'INHERITED_UNKNOWN'].includes(row.usageStatus))
    return '声明属性待核对'
  if (row.declarationForm === 'F_SPEC') {
    const mode = { I: '输入', O: '输出', U: '更新', C: '输入/输出' }[row.fileType || ''] || '未确认'
    return `${row.fileType || '?'} · ${mode}${row.fileAddition ? ' · A 允许新增' : ''}`
  }
  return `${row.declaredUsage?.join(' : ') || '未确认'}${row.usageStatus === 'DEFAULT' ? '（默认）' : ''}`
}
const openUnmatchedFiles = () =>
  openEvidence(
    {
      key: 'UNDECLARED',
      name: '其他文件使用记录',
      kind: 'FILE_USAGE',
      status: '',
      sourceFileId: program.value.sourceFileId,
      imported: false,
      occurrences: 0,
      operations: []
    },
    'FILES'
  )
const openEvidence = (row: Row, kind: Kind, operationFilter?: string) => {
  const view = blankInspector('evidence', `${row.name} · 使用位置`)
  Object.assign(view, { row, section: kind, operationFilter })
  return setInspector(view)
}
const openDefinition = (row: Row) => {
  const view = blankInspector('definition', `${row.name} · 文件定义`)
  view.row = row
  return setInspector(view)
}
const loadInspector = async () => {
  const view = inspector.value
  if (!view) return
  const request = ++readerGeneration,
    scope = epoch
  view.loading = true
  view.error = undefined
  try {
    if (view.mode === 'source' && view.sourceId) {
      view.content = undefined
      const content = await Api.getProgramSource(props.projectId, program.value.id, {
        taskId: props.taskId,
        sourceFileId: view.sourceId,
        line: view.start,
        endLine: Math.min(view.start + 499, view.max ?? Infinity)
      })
      if (request !== readerGeneration || scope !== epoch) return
      view.content = content
    } else if (view.mode === 'parameter' && view.row) {
      const data = await Api.getProgramWorkbench(props.projectId, program.value.id, {
        taskId: props.taskId,
        kind: 'PARAMETERS',
        groupKey: view.row.key,
        pageNo: view.page,
        pageSize: view.pageSize,
        keyword: view.fieldKeyword
      })
      if (request !== readerGeneration || scope !== epoch) return
      view.evidence = data
    } else if (view.mode === 'evidence' && view.row && view.section) {
      const evidence = await Api.getProgramWorkbench(props.projectId, program.value.id, {
        taskId: props.taskId,
        kind: view.section,
        groupKey: view.row.key,
        filter: view.operationFilter,
        sourceFileId: view.row.sourceFileId,
        pageNo: view.page,
        pageSize: view.pageSize
      })
      if (request !== readerGeneration || scope !== epoch) return
      view.evidence = evidence
    } else if (view.mode === 'definition' && view.row?.targetDbFileId) {
      const definition = await Api.getDbFile(props.projectId, view.row.targetDbFileId, props.taskId)
      const fields = await Api.getDbFields(props.projectId, definition.id, {
        taskId: props.taskId,
        pageNo: view.page,
        pageSize: view.pageSize,
        keyword: view.fieldKeyword
      })
      let bases: DbFileRelationVO[] = []
      if (definition.objectType === 'DDS_LF' && canReadRelations.value) {
        const data = await getDbFileRelationPage(props.projectId, {
          taskId: props.taskId,
          sourceFileId: definition.sourceFileId,
          pageNo: 1,
          pageSize: 100
        })
        bases = data.list
      }
      if (request !== readerGeneration || scope !== epoch) return
      view.definition = definition
      view.fields = fields
      view.bases = bases
    }
  } catch (error: unknown) {
    if (request === readerGeneration && scope === epoch)
      view.error =
        typeof error === 'string'
          ? error
          : error instanceof Error
            ? error.message
            : '详情读取失败；源码版本变更或目标不可用时不会显示旧内容。'
  } finally {
    if (request === readerGeneration && scope === epoch) view.loading = false
  }
}
const canNextSource = computed(() => {
  const view = inspector.value
  return (
    !!view?.content &&
    (view.content.lines.at(-1)?.lineNo || 0) <
      Math.min(view.max ?? Infinity, view.content.lineCount)
  )
})
const sourcePage = (direction: number) => {
  const view = inspector.value
  if (!view) return
  view.start = Math.max(view.min, view.start + direction * 500)
  loadInspector()
}
const sourceContext = () => {
  const view = inspector.value
  if (!view?.sourceId) return
  openSource(view.sourceId, view.path || '', view.highlight || 1)
}
const searchFields = () => {
  if (inspector.value) inspector.value.page = 1
  loadInspector()
}
interface LfPath {
  baseFiles?: { qualifiedName: string }[]
  uniqueState?: string
  dynamicSelection?: boolean
  filters?: { recordFormat?: string; action?: string; fieldName?: string; expression?: string }[]
}
const lfPath = computed<LfPath | undefined>(() => {
  try {
    return inspector.value?.definition?.lfAccessPathJson
      ? JSON.parse(inspector.value.definition.lfAccessPathJson)
      : undefined
  } catch {
    return undefined
  }
})
const lfBases = computed(
  () =>
    inspector.value?.bases?.filter((b) => b.resolutionStatus === 'RESOLVED' && b.targetDbFileId) ||
    []
)
const openBaseDefinition = (base: DbFileRelationVO) => {
  if (base.targetDbFileId)
    openDefinition({
      key: `F:${base.targetDbFileId}`,
      name: base.referenceName,
      kind: 'FILE',
      status: base.resolutionStatus || '',
      sourceFileId: base.sourceFileId,
      targetDbFileId: base.targetDbFileId,
      occurrences: 1,
      operations: [],
      imported: false
    })
}
const openDefinitionSource = () => {
  const def = inspector.value?.definition
  if (def) openSource(def.sourceFileId, def.objectName)
}
const expandCopy = (row: Row) => {
  if (!row.targetSourceFileId) return
  if (
    String(row.targetSourceFileId) === String(program.value.sourceFileId) ||
    copyTrail.value.some((node) => String(node.id) === String(row.targetSourceFileId))
  ) {
    ElMessage.warning('检测到循环引用，请查看引用位置核对。')
    return
  }
  if (copyTrail.value.length >= 16) {
    ElMessage.warning('已达到16层依赖展示上限。')
    return
  }
  copyTrail.value.push({
    id: row.targetSourceFileId,
    name: row.name,
    parent: sections.value.COPIES,
    selected: selectedKey.value,
    scroll: scrollHost()?.scrollTop || 0
  })
  const child = createSections().COPIES
  child.query.sourceFileId = row.targetSourceFileId
  sections.value.COPIES = child
  selectedKey.value = ''
  closeInspector()
  loadSection('COPIES')
}
const copyAncestor = async (index: number) => {
  const destination = copyTrail.value[index + 1]
  if (!destination) return
  copyTrail.value = copyTrail.value.slice(0, index + 1)
  sections.value.COPIES = destination.parent
  selectedKey.value = destination.selected
  closeInspector()
  if (!destination.parent.data) loadSection('COPIES')
  await nextTick()
  scrollHost()?.scrollTo({ top: destination.scroll })
}

const navigateProgram = async (row: Row) => {
  if (!row.targetProgramId || navigating.value) return
  navigating.value = true
  const scope = epoch
  try {
    const target = await Api.getProgram(props.projectId, row.targetProgramId, props.taskId)
    if (epoch !== scope) return
    navigation.value.push({
      program: program.value,
      sections: sections.value,
      tab: activeTab.value,
      copies: copyTrail.value,
      selected: selectedKey.value,
      scroll: scrollHost()?.scrollTop || 0,
      summaries: summaries.value
    })
    epoch++
    closeInspector()
    program.value = target
    sections.value = createSections()
    summaries.value = {}
    activeTab.value = 'OVERVIEW'
    copyTrail.value = []
    selectedKey.value = ''
    visibleSections.value.forEach(loadSection)
    await nextTick()
    scrollHost()?.scrollTo({ top: 0 })
  } catch {
    if (epoch === scope) ElMessage.error('目标程序暂时无法打开，请稍后重试。')
  } finally {
    navigating.value = false
  }
}
const backProgram = async () => {
  epoch++
  closeInspector()
  const previous = navigation.value.pop()
  if (!previous) {
    emit('close')
    return
  }
  program.value = previous.program
  sections.value = previous.sections
  summaries.value = previous.summaries
  activeTab.value = previous.tab
  copyTrail.value = previous.copies
  selectedKey.value = previous.selected
  for (const section of visibleSections.value)
    if (sections.value[section].loading) {
      sections.value[section].loading = false
      loadSection(section)
    }
  await nextTick()
  scrollHost()?.scrollTo({ top: previous.scroll })
}
onMounted(() => {
  visibleSections.value.forEach(loadSection)
  if (props.initialSource) openProgramSource()
})
onBeforeUnmount(() => {
  epoch++
  readerGeneration++
})
</script>

<style scoped>
.program-workbench {
  --workbench-border: var(--el-border-color-lighter);
  color: var(--el-text-color-primary);
}
.program-heading,
.section-heading,
.inspector-heading,
.reader-toolbar,
.evidence-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.program-heading {
  align-items: flex-start;
  margin-bottom: 16px;
}
h2 {
  margin: 12px 0 8px;
  font-size: 23px;
  font-weight: 600;
}
h3 {
  font-size: 15px;
  font-weight: 600;
  margin: 0;
}
p {
  line-height: 1.6;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.program-metrics {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  margin: 20px 0;
  border: 1px solid var(--workbench-border);
  border-radius: 10px;
  overflow: hidden;
}
.program-metrics button {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-start;
  border: 0;
  border-right: 1px solid var(--workbench-border);
  padding: 16px 20px;
  color: inherit;
  background: var(--el-bg-color);
  cursor: pointer;
  text-align: left;
}
.program-metrics button:last-child {
  border-right: 0;
}
.program-metrics button:hover {
  background: var(--el-fill-color-light);
}
.program-metrics button:disabled {
  cursor: default;
  color: var(--el-text-color-disabled);
}
.program-metrics span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.program-metrics strong {
  font-size: 22px;
  font-weight: 500;
}
.analysis-details {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin: 12px 0 20px;
  overflow-wrap: anywhere;
}
.analysis-details summary {
  cursor: pointer;
}
.workbench-layout {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 20px;
}
.workbench-layout.has-inspector {
  grid-template-columns: minmax(0, 1fr) minmax(420px, 46%);
}
.workbench-layout.reading-expanded {
  grid-template-columns: minmax(0, 1fr);
}
.reading-expanded > main {
  display: none;
}
main {
  min-width: 0;
}
.overview-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.overview-section {
  padding: 18px;
  border: 1px solid var(--workbench-border);
  border-radius: 10px;
  background: var(--el-bg-color);
}
.section-heading {
  margin-bottom: 12px;
}
.preview-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--workbench-border);
  overflow-wrap: anywhere;
}
.preview-row :deep(.el-button) {
  white-space: normal;
  text-align: left;
  height: auto;
}
.section-foot {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin-bottom: 0;
}
.inspector {
  position: sticky;
  top: 12px;
  align-self: start;
  max-height: 82vh;
  overflow: auto;
  border: 1px solid var(--workbench-border);
  border-radius: 10px;
  padding: 16px;
  background: var(--el-bg-color);
  min-width: 0;
}
.inspector-heading {
  flex-wrap: wrap;
  border-bottom: 1px solid var(--workbench-border);
  padding-bottom: 12px;
  overflow-wrap: anywhere;
}
.break-path {
  overflow-wrap: anywhere;
}
.code-reader {
  overflow: auto;
  min-height: 260px;
  max-height: 58vh;
  background: var(--el-fill-color-light);
  border-radius: 6px;
  padding: 10px 0;
}
.code-line {
  display: grid;
  grid-template-columns: 58px 1fr;
  min-width: max-content;
  font:
    13px/23px Consolas,
    'Courier New',
    monospace;
  white-space: pre;
}
.code-line > span {
  color: var(--el-text-color-secondary);
  text-align: right;
  padding-right: 14px;
  user-select: none;
}
.code-line > code {
  padding-right: 18px;
}
.target-line {
  background: var(--el-color-primary-light-8);
}
.reader-toolbar {
  flex-wrap: wrap;
  margin: 12px 0;
}
.evidence-row {
  padding: 12px 0;
  border-bottom: 1px solid var(--workbench-border);
}
.failure {
  padding: 14px;
  color: var(--el-color-danger);
}
.copy-breadcrumb {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 4px 0 16px;
}
.operation-tag {
  margin: 2px 4px 2px 0;
}
.block {
  display: block;
  overflow-wrap: anywhere;
}
@media (max-width: 1279px) {
  .workbench-layout.has-inspector {
    grid-template-columns: minmax(0, 1fr);
  }
  .inspector {
    position: fixed;
    inset: 10vh 3vw 3vh;
    max-height: none;
    z-index: 2100;
    box-shadow: var(--el-box-shadow);
  }
  .program-metrics {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 700px) {
  .overview-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .program-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .program-heading {
    flex-wrap: wrap;
  }
}
</style>
