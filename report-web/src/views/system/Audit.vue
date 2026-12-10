<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>审计日志</span>
          <el-radio-group v-model="tab" @change="load(1)">
            <el-radio-button value="audit">操作日志</el-radio-button>
            <el-radio-button value="login">登录日志</el-radio-button>
          </el-radio-group>
        </div>
      </template>
      <el-form :inline="true" :model="query">
        <el-form-item label="模块"><el-input v-model="query.module" placeholder="模块" clearable /></el-form-item>
        <el-form-item label="用户"><el-input v-model="query.username" placeholder="用户" clearable /></el-form-item>
        <el-form-item label="开始"><el-input v-model="query.startTime" placeholder="yyyy-MM-dd HH:mm:ss" /></el-form-item>
        <el-form-item label="结束"><el-input v-model="query.endTime" placeholder="yyyy-MM-dd HH:mm:ss" /></el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <template v-if="tab === 'audit'">
          <el-table-column prop="module" label="模块" width="120" />
          <el-table-column prop="operation" label="操作" width="140" />
          <el-table-column prop="username" label="用户" width="120" />
          <el-table-column prop="type" label="类型" width="100" />
          <el-table-column prop="ip" label="IP" width="130" />
          <el-table-column prop="createTime" label="时间" width="170" />
          <el-table-column prop="success" label="结果" width="80">
            <template #default="{ row }"><el-tag :type="row.success === 1 ? 'success' : 'danger'">{{ row.success === 1 ? '成功' : '失败' }}</el-tag></template>
          </el-table-column>
        </template>
        <template v-else>
          <el-table-column prop="username" label="账号" width="130" />
          <el-table-column prop="ip" label="IP" width="140" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column prop="message" label="信息" />
          <el-table-column prop="loginTime" label="时间" width="170" />
        </template>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load()" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import request from '../../utils/request'

const tab = ref('audit')
const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ module: '', username: '', startTime: '', endTime: '', pageNum: 1, pageSize: 20 })

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const url = tab.value === 'audit' ? '/system/audit/page' : '/system/audit/login/page'
    const res = await request.get(url, { params: query })
    list.value = res.data.records; total.value = res.data.total
  } finally { loading.value = false }
}
onMounted(() => load())
</script>
