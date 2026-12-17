<template>
  <div>
    <el-card>
      <template #header>
        <div class="card-head">
          <span class="page-title">消息中心</span>
          <div>
            <el-button size="small" type="danger" :disabled="!selected.length" @click="batchDelete">
              删除{{ selected.length ? ' (' + selected.length + ')' : '' }}
            </el-button>
            <el-button size="small" @click="markAll">全部标为已读</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" v-loading="loading" border stripe :row-class-name="rowClass" @selection-change="s => selected = s">
        <el-table-column type="selection" width="45" />
        <el-table-column label="状态" width="70" align="center">
          <template #default="{ row }"><span :class="row.readFlag ? 'read' : 'unread'">{{ row.readFlag ? '已读' : '未读' }}</span></template>
        </el-table-column>
        <el-table-column label="类别" width="110" align="center">
          <template #default="{ row }"><el-tag size="small" :type="catType(row.category)">{{ catLabel(row.category) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
        <el-table-column prop="content" label="内容" min-width="240" show-overflow-tooltip />
        <el-table-column label="模块" width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.moduleName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="时间" width="160">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="isTodoDone(row)" @click="open(row)">查看</el-button>
            <el-button link type="danger" @click="remove([row])">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper" :total="total"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        :page-sizes="[15, 30, 50]" @current-change="load" @size-change="onSizeChange" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const route = useRoute()
const router = useRouter()
const msgType = ref(['SITE', 'APP', 'EXTERNAL'].includes(route.query.type) ? route.query.type : 'SITE')
const list = ref([])
const selected = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 15 })

const catLabel = c => ({ TODO_ARRIVE: '待办到达', GEN_ERROR: '生成失败', REAPPLY: '重报提醒', APPROVE: '审批结果', ALERT: '预警通知' }[c] || c || '通知')
const catType = c => ({ TODO_ARRIVE: 'primary', GEN_ERROR: 'danger', REAPPLY: 'warning', APPROVE: 'success', ALERT: 'danger' }[c] || 'info')
const fmt = v => (v ? String(v).replace('T', ' ').slice(0, 19) : '—')
const isTodoDone = row => row.category === 'TODO_ARRIVE' && !!row.todoDone
const rowClass = ({ row }) => isTodoDone(row) ? 'message-done-row' : ''

async function load() {
  loading.value = true
  try {
    const res = await request.get('/message/page', { params: { ...query, msgType: msgType.value } })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch { list.value = []; total.value = 0 } finally { loading.value = false }
}
function onSizeChange() { query.pageNum = 1; load() }
watch(() => route.query.type, t => {
  if (['SITE', 'APP', 'EXTERNAL'].includes(t) && t !== msgType.value) { msgType.value = t; query.pageNum = 1; load() }
})
async function open(row) {
  if (!row.readFlag) { await request.post(`/message/read/${row.id}`); row.readFlag = 1 }
  if (row.linkUrl) router.push(row.linkUrl)
}
async function remove(rows) {
  const ids = rows.map(r => r.id).filter(Boolean)
  if (!ids.length) return
  await ElMessageBox.confirm(`确认删除选中的 ${ids.length} 条消息？`, '删除消息', { type: 'warning' })
  await request.post('/message/delete', ids)
  ElMessage.success('已删除')
  selected.value = []
  load()
}
async function batchDelete() { await remove(selected.value) }
async function markAll() {
  await request.post('/message/read-all')
  ElMessage.success('已全部标为已读')
  load()
}
onMounted(load)
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.page-title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.pager { margin-top: 14px; justify-content: flex-end; }
.unread { color: #f56c6c; font-weight: 600; }
.read { color: var(--wb-ink-4); }
:deep(.message-done-row) > td:not(:last-child) { color: var(--wb-ink-4) !important; text-decoration: line-through !important; }
</style>
