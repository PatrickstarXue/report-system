<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">文件与报文</span>
          <el-button type="primary" size="small" @click="openUpload">上传文件</el-button>
        </div>
      </template>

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
            :on-exceed="onExceed" :file-list="fileList" style="width:100%">
            <el-button size="small">选择文件</el-button>
            <template #tip>
              <div class="el-upload__tip">单个文件不超过 100MB</div>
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
import { ref, reactive, onMounted } from 'vue'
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

onMounted(() => load(1))
</script>
