import { marked } from 'marked'
import DOMPurify from 'dompurify'

marked.setOptions({
  breaks: true,
  gfm: true
})

const ESCAPE_PATTERN = /\\n|\\"|\\t|\\r/

/**
 * 兼容历史数据：部分链路会把换行/引号转义后透传（如 `\n`、`\"`），先还原再渲染。
 */
export function normalizeText(text) {
  if (text === null || text === undefined) return ''
  let value = String(text)
  if (ESCAPE_PATTERN.test(value)) {
    value = value
      .replace(/\\r\\n/g, '\n')
      .replace(/\\n/g, '\n')
      .replace(/\\t/g, '\t')
      .replace(/\\"/g, '"')
  }
  // 连续空行压缩，避免气泡被撑得过大
  return value.replace(/\n{3,}/g, '\n\n').trim()
}

/**
 * 把 Agent 的 "Step N: xxx" 前缀转成 Markdown 小标题，便于视觉分层。
 */
function decorateSteps(text) {
  return text.replace(/^Step\s+(\d+):\s*/gm, (_, step) => `#### 第 ${step} 步\n\n`)
}

/**
 * Markdown -> 安全的 HTML。
 */
export function renderMarkdown(text) {
  const normalized = decorateSteps(normalizeText(text))
  const html = marked.parse(normalized)
  return DOMPurify.sanitize(html, { USE_PROFILES: { html: true } })
}

/**
 * 纯文本渲染（用户输入不做 Markdown 解析，避免被当成格式）。
 */
export function renderPlainText(text) {
  return DOMPurify.sanitize(normalizeText(text))
}
