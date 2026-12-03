<template>
  <div class="message-content" :class="{ 'is-collapsed': collapsible && !expanded }">
    <div class="md-body" v-html="html"></div>

    <button v-if="collapsible" type="button" class="toggle-btn" @click="expanded = !expanded">
      {{ expanded ? '收起' : '展开全文' }}
    </button>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { renderMarkdown, renderPlainText } from '../utils/markdown'

const props = defineProps({
  content: {
    type: String,
    default: ''
  },
  markdown: {
    type: Boolean,
    default: true
  },
  // 流式输出中的消息不折叠
  streaming: {
    type: Boolean,
    default: false
  }
})

const COLLAPSE_THRESHOLD = 700
const expanded = ref(false)

const html = computed(() => (props.markdown ? renderMarkdown(props.content) : renderPlainText(props.content)))

const collapsible = computed(() => !props.streaming && (props.content || '').length > COLLAPSE_THRESHOLD)

// 流式结束或内容变化时重置折叠状态
watch(
  () => props.streaming,
  (streaming) => {
    if (streaming) expanded.value = false
  }
)
</script>

<style scoped>
.message-content {
  position: relative;
  font-size: 15px;
  line-height: 1.7;
  color: inherit;
  word-break: break-word;
}

.is-collapsed {
  max-height: 280px;
  overflow: hidden;
}

.is-collapsed::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 56px;
  background: linear-gradient(180deg, rgba(233, 233, 235, 0), rgba(233, 233, 235, 0.95));
  pointer-events: none;
}

.toggle-btn {
  display: inline-block;
  margin-top: 8px;
  padding: 2px 10px;
  font-size: 12px;
  color: #3f51b5;
  background: #fff;
  border: 1px solid #c7d2fe;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
}

.toggle-btn:hover {
  background: #eef2ff;
}

/* Markdown 正文样式 */
.md-body :deep(h1),
.md-body :deep(h2),
.md-body :deep(h3),
.md-body :deep(h4) {
  margin: 12px 0 8px;
  font-weight: 600;
  line-height: 1.4;
  color: #1f2937;
}

.md-body :deep(h1) {
  font-size: 19px;
}
.md-body :deep(h2) {
  font-size: 17px;
}
.md-body :deep(h3) {
  font-size: 16px;
}
.md-body :deep(h4) {
  font-size: 15px;
}

.md-body :deep(p) {
  margin: 6px 0;
}

.md-body :deep(strong) {
  color: #111827;
  font-weight: 600;
}

.md-body :deep(ul),
.md-body :deep(ol) {
  margin: 6px 0 6px 4px;
  padding-left: 20px;
}

.md-body :deep(li) {
  margin: 3px 0;
}

.md-body :deep(li::marker) {
  color: #6366f1;
}

.md-body :deep(blockquote) {
  margin: 8px 0;
  padding: 8px 12px;
  border-left: 3px solid #a5b4fc;
  background: rgba(238, 242, 255, 0.7);
  border-radius: 0 6px 6px 0;
  color: #475569;
  font-size: 13px;
}

.md-body :deep(hr) {
  margin: 12px 0;
  border: none;
  border-top: 1px dashed #cbd5e1;
}

.md-body :deep(code) {
  padding: 1px 5px;
  font-size: 13px;
  background: #eef2f7;
  border-radius: 4px;
  font-family: 'Consolas', 'Courier New', monospace;
}

.md-body :deep(pre) {
  margin: 8px 0;
  padding: 10px 12px;
  background: #0f172a;
  color: #e2e8f0;
  border-radius: 6px;
  overflow-x: auto;
  font-size: 13px;
}

.md-body :deep(pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}

.md-body :deep(table) {
  width: 100%;
  margin: 8px 0;
  border-collapse: collapse;
  font-size: 13px;
}

.md-body :deep(th),
.md-body :deep(td) {
  padding: 6px 10px;
  border: 1px solid #d7dbe3;
  text-align: left;
}

.md-body :deep(th) {
  background: #f3f4f6;
  font-weight: 600;
}

.md-body :deep(table tr:nth-child(even) td) {
  background: #fafbfc;
}

.md-body :deep(a) {
  color: #3f51b5;
  text-decoration: none;
}

.md-body :deep(a:hover) {
  text-decoration: underline;
}

.md-body :deep(*:first-child) {
  margin-top: 0;
}

.md-body :deep(*:last-child) {
  margin-bottom: 0;
}
</style>
