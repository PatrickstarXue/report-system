<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">文件与报文</span>
          <el-button v-if="activeTab === 'file'" type="primary" size="small" @click="openUpload">上传文件</el-button>
        </div>
      </template>

      <el-tabs v-model="activeTab">
        <!-- 子页面一：文件上传（原功能，字段不变） -->
        <el-tab-pane label="文件" name="file">
          <el-form :inline="true" :model="query" size="small">
            <el-form-item label="期次">
              <el-date-picker v-model="query.period" type="date" value-format="YYYYMMDD"
                placeholder="全部期次" clearable style="width:160px" @change="load(1)" />
            </el-form-item>
            <el-form-item label="文件类型">
              <el-select v-model="query.fileType" clearable placeholder="全部" style="width:130px" @change="load(1)">
                <el-option v-for="t in fileTypes" :key="t.value" :label="t.label" :value="t.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="文件名">
              <el-input v-model="query.keyword" placeholder="文件名关键字" clearable style="width:180px"
                @keyup.enter="load(1)" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="load(1)">查询</el-button>
              <el-button @click="reset">重置</el-button>
            </el-form-item>
          </el-form>

          <el-table :data="list" border stripe size="small" v-loading="loading">
            <el-table-column prop="originName" label="文件名" min-width="240" show-overflow-tooltip />
            <el-table-column prop="period" label="期次" width="110" align="center">
              <template #default="{ row }">{{ row.period || '—' }}</template>
            </el-table-column>
            <el-table-column label="类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="typeTag(row.fileType)">{{ typeLabel(row.fileType) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="sizeText" label="大小" width="100" align="right" />
            <el-table-column prop="uploadName" label="上传人" width="110" show-overflow-tooltip />
            <el-table-column prop="uploadTime" label="上传时间" width="160" align="center" />
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="downloadCnt" label="下载" width="70" align="center" />
            <el-table-column label="操作" width="200" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click="download(row)">下载</el-button>
                <el-button link type="primary" @click="verify(row)">校验</el-button>
                <el-button link type="danger" @click="remove(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <el-pagination style="margin-top:12px;justify-content:flex-end" background
            layout="total,sizes,prev,pager,next" :total="total" :page-sizes="[10,20,50,100]"
            v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
            @size-change="load(1)" @current-change="load()" />
        </el-tab-pane>

        <!-- 子页面二：报文（按期次解锁、生成、下载） -->
        <el-tab-pane label="报文" name="packet">
          <el-form :inline="true" :model="packetQuery" size="small">
            <el-form-item label="期次">
              <el-date-picker v-model="packetQuery.period" type="date" value-format="YYYYMMDD"
                placeholder="全部期次" clearable style="width:160px" @change="loadPackets(1)" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="packetQuery.status" clearable placeholder="全部" style="width:120px"
                @change="loadPackets(1)">
                <el-option label="已生成" value="GENERATED" />
                <el-option label="可生成" value="READY" />
                <el-option label="未解锁" value="LOCKED" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="loadPackets(1)">查询</el-button>
              <el-button @click="resetPackets">重置</el-button>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" plain :loading="batchGenerating" :disabled="!selectedGeneratable.length"
                @click="batchGenerate">批量生成报文</el-button>
              <el-button plain :loading="batchDownloading" :disabled="!selectedDownloadable.length"
                @click="batchDownload">批量下载</el-button>
            </el-form-item>
          </el-form>

          <el-table ref="packetTableRef" :data="packets" border stripe size="small" v-loading="packetLoading"
            @selection-change="onPacketSelection">
            <el-table-column type="selection" width="40" :selectable="rowSelectable" />
            <el-table-column label="文件名" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">{{ row.originName || '—' }}</template>
            </el-table-column>
            <el-table-column prop="period" label="期次" width="96" align="center" />
            <el-table-column prop="formatName" label="报文格式" min-width="155" show-overflow-tooltip />
            <el-table-column label="大小" width="82" align="right">
              <template #default="{ row }">{{ row.generated ? row.sizeText : '—' }}</template>
            </el-table-column>
            <el-table-column label="生成人" width="92" show-overflow-tooltip>
              <template #default="{ row }">{{ row.generateName || '—' }}</template>
            </el-table-column>
            <el-table-column label="生成时间" width="146" align="center">
              <template #default="{ row }">{{ formatTime(row.generateTime) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="82" align="center">
              <template #default="{ row }">
                <el-tooltip :disabled="row.unlocked" :content="row.lockReason" placement="top">
                  <el-tag size="small" :type="packetStatusTag(row.status)">{{ packetStatusLabel(row.status) }}</el-tag>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column prop="downloadCnt" label="下载" width="56" align="center">
              <template #default="{ row }">{{ row.generated ? (row.downloadCnt || 0) : '—' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" :loading="generatingPeriod === row.period"
                  :disabled="!row.unlocked" @click="generateOne(row)">生成报文</el-button>
                <el-button link type="primary" :disabled="!row.generated" @click="downloadPacket(row)">下载</el-button>
              </template>
            </el-table-column>
          </el-table>

          <el-pagination style="margin-top:12px;justify-content:flex-end" background
            layout="total,sizes,prev,pager,next" :total="packetTotal" :page-sizes="[10,20,50,100]"
            v-model:current-page="packetQuery.pageNum" v-model:page-size="packetQuery.pageSize"
            @size-change="loadPackets(1)" @current-change="loadPackets()" />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 上传 -->
    <el-dialog v-model="uploadVisible" title="上传文件" width="460px">
      <el-form :model="form" label-width="80px" size="small">
        <el-form-item label="期次">
          <el-date-picker v-model="form.period" type="date" value-format="YYYYMMDD"
            placeholder="选择期次" style="width:100%" />
        </el-form-item>
        <el-form-item label="文件类型">
          <el-select v-model="form.fileType" style="width:100%">
            <el-option v-for="t in fileTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="文件">
          <el-upload ref="uploadRef" :auto-upload="false" :limit="1" :on-change="onFileChange"
            :on-exceed="onExceed" :file-list="fileList" accept=".xls,.xlsx,.csv,.pdf,.xml,.zip" style="width:100%">
            <el-button size="small">选择文件</el-button>
            <template #tip>
              <div class="el-upload__tip">支持 xls / xlsx / csv / pdf / xml / zip，单个不超过 100MB</div>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="uploadVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="uploading" @click="doUpload">上传</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''

