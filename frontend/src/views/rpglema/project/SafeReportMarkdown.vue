<template>
  <div class="safe-report-markdown" v-dompurify-html="renderedMarkdown"></div>
</template>

<script setup lang="ts">
import MarkdownIt from 'markdown-it'

defineOptions({ name: 'RpglemaSafeReportMarkdown' })

const props = defineProps<{ content: string }>()

const markdown = new MarkdownIt({
  html: false,
  linkify: false,
  typographer: false
})

// Reports never fetch images from their preview. Preserve the alt text as evidence instead.
markdown.renderer.rules.image = (tokens, index) =>
  markdown.utils.escapeHtml(tokens[index].content || '[图片]')

const renderedMarkdown = computed(() => markdown.render(props.content))
</script>

<style scoped lang="scss">
.safe-report-markdown {
  max-width: 100%;
  overflow-wrap: anywhere;
  line-height: 1.65;

  :deep(pre) {
    padding: 12px;
    overflow: auto;
    background: var(--el-fill-color-light);
    border-radius: 4px;
  }

  :deep(table) {
    display: block;
    max-width: 100%;
    overflow: auto;
    border-collapse: collapse;
  }

  :deep(th),
  :deep(td) {
    padding: 6px 10px;
    border: 1px solid var(--el-border-color);
  }
}
</style>
