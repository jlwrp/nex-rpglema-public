import type { DependencyResult, DependencyEdge } from '@/api/rpglema/dependency'

/** A browser-side export of an already authorized, loaded single-object result.
 * No query, source-code fetch, external service or additional dependency is used.
 */
export interface DependencyReportContext {
  projectId: string
  projectName: string
  taskId: string
  taskName: string
  rootKey: string
  direction: string
  depth: number
  nodeLimit: number
  completedAt: string
}
type Cell = string | number
interface Sheet {
  name: string
  rows: Cell[][]
  widths: number[]
  overview?: boolean
}
const types: Record<string, string> = {
  PROGRAM: '程序',
  COPY: 'COPY 成员',
  SOURCE: '源码片段',
  DB_FILE: '数据库文件',
  UNKNOWN: '未确认目标',
  EXTERNAL: '外部依赖',
  CALL: '程序调用',
  DATA_ACCESS: '文件访问',
  FILE_DECLARATION: '文件声明',
  DB_FILE_RELATION: 'LF 基于 PF'
}
const statuses: Record<string, string> = {
  SUCCESS: '已解析',
  PARTIAL: '部分解析',
  FAILED: '解析失败',
  UNSUPPORTED: '未支持',
  RESOLVED: '已关联',
  UNRESOLVED: '未关联目标',
  AMBIGUOUS: '目标有歧义',
  DYNAMIC: '运行时目标未知',
  EXTERNAL: '已识别外部依赖',
  EVIDENCE_MISSING: '缺少目标证据'
}
const operations: Record<string, string> = {
  F_SPEC: 'F 规格声明',
  DCL_F: '自由格式声明',
  LF_BASED_ON_PF: '基于物理文件'
}
const label = (labels: Record<string, string>, value?: string) =>
  labels[value || ''] || value || '未记录'
const time = (value: string) =>
  new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false
  }).format(new Date(value))
const invalid = () => {
  throw new Error('分析结果与导出条件不一致，请重新分析后导出。')
}

