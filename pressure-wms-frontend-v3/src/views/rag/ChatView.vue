<template>
  <el-card shadow="never" class="chat-card" :body-style="{ padding: 0, height: 'calc(100% - 56px)' }">
    <template #header>
      <div class="card-head">
        <div class="head-left">
          <el-tooltip v-if="!historyOpen" content="展开历史会话" placement="bottom">
            <el-button size="small" text circle @click="historyOpen = true">
              <el-icon><Expand /></el-icon>
            </el-button>
          </el-tooltip>
          <span class="title">智能知识库问答</span>
        </div>
        <div class="controls">
          <el-radio-group v-model="mode" size="small">
            <el-radio-button value="hybrid">混合 (GraphRAG)</el-radio-button>
            <el-radio-button value="rag">纯向量 RAG</el-radio-button>
            <el-radio-button value="graph">纯图谱</el-radio-button>
          </el-radio-group>
          <el-button size="small" type="danger" plain @click="handleClear">清空当前会话</el-button>
        </div>
      </div>
    </template>

    <div class="chat-body">
      <!-- 可收起/展开的历史会话侧栏 -->
      <aside class="history-pane" :class="{ collapsed: !historyOpen }">
        <div class="history-top">
          <div class="history-title-wrap">
            <span>历史会话</span>
            <el-tooltip content="收起历史会话" placement="right">
              <el-button size="small" text circle @click="historyOpen = false">
                <el-icon><Fold /></el-icon>
              </el-button>
            </el-tooltip>
          </div>
          <el-button type="primary" link size="small" @click="createNewSession">+ 新会话</el-button>
        </div>
        <div class="history-search">
          <el-input
            v-model="sessionKeyword"
            size="small"
            placeholder="搜索历史会话..."
            clearable
            @keyup.enter="loadSessions"
            @clear="loadSessions"
          />
        </div>
        <div class="history-list">
          <div
            v-for="s in sessions"
            :key="s.sessionId"
            class="session-item"
            :class="{ active: s.sessionId === sessionId }"
            :title="s.title || s.lastQuestion || s.sessionId"
            @click="selectSession(s.sessionId)"
          >
            {{ s.title || s.lastQuestion || s.sessionId }}
          </div>
          <el-empty v-if="sessions.length === 0" description="暂无会话" :image-size="50" />
        </div>
      </aside>

      <!-- 主问答区域 -->
      <section class="qa-pane">
        <div class="message-list">
          <div v-for="(m, idx) in messages" :key="idx" class="msg-item" :class="m.role">
            <div class="msg-bubble">
              <div class="msg-role">{{ m.role === 'user' ? '我' : '知识库助手' }}</div>
              <div class="msg-text">{{ m.content }}</div>
              <el-collapse v-if="m.citations && m.citations.length > 0" class="citations-box">
                <el-collapse-item :title="`来源引用 (${m.citations.length})`">
                  <div v-for="(c, ci) in m.citations" :key="ci" class="citation-item">
                    <strong>{{ c.filename || c.source || `片段 ${ci + 1}` }}</strong>
                    <span v-if="c.score != null">（相关度 {{ Number(c.score).toFixed(2) }}）</span>
                    <div class="citation-snippet">{{ c.content || c.snippet || '' }}</div>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </div>
          </div>
          <el-empty v-if="messages.length === 0" description="请输入关于仓储流程或私有文档的问题" :image-size="80" />
        </div>

        <div class="input-bar">
          <el-input
            v-model="question"
            placeholder="输入问题，按 Enter 发送..."
            :disabled="sending"
            @keyup.enter="handleSend"
          />
          <el-button type="primary" :loading="sending" @click="handleSend">发送</el-button>
        </div>
      </section>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ragChatApi, ragHistoryApi, ragSessionsApi, ragClearHistoryApi } from '@/api/rag'

const historyOpen = ref(true)
const sessionKeyword = ref('')
const sessionId = ref(`sess-${Date.now()}`)
const mode = ref('hybrid')
const question = ref('')
const sending = ref(false)
const sessions = ref([])
const messages = ref([])