const fileTypes = [
  { value: 'REPORT', label: '申报文件' },
  { value: 'ATTACH', label: '附件' },
  { value: 'PROOF', label: '凭证' },
  { value: 'OTHER', label: '其他' }
]

const activeTab = ref('file')

// ---------- 文件上传 ----------
const list = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ moduleId, period: '', fileType: '', keyword: '', pageNum: 1, pageSize: 10 })

const uploadVisible = ref(false)
const uploading = ref(false)
const uploadRef = ref()
const fileList = ref([])
const pickedFile = ref(null)
const form = reactive({ period: '', fileType: 'REPORT', remark: '' })

function typeLabel(v) {
  const t = fileTypes.find(x => x.value === v)
  return t ? t.label : (v || '—')
}
function typeTag(v) {
  return { REPORT: 'primary', ATTACH: 'success', PROOF: 'warning', OTHER: 'info' }[v] || 'info'
}
function statusLabel(v) {
  return { UPLOADED: '已上传', VERIFIED: '已校验', INVALID: '校验不通过' }[v] || (v || '—')
}
function statusTag(v) {
  return { UPLOADED: 'info', VERIFIED: 'success', INVALID: 'danger' }[v] || 'info'
}

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.post('/file/page', query)
    list.value = res.data.records || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}

function reset() {
  query.period = ''
  query.fileType = ''
  query.keyword = ''
  load(1)
}

function openUpload() {
  form.period = ''
  form.fileType = 'REPORT'
  form.remark = ''
  fileList.value = []
  pickedFile.value = null
  uploadVisible.value = true
}

function onFileChange(file, files) {
  // limit=1，只保留最后一个
  fileList.value = files.slice(-1)
  pickedFile.value = file.raw
}

function onExceed() {
  ElMessage.warning('一次只能上传一个文件')
}

async function doUpload() {
  if (!pickedFile.value) {
    ElMessage.warning('请先选择文件')
    return
  }
  const fd = new FormData()
  fd.append('moduleId', moduleId)
  if (form.period) fd.append('period', form.period)
  fd.append('fileType', form.fileType)
  if (form.remark) fd.append('remark', form.remark)
  fd.append('file', pickedFile.value)

  uploading.value = true
  try {
    await request.post('/file/upload', fd, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 120000
    })
    ElMessage.success('上传成功')
    uploadVisible.value = false
    load(1)
  } finally {
    uploading.value = false
  }
}