export function createDependencyWorkbook(
  data: DependencyResult,
  context: DependencyReportContext,
  generatedAt = new Date().toISOString()
): { bytes: Uint8Array; fileName: string } {
  const nodes = new Map(data.nodes.map((n) => [n.key, n])),
    edges = new Map(data.edges.map((e) => [e.key, e]))
  const root = nodes.get(context.rootKey)
  if (
    !root ||
    String(data.taskId) !== context.taskId ||
    data.direction !== context.direction ||
    nodes.size !== data.nodes.length ||
    edges.size !== data.edges.length ||
    data.nodes.length > context.nodeLimit ||
    data.nodes.length > 1000 ||
    data.edges.length > 5000 ||
    data.reaches.length !== nodes.size ||
    !['FORWARD', 'REVERSE'].includes(data.direction)
  )
    invalid()
  const reverse = data.direction === 'REVERSE'
  const reaches = new Map(data.reaches.map((r) => [r.nodeKey, r]))
  if (reaches.size !== nodes.size || reaches.get(context.rootKey)?.distance !== 0) invalid()
  for (const edge of data.edges) if (!nodes.has(edge.source) || !nodes.has(edge.target)) invalid()
  for (const reach of data.reaches) {
    if (
      !nodes.has(reach.nodeKey) ||
      reach.distance !== reach.path.length ||
      reach.distance > context.depth ||
      (reach.nodeKey !== context.rootKey && reach.distance === 0)
    )
      invalid()
    let cursor = context.rootKey
    for (const key of reach.path) {
      const e = edges.get(key)
      if (!e || cursor !== (reverse ? e.target : e.source)) invalid()
      cursor = reverse ? e!.source : e!.target
    }
    if (cursor !== reach.nodeKey) invalid()
  }
  const others = data.reaches.filter((r) => r.distance > 0)
  const confirmed = others.filter(
    (r) => !['UNKNOWN', 'EXTERNAL'].includes(nodes.get(r.nodeKey)!.type)
  )
  const direct = confirmed.filter((r) => r.distance === 1).length
  const unknown = others.filter((r) => nodes.get(r.nodeKey)!.type === 'UNKNOWN').length
  const external = others.filter((r) => nodes.get(r.nodeKey)!.type === 'EXTERNAL').length
  const limited = data.depthLimited || data.nodeLimited || data.edgeLimited
  const warnings = [
    ...data.warnings,
    ...(data.depthLimited ? ['达到追踪层数，仍有关系未展开。'] : []),
    ...(data.nodeLimited ? ['达到对象数量上限，结果不完整。'] : []),
    ...(data.edgeLimited ? ['达到关系证据上限，结果不完整。'] : []),
    ...(data.cycleDetected ? ['本次结果存在循环依赖，重复展开已停止；循环关系事实保留。'] : [])
  ]
  const direction = reverse ? '潜在影响分析' : '依赖分析'
  const overview: Sheet = {
    name: '分析概览',
    overview: true,
    widths: [26, 105],
    rows: [
      [`${root!.name} · ${direction}`, ''],
      ['仅针对本次入口对象与已返回的分析范围。未重新查询，不包含项目全局分析或完整源码。', ''],
      [],
      ['项目', context.projectName],
      ['分析任务', context.taskName],
      ['入口对象', root!.name],
      ['入口类型', label(types, root!.type)],
      ['入口源码路径', root!.sourcePath || '无本地源码 / 路径未记录'],
      ['分析方向', reverse ? '谁可能受它影响（反向）' : '它依赖谁（正向）'],
      ['分析完成时间（北京时间）', time(context.completedAt)],
      ['导出时间（北京时间）', time(generatedAt)],
      ['追踪层数', context.depth],
      ['对象上限（含入口）', context.nodeLimit],
      ['已关联对象（不含入口）', confirmed.length],
      ['其中：直接 / 间接', `${direct} / ${confirmed.length - direct}`],
      ['未确认引用位置', unknown],
      ['已识别外部依赖', external],
      ['关系事实条数', data.edges.length],
      [
        '覆盖状态',
        limited
          ? '结果已截断，不能作为完整影响范围'
          : '本次设置范围内未触发截断；不代表运行时依赖完整'
      ],
      ['覆盖提示', warnings.length ? warnings.join('\n') : '未记录额外覆盖提示'],
      [
        '静态分析边界',
        '仅覆盖当前任务已识别的静态关系；动态、歧义和缺失目标无法继续追踪。文件结构变更报告表示对象级潜在影响，不判断具体字段修改后的失败语句。'
      ],
      [
        '对象清单口径',
        `包含入口1个、已关联对象${confirmed.length}个、未确认引用${unknown}处、外部依赖${external}项。未确认引用按位置保留，不按同名合并。`
      ],
      [
        '路径说明',
        '对象清单的路径编号对应关系证据中的最短路径步骤。一条最短路径不是唯一执行路径；关系事实保留本次分析已返回的其他关系。'
      ],
      [
        '证据表使用说明',
        '筛选“记录类型=关系事实”得到不重复的关系清单；筛选“最短路径步骤”并按路径编号、路径步骤查看路径。两种记录不能相加作为关系数量。箭头始终表示引用方→被引用方。'
      ],
      [
        '页面显示与导出',
        '包含本次已返回的全部结果；页面折叠、名称筛选、当前选中对象和未确认引用显示开关不缩小导出范围。'
      ],
      ['项目标识', context.projectId],
      ['任务标识', context.taskId],
      ['入口标识', context.rootKey]
    ]
  }
  const objectRows: Cell[][] = [
    [
      '路径编号',
      '对象名称',
      '对象类型',
      '源码路径',
      '范围角色',
      '与入口关系',
      '最短距离',
      '解析 / 目标状态',
      '最短证据路径',
      '对象标识',
      '源文件标识'
    ]
  ]
  const evidenceRows: Cell[][] = [
    [
      '记录类型',
      '路径编号',
      '路径目标对象',
      '路径步骤',
      '引用方名称',
      '被引用方名称',
      '关系类型',
      '操作 / 原始引用',
      '关联状态',
      '来源源码路径',
      '源码行',
      '目标源码路径',
      '关系标识',
      '引用方标识',
      '被引用方标识',
      '来源源码标识'
    ]
  ]
  const evidenceRow = (e: DependencyEdge, path = '', target = '', step: Cell = ''): Cell[] => [
    path ? '最短路径步骤' : '关系事实',
    path,
    target,
    step,
    nodes.get(e.source)!.name,
    nodes.get(e.target)!.name,
    e.type === 'COPY' ? 'COPY 引用' : label(types, e.type),
    label(operations, e.operation),
    label(statuses, e.status),
    e.sourcePath || '',
    e.sourceLine ?? '',
    nodes.get(e.target)!.sourcePath || '',
    e.key,
    e.source,
    e.target,
    String(e.sourceFileId ?? '')
  ]
  for (const e of data.edges) evidenceRows.push(evidenceRow(e))
  let ordinal = 0
  for (const reach of data.reaches) {
    const n = nodes.get(reach.nodeKey)!,
      pathId = reach.distance ? `P${String(++ordinal).padStart(4, '0')}` : '入口'
    let text = root!.name
    for (const [index, key] of reach.path.entries()) {
      const e = edges.get(key)!,
        next = nodes.get(reverse ? e.source : e.target)!
      text += `${reverse ? ' ← ' : ' → '}[${e.type === 'COPY' ? 'COPY 引用' : label(types, e.type)}] ${next.name}`
      evidenceRows.push(evidenceRow(e, pathId, n.name, index + 1))
    }
    const role =
      reach.distance === 0
        ? '分析入口'
        : n.type === 'UNKNOWN'
          ? '未确认引用'
          : n.type === 'EXTERNAL'
            ? '外部依赖'
            : '已关联对象'
    objectRows.push([
      pathId,
      n.name,
      label(types, n.type),
      n.sourcePath || '',
      role,
      reach.distance === 0 ? '入口' : reach.distance === 1 ? '直接' : '间接',
      reach.distance,
      label(statuses, n.status),
      text,
      n.key,
      String(n.sourceFileId ?? '')
    ])
  }
  const sheets: Sheet[] = [
    overview,
    { name: '对象清单', rows: objectRows, widths: [14, 23, 18, 64, 18, 14, 12, 24, 95, 35, 25] },
    {
      name: '关系证据',
      rows: evidenceRows,
      widths: [20, 14, 23, 12, 23, 23, 20, 27, 24, 64, 12, 64, 38, 35, 35, 25]
    }
  ]
  const safeName =
    root!.name
      .replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')
      .trim()
      .slice(0, 80) || '分析对象'
  return {
    bytes: workbook(sheets),
    fileName: `${safeName}_${direction}_${time(generatedAt).replace(/[-: ]/g, '')}.xlsx`
  }
}