async function loadSessions() {
  const res = await ragSessionsApi(sessionKeyword.value.trim()).catch(() => ({ data: [] }))
  sessions.value = Array.isArray(res.data) ? res.data : []
}

async function selectSession(id) {
  sessionId.value = id
  const res = await ragHistoryApi(id).catch(() => ({ data: [] }))
  const list = Array.isArray(res.data) ? res.data : []
  messages.value = list.map(item => ({
    role: item.role === 'user' ? 'user' : 'assistant',
    content: item.content || item.answer || item.question || ''
  }))
}

function createNewSession() {
  sessionId.value = `sess-${Date.now()}`
  messages.value = []
}

async function handleSend() {
  const q = question.value.trim()
  if (!q || sending.value) return
  messages.value.push({ role: 'user', content: q })
  question.value = ''
  sending.value = true
  try {
    const res = await ragChatApi({ sessionId: sessionId.value, question: q, mode: mode.value })
    const answer = res.data?.answer || res.data?.content || '未获取到回答'
    const citations = res.data?.citations || res.data?.sources || []
    messages.value.push({ role: 'assistant', content: answer, citations })
    loadSessions()
  } catch (e) {
    messages.value.push({ role: 'assistant', content: `请求失败：${e.message || '请稍后重试'}` })
  } finally {
    sending.value = false
  }
}

async function handleClear() {
  await ragClearHistoryApi(sessionId.value)
  messages.value = []
  ElMessage.success('会话历史已清空')
  loadSessions()
}

onMounted(loadSessions)
</script>

<style scoped lang="scss">
.chat-card {
  height: calc(100vh - 104px);
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.head-left {
  display: flex;
  align-items: center;
  gap: 10px;
  .title {
    font-weight: 600;
    color: #1f2d3d;
  }
}
.controls {
  display: flex;
  gap: 10px;
  align-items: center;
}
.chat-body {
  display: flex;
  height: 100%;
  overflow: hidden;
}
.history-pane {
  width: 240px;
  flex-shrink: 0;
  border-right: 1px solid #e6ebf1;
  background: #fafbfc;
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease, opacity 0.2s ease;
  overflow: hidden;
  &.collapsed {
    width: 0;
    border-right: none;
    opacity: 0;
  }
}
.history-top {
  padding: 12px 14px;
  border-bottom: 1px solid #edf1f5;
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  font-weight: 600;
  color: #4a5568;
}
.history-title-wrap {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.history-search {
  padding: 8px 8px 0;
}
.history-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}
.citations-box {
  margin-top: 8px;
  background: #ffffff;
  border-radius: 6px;
  padding: 0 8px;
}
.citation-item {
  font-size: 12px;
  color: #4a5568;
  margin-bottom: 6px;
}
.citation-snippet {
  color: #6b778c;
  margin-top: 2px;
}
.session-item {
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  margin-bottom: 6px;
  font-size: 13px;
  color: #3d4852;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  &:hover {
    background: #eef3f8;
  }
  &.active {
    background: #e6f2ff;
    color: #2c4a63;
    font-weight: 600;
  }
}
.qa-pane {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  padding: 16px;
}
.message-list {
  flex: 1;
  overflow-y: auto;
  padding-right: 6px;
  margin-bottom: 12px;
}
.msg-item {
  display: flex;
  margin-bottom: 12px;
  &.user {
    justify-content: flex-end;
    .msg-bubble {
      background: #2c4a63;
      color: #fff;
    }
  }
  &.assistant {
    justify-content: flex-start;
    .msg-bubble {
      background: #f5f7fa;
      color: #1f2d3d;
    }
  }
}
.msg-bubble {
  max-width: 78%;
  padding: 10px 14px;
  border-radius: 8px;
  white-space: pre-wrap;
  line-height: 1.6;
  font-size: 14px;
}
.msg-role {
  font-size: 12px;
  opacity: 0.75;
  margin-bottom: 4px;
}
.input-bar {
  display: flex;
  gap: 10px;
}
</style>
