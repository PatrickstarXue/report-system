<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>委托代办</span><el-button type="primary" @click="dialog=true">新增委托</el-button>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading">
        <el-table-column prop="fromUserName" label="委托人" width="130" />
        <el-table-column prop="toUserName" label="被委托人" width="130" />
        <el-table-column prop="startTime" label="开始时间" width="180" />
        <el-table-column prop="endTime" label="结束时间" width="180" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }"><el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'">{{ row.status === 'ENABLED' ? '生效中' : '已取消' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="180" />
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button v-if="row.status === 'ENABLED'" link type="danger" @click="cancel(row)">取消</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog" title="新增委托" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="被委托人ID" prop="toUserId"><el-input v-model="form.toUserId" placeholder="用户ID" /></el-form-item>
        <el-form-item label="被委托人"><el-input v-model="form.toUserName" placeholder="姓名" /></el-form-item>
        <el-form-item label="生效时间">
          <el-date-picker v-model="form.startTime" type="datetime" placeholder="留空立即生效" style="width:100%" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="失效时间">
          <el-date-picker v-model="form.endTime" type="datetime" placeholder="留空长期有效" style="width:100%" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="原因"><el-input v-model="form.reason" type="textarea" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), loading = ref(false), dialog = ref(false), formRef = ref()
const form = reactive({ toUserId: '', toUserName: '', startTime: null, endTime: null, reason: '' })
const rules = { toUserId: [{ required: true, message: '请输入被委托人ID', trigger: 'blur' }] }

async function load() {
  loading.value = true
  try { list.value = (await request.get('/workflow/task/delegate/list')).data }
  finally { loading.value = false }
}
async function save() {
  await formRef.value.validate()
  await request.post('/workflow/task/delegate', form)
  ElMessage.success('委托已设置'); dialog.value = false; load()
}
async function cancel(row) {
  await ElMessageBox.confirm(`确认取消委托给「${row.toUserName}」？`, '提示', { type: 'warning' })
  await request.delete('/workflow/task/delegate/' + row.id)
  ElMessage.success('已取消'); load()
}
onMounted(load)
</script>
