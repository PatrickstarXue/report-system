<template>
  <div class="compare-page">
    <el-card>
      <div class="filter-bar">
        <el-select v-model="modelId" placeholder="报表" clearable filterable size="small" style="width:260px">
          <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
        </el-select>
        <el-date-picker v-model="periodA" type="date" size="small" value-format="YYYYMMDD"
          format="YYYY-MM-DD" placeholder="期次一" style="width:150px" />
        <span class="vs">VS</span>
        <el-date-picker v-model="periodB" type="date" size="small" value-format="YYYYMMDD"
          format="YYYY-MM-DD" placeholder="期次二" style="width:150px" />
        <el-button size="small" type="primary" :loading="loading"
          :disabled="!modelId || !periodA || !periodB" @click="compare">比对</el-button>
      </div>
    </el-card>

    <el-card v-if="result" class="result-card">
      <div class="result-head">
        <span class="report-name">{{ result.modelName }}</span>
        <el-tag size="small" type="info" effect="plain">{{ result.tableName }}</el-tag>
      </div>
      <div class="metrics">
        <div class="metric">
          <div class="label">{{ fmtPeriod(result.periodA) }}</div>
          <div class="value">{{ result.countA.toLocaleString() }}</div>
          <div class="unit">条</div>
        </div>
        <div class="delta">
          <div class="delta-line" :class="deltaClass">{{ diffText }}</div>
          <div class="rate" :class="deltaClass">{{ result.rate }}</div>
          <div class="arrow">→</div>
        </div>
        <div class="metric">
          <div class="label">{{ fmtPeriod(result.periodB) }}</div>
          <div class="value">{{ result.countB.toLocaleString() }}</div>
          <div class="unit">条</div>
        </div>
      </div>
    </el-card>
    <el-alert v-if="offline" type="warning" :closable="false" show-icon :title="message" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'
import { loadModels as loadModelRows } from '../../utils/meta'

const route = useRoute()
const moduleId = route.query.moduleId || ''
const models = ref([])
const modelId = ref('')
const periodA = ref('')
const periodB = ref('')
const loading = ref(false)
const result = ref(null)
const offline = ref(false)
const message = ref('')

const diffText = computed(() => {
  const d = result.value?.diff || 0
  return d > 0 ? '+' + d.toLocaleString() : d.toLocaleString()
})
const deltaClass = computed(() => {
  const d = result.value?.diff || 0
  return d > 0 ? 'up' : d < 0 ? 'down' : 'flat'
})

const fmtPeriod = p => (p && p.length === 8 ? p.slice(0, 4) + '-' + p.slice(4, 6) + '-' + p.slice(6) : p || '')

async function compare() {
  loading.value = true
  offline.value = false
  try {
    const res = await request.get('/report/data/count-compare', {
      params: { modelId: modelId.value, periodA: periodA.value, periodB: periodB.value }
    })
    const d = res.data || {}
    if (d.offline) {
      offline.value = true
      message.value = d.message || '业务库未连通'
      result.value = null
      return
    }
    result.value = d
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '比对失败')
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    const list = (await loadModelRows(moduleId ? { parentField: 'moduleId', parentValue: moduleId } : {})) || []
    models.value = list.filter(m => m.status === 1)
  } catch { models.value = [] }
})
</script>

<style scoped>
.compare-page { display: flex; flex-direction: column; gap: 14px; }
.filter-bar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.vs { color: var(--wb-ink-3); font-size: 12px; font-weight: 600; letter-spacing: 1px; }
.result-card { background: var(--wb-surface); }
.result-head { display: flex; align-items: center; gap: 10px; margin-bottom: 22px; }
.report-name { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.metrics { display: flex; align-items: center; justify-content: center; gap: 34px; padding: 12px 0 20px; }
.metric { min-width: 170px; text-align: center; }
.metric .label { font-size: 13px; color: var(--wb-ink-3); margin-bottom: 6px; }
.metric .value { display: inline-block; font-family: var(--wb-font-num); font-variant-numeric: tabular-nums; font-size: 34px; font-weight: 600; line-height: 1.1; color: var(--wb-ink); }
.metric .unit { display: inline-block; margin-left: 4px; color: var(--wb-ink-3); font-size: 13px; }
.delta { position: relative; min-width: 150px; text-align: center; }
.delta .arrow { position: absolute; left: 50%; top: -30px; transform: translateX(-50%); color: var(--wb-ink-4); font-size: 22px; }
.delta-line { font-size: 22px; font-weight: 700; }
.rate { margin-top: 4px; font-size: 13px; }
.up { color: var(--wb-warn); }
.down { color: var(--wb-success); }
.flat { color: var(--wb-ink-3); }
</style>
