<template>
  <div>
    <el-row :gutter="12" style="margin-bottom:12px">
      <el-col :span="6"><el-card shadow="never"><div class="stat">
        <span class="stat-num">{{ stats.moduleCount || 0 }}</span><span class="stat-label">报送模块</span>
      </div></el-card></el-col>
      <el-col :span="6"><el-card shadow="never"><div class="stat">
        <span class="stat-num">{{ stats.modelCount || 0 }}</span><span class="stat-label">报表总数</span>
      </div></el-card></el-col>
      <el-col :span="6"><el-card shadow="never"><div class="stat">
        <span class="stat-num success">{{ stats.completedModules || 0 }}</span><span class="stat-label">已完成模块</span>
      </div></el-card></el-col>
      <el-col :span="6"><el-card shadow="never"><div class="stat">
        <span class="stat-num warning">{{ stats.activeModules || 0 }}</span><span class="stat-label">进行中模块</span>
      </div></el-card></el-col>
    </el-row>

    <el-card>
      <template #header>
        <div class="card-head">
          <span class="page-title">报送全景</span>
          <div>
            <el-select v-model="query.regulator" clearable placeholder="监管分类" size="small" style="width:150px">
              <el-option v-for="o in regulators" :key="o" :label="o" :value="o" />
            </el-select>
            <el-select v-model="query.status" clearable placeholder="报送状态" size="small" style="width:130px">
              <el-option v-for="o in statuses" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-button size="small" @click="load">刷新</el-button>
          </div>
        </div>
      </template>

      <el-row :gutter="12">
        <el-col v-for="m in filtered" :key="m.moduleId" :span="12" style="margin-bottom:12px">
          <el-card shadow="never" class="module-card">
            <template #header>
              <div class="module-head">
                <span class="module-name">{{ m.moduleName }}</span>
                <el-tag size="small" :type="statusType(m.status)">{{ m.statusLabel }}</el-tag>
              </div>
            </template>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="监管分类">{{ m.regulatorLabel }}</el-descriptions-item>
              <el-descriptions-item label="报送频率">{{ m.cycleLabel }}<span v-if="m.deadline" class="deadline">（截止 {{ m.deadline }}）</span></el-descriptions-item>
              <el-descriptions-item label="当期期次">{{ m.period || '—' }}</el-descriptions-item>
              <el-descriptions-item label="报表张数">{{ m.modelCount }}</el-descriptions-item>
              <el-descriptions-item label="责任部门" :span="2">
                <span v-if="m.deptNames && m.deptNames.length">{{ m.deptNames.join('、') }}</span>
                <span v-else class="muted">—</span>
              </el-descriptions-item>
              <el-descriptions-item label="负责人" :span="2">
                <div v-if="m.owners.length" class="people">
                  <div v-for="p in m.owners" :key="p.userId" class="person">
                    <span class="p-name">{{ p.name }}</span>
                    <span class="p-contact">电话 {{ p.mobile || '—' }}</span>
                    <span class="p-contact">邮箱 {{ p.email || '—' }}</span>
                  </div>
                </div>
                <span v-else class="muted">—</span>
              </el-descriptions-item>
              <el-descriptions-item label="经办人" :span="2">
                <div v-if="m.fillers.length" class="people">
                  <div v-for="p in m.fillers" :key="p.userId" class="person">
                    <span class="p-name">{{ p.name }}</span>
                    <span class="p-contact">电话 {{ p.mobile || '—' }}</span>
                    <span class="p-contact">邮箱 {{ p.email || '—' }}</span>
                  </div>
                </div>
                <span v-else class="muted">—</span>
              </el-descriptions-item>
              <el-descriptions-item label="审批人" :span="2">
                <div v-if="m.approvers.length" class="people">
                  <div v-for="p in m.approvers" :key="p.userId" class="person">
                    <span class="p-name">{{ p.name }}</span>
                    <span class="p-contact">电话 {{ p.mobile || '—' }}</span>
                    <span class="p-contact">邮箱 {{ p.email || '—' }}</span>
                  </div>
                </div>
                <span v-else class="muted">—</span>
              </el-descriptions-item>
              <el-descriptions-item label="报送内容" :span="2">
                <span v-if="m.modelNames.length">{{ m.modelNames.join('、') }}</span><span v-else class="muted">—</span>
              </el-descriptions-item>
            </el-descriptions>
            <div class="progress">
              <el-tag size="small" type="success" effect="plain">完成 {{ m.completedCount }}</el-tag>
              <el-tag size="small" type="warning" effect="plain">经办 {{ m.operatingCount }}</el-tag>
              <el-tag size="small" effect="plain">审核 {{ m.reviewingCount }}</el-tag>
              <el-tag v-if="m.failedCount" size="small" type="danger" effect="plain">失败 {{ m.failedCount }}</el-tag>
              <el-tag size="small" type="info" effect="plain">未报 {{ Math.max(0, m.modelCount - m.completedCount - m.operatingCount - m.reviewingCount - m.failedCount) }}</el-tag>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import request from '../../utils/request'

const list = ref([])
const stats = ref({})
const loading = ref(false)
const query = reactive({ regulator: '', status: '' })
const statuses = [
  { value: 'COMPLETED', label: '已完成' },
  { value: 'OPERATING', label: '经办中' },
  { value: 'REVIEWING', label: '审批中' },
  { value: 'PARTIAL', label: '部分完成' },
  { value: 'FAILED', label: '生成失败' },
  { value: 'NOT_STARTED', label: '未开始' }
]
const regulators = computed(() => [...new Set(list.value.map(m => m.regulatorLabel).filter(Boolean))])
const filtered = computed(() => list.value.filter(m =>
  (!query.regulator || m.regulatorLabel === query.regulator) &&
  (!query.status || m.status === query.status)))

async function load() {
  loading.value = true
  try {
    const res = await request.get('/portal/overview')
    list.value = res.data?.modules || []
    stats.value = res.data?.stats || {}
  } finally { loading.value = false }
}

const statusType = s => ({ COMPLETED: 'success', OPERATING: 'warning', REVIEWING: 'primary', PARTIAL: 'warning', FAILED: 'danger' }[s] || 'info')
onMounted(load)
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.card-head > div { display: flex; gap: 8px; align-items: center; }
.page-title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.stat { display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 6px 0; }
.stat-num { font-size: 24px; font-weight: 700; color: var(--wb-ink); }
.stat-num.success { color: #18a058; }
.stat-num.warning { color: #f0a020; }
.stat-label { font-size: 12px; color: var(--wb-ink-3); }
.module-card :deep(.el-card__header) { padding: 10px 14px; }
.module-head { display: flex; justify-content: space-between; align-items: center; }
.module-name { font-weight: 600; color: var(--wb-ink); }
.deadline { color: var(--wb-ink-3); font-size: 12px; }
.people { display: flex; flex-direction: column; gap: 4px; }
.person { display: flex; flex-wrap: wrap; align-items: baseline; gap: 10px; color: var(--wb-ink-2); }
.p-name { font-weight: 500; color: var(--wb-ink); min-width: 96px; }
.p-contact { color: var(--wb-ink-3); font-size: 12px; }
.progress { display: flex; gap: 6px; margin-top: 10px; flex-wrap: wrap; }
.muted { color: var(--wb-ink-4); }
</style>
