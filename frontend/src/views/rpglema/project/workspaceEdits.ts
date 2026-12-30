import { inject, onBeforeUnmount, provide, ref, computed, type InjectionKey, type Ref } from 'vue'
import { ElMessageBox } from 'element-plus'

interface EditSession {
  label: string
  dirty: Ref<boolean>
  saving: Ref<boolean>
  save: () => Promise<unknown>
  discard: () => void
}
const editKey: InjectionKey<Set<EditSession>> = Symbol('rpglema-workspace-edits')

export const confirmEdits = async (sessions: Iterable<EditSession>): Promise<boolean> => {
  for (const session of sessions) {
    if (session.saving.value) return false
    if (!session.dirty.value) continue
    try {
      await ElMessageBox.confirm(
        `${session.label}有未保存修改，请选择如何继续。关闭此提示可继续编辑。`,
        '未保存修改',
        {
          confirmButtonText: '保存后继续',
          cancelButtonText: '放弃修改并继续',
          distinguishCancelAndClose: true,
          closeOnClickModal: false,
          type: 'warning'
        }
      )
    } catch (action) {
      if (action !== 'cancel') return false
      session.discard()
      continue
    }
    try {
      await session.save()
    } catch {
      return false
    }
    if (session.dirty.value || session.saving.value) return false
  }
  return true
}

export const provideWorkspaceEdits = () => {
  const sessions = new Set<EditSession>()
  provide(editKey, sessions)
  const beforeUnload = (event: BeforeUnloadEvent) => {
    if (![...sessions].some((s) => s.dirty.value || s.saving.value)) return
    event.preventDefault()
    event.returnValue = ''
  }
  window.addEventListener('beforeunload', beforeUnload)
  onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload))
  let pending = false
  return async () => {
    if (pending) return false
    pending = true
    try {
      return await confirmEdits(sessions)
    } finally {
      pending = false
    }
  }
}

export const useWorkspaceEdit = (
  label: string,
  visible: Ref<boolean>,
  value: () => unknown,
  save: () => Promise<unknown>
) => {
  const baseline = ref('')
  const saving = ref(false)
  const capture = () => {
    baseline.value = JSON.stringify(value())
  }
  const dirty = computed(() => visible.value && JSON.stringify(value()) !== baseline.value)
  const session: EditSession = {
    label,
    dirty,
    saving,
    save,
    discard: () => {
      visible.value = false
    }
  }
  const sessions = inject(editKey, undefined)
  sessions?.add(session)
  onBeforeUnmount(() => sessions?.delete(session))
  const close = async (done?: () => void) => {
    if (!(await confirmEdits([session]))) return
    visible.value = false
    if (typeof done === 'function') done()
  }
  return { capture, saving, close }
}