function xml(value: string): string {
  const valid = Array.from(value)
    .filter((char) => {
      const n = char.codePointAt(0)!
      return (
        n === 9 ||
        n === 10 ||
        n === 13 ||
        (n >= 32 && n <= 0xd7ff) ||
        (n >= 0xe000 && n <= 0xfffd) ||
        (n >= 0x10000 && n <= 0x10ffff)
      )
    })
    .join('')
  if (valid.length > 32767)
    throw new Error('某项证据超出Excel单元格长度限制，请缩小分析范围后导出。')
  return valid
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}
function column(index: number): string {
  let result = ''
  for (let value = index + 1; value > 0; value = Math.floor((value - 1) / 26))
    result = String.fromCharCode(65 + ((value - 1) % 26)) + result
  return result
}
function worksheet(sheet: Sheet): string {
  const end = `${column(sheet.widths.length - 1)}${sheet.rows.length}`
  const rows = sheet.rows
    .map((row, i) => {
      const title = sheet.overview && i < 2,
        header = !sheet.overview && i === 0
      const height = sheet.overview
        ? i === 0
          ? 34
          : i === 1
            ? 48
            : i === 19
              ? 100
              : i >= 20 && i <= 24
                ? 78
                : 30
        : header
          ? 36
          : 44
      return `<row r="${i + 1}" ht="${height}" customHeight="1">${row
        .map((v, c) => {
          const style = header
            ? 1
            : title
              ? 2
              : sheet.overview && c === 0
                ? 3
                : sheet.overview && (i === 18 || i === 19)
                  ? 4
                  : typeof v === 'number'
                    ? 5
                    : 0
          const reference = `${column(c)}${i + 1}`
          // All source names/IDs remain literal strings; never create formulas or hyperlinks.
          return typeof v === 'number' && Number.isFinite(v)
            ? `<c r="${reference}" s="${style}"><v>${v}</v></c>`
            : `<c r="${reference}" s="${style}" t="inlineStr"><is><t xml:space="preserve">${xml(String(v))}</t></is></c>`
        })
        .join('')}</row>`
    })
    .join('')
  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><dimension ref="A1:${end}"/><sheetViews><sheetView workbookViewId="0" showGridLines="0">${sheet.overview ? '' : '<pane xSplit="1" ySplit="1" topLeftCell="B2" activePane="bottomRight" state="frozen"/>'}</sheetView></sheetViews><cols>${sheet.widths.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('')}</cols><sheetData>${rows}</sheetData>${sheet.overview ? '<mergeCells count="2"><mergeCell ref="A1:B1"/><mergeCell ref="A2:B2"/></mergeCells>' : `<autoFilter ref="A1:${end}"/>`}<pageMargins left="0.3" right="0.3" top="0.4" bottom="0.4" header="0.2" footer="0.2"/></worksheet>`
}
function workbook(sheets: Sheet[]): Uint8Array {
  const base = 'http://schemas.openxmlformats.org',
    files: [string, string][] = [
      [
        '[Content_Types].xml',
        `<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>${sheets.map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join('')}</Types>`
      ],
      [
        '_rels/.rels',
        `<?xml version="1.0"?><Relationships xmlns="${base}/package/2006/relationships"><Relationship Id="rId1" Type="${base}/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>`
      ],
      [
        'xl/workbook.xml',
        `<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="${base}/spreadsheetml/2006/main" xmlns:r="${base}/officeDocument/2006/relationships"><sheets>${sheets.map((s, i) => `<sheet name="${xml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join('')}</sheets></workbook>`
      ],
      [
        'xl/_rels/workbook.xml.rels',
        `<?xml version="1.0"?><Relationships xmlns="${base}/package/2006/relationships">${sheets.map((_, i) => `<Relationship Id="rId${i + 1}" Type="${base}/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join('')}<Relationship Id="styles" Type="${base}/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>`
      ],
      [
        'xl/styles.xml',
        `<?xml version="1.0"?><styleSheet xmlns="${base}/spreadsheetml/2006/main"><fonts count="4"><font><sz val="11"/><name val="Calibri"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Calibri"/></font><font><b/><color rgb="FF17365D"/><sz val="15"/><name val="Calibri"/></font><font><b/><color rgb="FF17365D"/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF17365D"/><bgColor indexed="64"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFFFF2CC"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="6">${[0, 1, 2, 3, 0, 0].map((font, i) => `<xf numFmtId="0" fontId="${font}" fillId="${i === 1 ? 2 : i === 4 ? 3 : 0}" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" horizontal="${i === 5 ? 'right' : 'left'}" wrapText="1"/></xf>`).join('')}</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>`
      ]
    ]
  sheets.forEach((sheet, i) => files.push([`xl/worksheets/sheet${i + 1}.xml`, worksheet(sheet)]))
  return zip(files)
}
const crcTable = Uint32Array.from({ length: 256 }, (_, i) => {
  let v = i
  for (let k = 0; k < 8; k++) v = v & 1 ? 0xedb88320 ^ (v >>> 1) : v >>> 1
  return v >>> 0
})
function zip(files: [string, string][]): Uint8Array {
  const encoder = new TextEncoder(),
    chunks: Uint8Array[] = [],
    central: Uint8Array[] = []
  let offset = 0,
    centralSize = 0
  for (const [path, content] of files) {
    const name = encoder.encode(path),
      bytes = encoder.encode(content)
    let crc = 0xffffffff
    for (const b of bytes) crc = crcTable[(crc ^ b) & 255] ^ (crc >>> 8)
    crc = (crc ^ 0xffffffff) >>> 0
    const local = new Uint8Array(30 + name.length),
      l = new DataView(local.buffer)
    l.setUint32(0, 0x04034b50, true)
    l.setUint16(4, 20, true)
    l.setUint16(6, 0x800, true)
    l.setUint16(12, 33, true)
    l.setUint32(14, crc, true)
    l.setUint32(18, bytes.length, true)
    l.setUint32(22, bytes.length, true)
    l.setUint16(26, name.length, true)
    local.set(name, 30)
    const entry = new Uint8Array(46 + name.length),
      e = new DataView(entry.buffer)
    e.setUint32(0, 0x02014b50, true)
    e.setUint16(4, 20, true)
    e.setUint16(6, 20, true)
    e.setUint16(8, 0x800, true)
    e.setUint16(14, 33, true)
    e.setUint32(16, crc, true)
    e.setUint32(20, bytes.length, true)
    e.setUint32(24, bytes.length, true)
    e.setUint16(28, name.length, true)
    e.setUint32(42, offset, true)
    entry.set(name, 46)
    chunks.push(local, bytes)
    central.push(entry)
    offset += local.length + bytes.length
    centralSize += entry.length
  }
  if (offset + centralSize > 32 * 1024 * 1024)
    throw new Error('报告超过32MB，请缩小分析范围后导出；未截断报告内容。')
  const end = new Uint8Array(22),
    view = new DataView(end.buffer)
  view.setUint32(0, 0x06054b50, true)
  view.setUint16(8, files.length, true)
  view.setUint16(10, files.length, true)
  view.setUint32(12, centralSize, true)
  view.setUint32(16, offset, true)
  const result = new Uint8Array(offset + centralSize + end.length)
  let position = 0
  for (const chunk of [...chunks, ...central, end]) {
    result.set(chunk, position)
    position += chunk.length
  }
  return result
}