async function download(row) {
  const resp = await request.get(`/file/${row.id}/download`, { responseType: 'blob', timeout: 120000 })
  const blob = new Blob([resp.data])
  const url = window.URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = row.originName || 'download'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  window.URL.revokeObjectURL(url)
  load()
}

async function verify(row) {
  const res = await request.post(`/file/${row.id}/verify`)
  if (res.data.status === 'VERIFIED') {
    ElMessage.success('校验通过，文件完整')
  } else {
    ElMessage.error(res.data.remark || '校验不通过')
  }
  load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除「${row.originName}」？`, '提示', { type: 'warning' })
  await request.post(`/file/${row.id}/delete?removeEntity=true`)
  ElMessage.success('已删除')
  load()
}

// ---------- 报文 ----------
const packets = ref([])
const packetTotal = ref(0)
const packetLoading = ref(false)
const packetQuery = reactive({ moduleId, period: '', status: '', pageNum: 1, pageSize: 10 })
const packetTableRef = ref()
const selectedPackets = ref([])
const generatingPeriod = ref('')
const batchGenerating = ref(false)
const batchDownloading = ref(false)

const selectedGeneratable = computed(() => selectedPackets.value.filter(r => r.unlocked))
const selectedDownloadable = computed(() => selectedPackets.value.filter(r => r.generated && r.id))

function packetStatusLabel(v) {
  return { GENERATED: '已生成', READY: '可生成', LOCKED: '未解锁' }[v] || v
}
function formatTime(v) {
  if (!v) return '—'
  return String(v).replace('T', ' ').slice(0, 19)
}
function packetStatusTag(v) {
  return { GENERATED: 'success', READY: 'primary', LOCKED: 'info' }[v] || 'info'
}
function rowSelectable(row) {
  return !!(row.unlocked || row.generated)
}

async function loadPackets(page) {
  if (page) packetQuery.pageNum = page
  packetLoading.value = true
  try {
    const res = await request.post('/file/packet/page', packetQuery)
    packets.value = res.data.records || []
    packetTotal.value = res.data.total || 0
  } finally {
    packetLoading.value = false
  }
}

function resetPackets() {
  packetQuery.period = ''
  packetQuery.status = ''
  loadPackets(1)
}

function onPacketSelection(rows) {
  selectedPackets.value = rows || []
}

async function runGenerate(periods) {
  const res = await request.post('/file/packet/generate', { moduleId, periods })
  const results = res.data || []
  const ok = results.filter(r => r.success)
  const fails = results.filter(r => !r.success)
  if (ok.length) ElMessage.success(`已生成 ${ok.length} 份报文`)
  if (fails.length) {
    const text = fails.map(f => `${f.period}：${f.message}`).join('；')
    ElMessage.error(text.length > 220 ? text.slice(0, 220) + '…' : text)
  }
  await loadPackets()
  return { ok, fails }
}

async function generateOne(row) {
  if (!row.unlocked) return
  generatingPeriod.value = row.period
  try {
    await runGenerate([row.period])
  } finally {
    generatingPeriod.value = ''
  }
}

async function batchGenerate() {
  const periods = selectedGeneratable.value.map(r => r.period)
  if (!periods.length) {
    ElMessage.warning('请选择已解锁的期次')
    return
  }
  batchGenerating.value = true
  try {
    await runGenerate(periods)
  } finally {
    batchGenerating.value = false
  }
}

function saveBlob(blob, fileName) {
  const url = window.URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  window.URL.revokeObjectURL(url)
}

async function downloadPacket(row) {
  if (!row.generated) return
  const resp = await request.get(`/file/${row.id}/download`, { responseType: 'blob', timeout: 120000 })
  saveBlob(new Blob([resp.data]), row.originName || `报文_${row.period}`)
  loadPackets()
}

async function batchDownload() {
  const ids = selectedDownloadable.value.map(r => r.id)
  if (!ids.length) {
    ElMessage.warning('请选择已生成的报文')
    return
  }
  batchDownloading.value = true
  try {
    const resp = await request.post('/file/packet/batch-download', { moduleId, ids }, {
      responseType: 'blob', timeout: 120000
    })
    const ts = new Date().toISOString().replace(/[-:T]/g, '').slice(0, 14)
    saveBlob(new Blob([resp.data]), `报文_${ts}.zip`)
    ElMessage.success(`已打包下载 ${ids.length} 份报文`)
    loadPackets()
  } finally {
    batchDownloading.value = false
  }
}

watch(activeTab, tab => {
  if (tab === 'packet') loadPackets(1)
})

onMounted(() => load(1))
</script>
