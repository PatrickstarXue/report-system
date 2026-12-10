<template>
  <div>
    <el-card>
      <template #header>
        <div class="card-head">
          <span class="page-title">智能协同</span>
          <span class="ai-status">
            <span>{{ status.model || '—' }}</span>
            <el-tag v-if="!status.enabled" size="small" type="info">未启用</el-tag>
            <el-tag v-else-if="!status.configured" size="small" type="warning">未配置密钥</el-tag>
            <el-tag v-else size="small" type="success">可用</el-tag>
          </span>
        </div>
      </template>

      <!-- 报送简报 -->
      <div v-if="scene === 'brief'">
        <div class="toolbar">
          <el-button size="small" type="primary" :loading="briefLoading" @click="generateBrief">
            {{ brief.exists ? '重新生成' : '生成简报' }}
          </el-button>
          <span v-if="brief.exists" class="meta">{{ brief.generateTime }} · {{ brief.generateBy || '—' }}</span>
        </div>
        <div v-if="brief.errorMessage" class="error">{{ brief.errorMessage }}</div>
        <div v-if="brief.content" class="md" v-html="renderMarkdown(brief.content)"></div>
        <div v-else class="muted">—</div>
        <div v-if="brief.stats" class="tags">
          <el-tag size="small" effect="plain">模块 {{ brief.stats.moduleCount }}</el-tag>
          <el-tag size="small" effect="plain">报表 {{ brief.stats.modelCount }}</el-tag>
          <el-tag size="small" type="success" effect="plain">已完成 {{ brief.stats.completedModules }}</el-tag>
          <el-tag size="small" type="warning" effect="plain">进行中 {{ brief.stats.activeModules }}</el-tag>
          <el-tag size="small" type="info" effect="plain">未开始 {{ brief.stats.notStartedModules }}</el-tag>
          <el-tag v-if="brief.stats.failedModelCount" size="small" type="danger" effect="plain">失败 {{ brief.stats.failedModelCount }}</el-tag>
          <el-tag v-if="brief.stats.validationFailedCount" size="small" type="danger" effect="plain">校验未通过 {{ brief.stats.validationFailedCount }}</el-tag>
          <el-tag size="small" effect="plain">待办 {{ brief.stats.pendingTaskCount }}</el-tag>
          <el-tag v-if="brief.stats.overdueTaskCount" size="small" type="danger" effect="plain">超期 {{ brief.stats.overdueTaskCount }}</el-tag>
        </div>
      </div>

      <!-- 校验失败归因 -->
      <div v-else-if="scene === 'validation'">
        <div class="toolbar">
          <el-select v-model="validation.modelId" placeholder="选择报表" filterable size="small" style="width:280px" @change="loadValidation">
            <el-option v-for="o in validation.options" :key="o.MODEL_ID + '|' + o.PERIOD"
              :label="`${o.MODEL_NAME || o.MODEL_ID} · ${o.PERIOD}（${o.FAIL_COUNT} 条）`"
              :value="o.MODEL_ID + '|' + o.PERIOD" />
          </el-select>
          <el-button size="small" type="primary" :loading="validation.loading"
            :disabled="!validation.modelId" @click="analyzeValidation">归因分析</el-button>
          <span v-if="validation.result?.summary" class="meta">{{ validation.result.summary }}</span>
        </div>
        <div v-if="validation.result?.errorMessage" class="error">{{ validation.result.errorMessage }}</div>
        <div v-if="validation.result?.content" class="md" v-html="renderMarkdown(validation.result.content)"></div>
        <el-table v-if="validation.result?.detail?.length" :data="validation.result.detail" border size="small" style="margin-top:10px">
          <el-table-column prop="RULE_CODE" label="规则编号" width="140" show-overflow-tooltip />
          <el-table-column prop="RULE_NAME" label="规则名称" min-width="160" show-overflow-tooltip />
          <el-table-column prop="FIELD_CODE" label="字段" width="120" show-overflow-tooltip />
          <el-table-column prop="FAIL_COUNT" label="未通过" width="80" align="right" />
          <el-table-column prop="ERROR_MSG" label="错误说明" min-width="200" show-overflow-tooltip />
        </el-table>
        <div v-else-if="!validation.options.length" class="muted">当前没有校验未通过的记录</div>
      </div>

      <!-- 审批预审 -->
      <div v-else-if="scene === 'review'">
        <div class="toolbar">
          <el-select v-model="review.modelId" placeholder="选择报表与期次" filterable size="small" style="width:320px" @change="loadReview">
            <el-option v-for="o in review.options" :key="o.MODEL_ID + '|' + o.PERIOD"
              :label="`${o.MODEL_NAME || o.MODEL_ID} · ${o.PERIOD}（${o.GEN_STATUS}，${o.ROW_CNT || 0} 行）`"
              :value="o.MODEL_ID + '|' + o.PERIOD" />
          </el-select>
          <el-button size="small" type="primary" :loading="review.loading"
            :disabled="!review.modelId" @click="analyzeReview">生成预审要点</el-button>
          <span v-if="review.result?.summary" class="meta">{{ review.result.summary }}</span>
        </div>
        <div v-if="review.result?.errorMessage" class="error">{{ review.result.errorMessage }}</div>
        <div v-if="review.result?.content" class="md" v-html="renderMarkdown(review.result.content)"></div>
        <div v-else-if="!review.options.length" class="muted">当前没有报表生成记录</div>
      </div>

      <!-- 知识问答 -->
      <div v-else-if="scene === 'qa'">
        <div class="toolbar">
          <el-input v-model="qa.question" placeholder="输入问题" size="small" style="width:420px"
            @keyup.enter="askQa" />
          <el-button size="small" type="primary" :loading="qa.loading" :disabled="!qa.question.trim()" @click="askQa">提问</el-button>
          <el-button size="small" @click="qa.docDialog = true">知识库文档</el-button>
          <span v-if="qa.result?.summary" class="meta">{{ qa.result.summary }}</span>
        </div>
        <div v-if="qa.result?.errorMessage" class="error">{{ qa.result.errorMessage }}</div>
        <div v-if="qa.result?.content" class="md" v-html="renderMarkdown(qa.result.content)"></div>

        <el-dialog v-model="qa.docDialog" title="知识库文档" width="760px">
          <div class="toolbar">
            <el-input v-model="qa.docName" placeholder="文档名称" size="small" style="width:220px" />
            <el-input v-model="qa.docType" placeholder="类型（制度/填报说明/问询记录）" size="small" style="width:220px" />
            <el-button size="small" type="primary" :loading="qa.docSaving"
              :disabled="!qa.docName.trim() || !qa.docContent.trim()" @click="addDoc">新增</el-button>
          </div>
          <el-input v-model="qa.docContent" type="textarea" :rows="6" placeholder="粘贴文档正文，系统自动分块入库" />
          <el-table :data="qa.docs" border size="small" style="margin-top:10px" max-height="260">
            <el-table-column prop="DOC_NAME" label="文档名称" min-width="200" show-overflow-tooltip />
            <el-table-column prop="DOC_TYPE" label="类型" width="120" show-overflow-tooltip />
            <el-table-column prop="CHUNK_COUNT" label="分块" width="70" align="right" />
            <el-table-column prop="CREATE_TIME" label="入库时间" width="160" />
            <el-table-column label="操作" width="80" align="center">
              <template #default="{ row }">
                <el-button link type="danger" @click="removeDoc(row.ID)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-dialog>
      </div>

      <!-- 新规变更拆解 -->
      <div v-else-if="scene === 'change'">
        <div class="toolbar">
          <el-select v-model="change.moduleId" placeholder="选择模块" filterable size="small" style="width:260px" @change="loadPlans">
            <el-option v-for="m in change.modules" :key="m.ID" :label="m.MODULE_NAME" :value="m.ID" />
          </el-select>
          <el-button size="small" type="primary" :loading="change.loading"
            :disabled="!change.moduleId || !change.document.trim()" @click="analyzeChange">拆解</el-button>
          <span v-if="change.result?.summary" class="meta">{{ change.result.summary }}</span>
        </div>
        <el-input v-model="change.document" type="textarea" :rows="6" placeholder="粘贴监管发文或填报说明节选" />
        <div v-if="change.result?.errorMessage" class="error">{{ change.result.errorMessage }}</div>
        <div v-if="change.result?.content" class="md" v-html="renderMarkdown(change.result.content)"></div>

        <el-table :data="change.plans" border size="small" style="margin-top:10px">
          <el-table-column prop="CHANGE_TYPE" label="变更类型" width="110" />
          <el-table-column prop="TARGET_NAME" label="目标对象" min-width="160" show-overflow-tooltip />
          <el-table-column prop="CURRENT_VALUE" label="现状" min-width="160" show-overflow-tooltip />
          <el-table-column prop="SUGGEST_VALUE" label="建议值" min-width="160" show-overflow-tooltip />
          <el-table-column prop="REASON" label="理由" min-width="160" show-overflow-tooltip />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.STATUS === 'CONFIRMED' ? 'success' : row.STATUS === 'REJECTED' ? 'info' : 'warning'">
                {{ row.STATUS === 'CONFIRMED' ? '已确认' : row.STATUS === 'REJECTED' ? '已驳回' : '待确认' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" align="center">
            <template #default="{ row }">
              <template v-if="row.STATUS === 'PENDING'">
                <el-button link type="primary" @click="confirmPlan(row.ID, 'CONFIRMED')">确认</el-button>
                <el-button link type="danger" @click="confirmPlan(row.ID, 'REJECTED')">驳回</el-button>
              </template>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '../../utils/request'
import { renderMarkdown } from '../../utils/markdown'

const route = useRoute()
const router = useRouter()

const scene = ref(route.query.scene || 'brief')
const status = ref({})

const brief = ref({})
const briefLoading = ref(false)

const validation = reactive({ options: [], modelId: '', loading: false, result: null })
const review = reactive({ options: [], modelId: '', loading: false, result: null })
const qa = reactive({
  question: '', loading: false, result: null,
  docs: [], docDialog: false, docName: '', docType: '', docContent: '', docSaving: false
})
const change = reactive({
  modules: [], moduleId: '', document: '', loading: false, result: null, plans: []
})

const AI_TIMEOUT = 180000

onMounted(async () => {
  await loadStatus()
  await onSceneChange(scene.value)
})

watch(() => route.query.scene, v => {
  if (v && v !== scene.value) { scene.value = v; onSceneChange(v) }
})

function onSceneChange(name) {
  if (route.query.scene !== name) {
    router.replace({ path: '/ai/center', query: { scene: name } })
  }
  if (name === 'brief') return loadBrief()
  if (name === 'validation') return loadValidationOptions()
  if (name === 'review') return loadReviewOptions()
  if (name === 'qa') return loadDocs()
  if (name === 'change') return loadChangeModules()
}

async function loadStatus() {
  try { status.value = (await request.get('/ai/status')).data || {} } catch { status.value = {} }
}

// ---------- 简报 ----------
async function loadBrief() {
  try { brief.value = (await request.get('/ai/brief/latest', { timeout: 60000 })).data || {} } catch { brief.value = {} }
}
async function generateBrief() {
  briefLoading.value = true
  try { brief.value = (await request.post('/ai/brief/generate', {}, { timeout: AI_TIMEOUT })).data || {} }
  finally { briefLoading.value = false }
}

// ---------- 校验归因 ----------
async function loadValidationOptions() {
  try { validation.options = (await request.get('/ai/validation/options')).data || [] } catch { validation.options = [] }
}
function splitKey(v) { const i = v.lastIndexOf('|'); return [v.slice(0, i), v.slice(i + 1)] }
async function loadValidation() {
  validation.result = null
  if (!validation.modelId) return
  const [modelId, period] = splitKey(validation.modelId)
  try {
    validation.result = (await request.get('/ai/validation/latest', { params: { modelId, period } })).data
  } catch { validation.result = null }
}
async function analyzeValidation() {
  if (!validation.modelId) return
  const [modelId, period] = splitKey(validation.modelId)
  validation.loading = true
  try {
    validation.result = (await request.post('/ai/validation/analyze', null,
      { params: { modelId, period }, timeout: AI_TIMEOUT })).data
  } finally { validation.loading = false }
}

// ---------- 审批预审 ----------
async function loadReviewOptions() {
  try { review.options = (await request.get('/ai/review/options')).data || [] } catch { review.options = [] }
}
async function loadReview() {
  review.result = null
  if (!review.modelId) return
  const [modelId, period] = splitKey(review.modelId)
  try {
    review.result = (await request.get('/ai/review/latest', { params: { modelId, period } })).data
  } catch { review.result = null }
}
async function analyzeReview() {
  if (!review.modelId) return
  const [modelId, period] = splitKey(review.modelId)
  review.loading = true
  try {
    review.result = (await request.post('/ai/review/analyze', null,
      { params: { modelId, period }, timeout: AI_TIMEOUT })).data
  } finally { review.loading = false }
}

// ---------- 知识问答 ----------
async function loadDocs() {
  try { qa.docs = (await request.get('/ai/qa/docs')).data || [] } catch { qa.docs = [] }
}
async function askQa() {
  const q = qa.question.trim()
  if (!q || qa.loading) return
  qa.loading = true
  try { qa.result = (await request.post('/ai/qa/ask', { question: q }, { timeout: AI_TIMEOUT })).data }
  finally { qa.loading = false }
}
async function addDoc() {
  qa.docSaving = true
  try {
    await request.post('/ai/qa/doc', {
      docName: qa.docName.trim(), docType: qa.docType.trim() || null, content: qa.docContent
    })
    qa.docName = ''; qa.docType = ''; qa.docContent = ''
    await loadDocs()
  } finally { qa.docSaving = false }
}
async function removeDoc(docId) {
  await request.delete(`/ai/qa/doc/${docId}`)
  await loadDocs()
}

// ---------- 新规拆解 ----------
async function loadChangeModules() {
  try { change.modules = (await request.get('/ai/change/modules')).data || [] } catch { change.modules = [] }
  await loadPlans()
}
async function loadPlans() {
  try {
    change.plans = (await request.get('/ai/change/plans',
      { params: change.moduleId ? { moduleId: change.moduleId } : {} })).data || []
  } catch { change.plans = [] }
}
async function analyzeChange() {
  if (!change.moduleId || !change.document.trim()) return
  change.loading = true
  try {
    change.result = (await request.post('/ai/change/analyze',
      { moduleId: change.moduleId, document: change.document }, { timeout: AI_TIMEOUT })).data
    await loadPlans()
  } finally { change.loading = false }
}
async function confirmPlan(planId, statusValue) {
  await request.post(`/ai/change/plan/${planId}/confirm`, null, { params: { status: statusValue } })
  await loadPlans()
}
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.page-title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.ai-status { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--wb-ink-3); }
.toolbar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 10px; }
.meta { font-size: 12px; color: var(--wb-ink-3); }
.error { font-size: 13px; color: #d03050; margin-bottom: 8px; }
.muted { color: var(--wb-ink-4); font-size: 13px; }
.tags { display: flex; gap: 6px; flex-wrap: wrap; margin-top: 10px; }
.md { font-size: 13px; line-height: 1.75; color: var(--wb-ink); word-break: break-word; }
.md :deep(h3), .md :deep(h4), .md :deep(h5) { margin: 12px 0 6px; font-size: 14px; font-weight: 600; }
.md :deep(p) { margin: 6px 0; }
.md :deep(ul), .md :deep(ol) { margin: 6px 0; padding-left: 20px; }
.md :deep(li) { margin: 3px 0; }
.md :deep(strong) { font-weight: 600; }
.md :deep(code) { padding: 1px 4px; border-radius: 3px; background: var(--wb-bg-soft); font-size: 12px; }
</style>
