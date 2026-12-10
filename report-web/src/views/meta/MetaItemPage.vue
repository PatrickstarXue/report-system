<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>{{ title }}</span>
          <div>
            <el-select v-if="parentField" v-model="filterParent" :placeholder="'按' + parentLabel + '筛选'" clearable style="width:240px;margin-right:10px" @change="load">
              <el-option v-for="o in parentOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-button type="primary" @click="openAdd">新增</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column v-for="c in columns" :key="c.prop" :prop="c.prop" :label="c.label" :width="c.width" show-overflow-tooltip>
          <template v-if="c.type === 'status'" #default="{ row }">
            <el-tag :type="row[c.prop] === 1 ? 'success' : row[c.prop] === 0 ? 'danger' : 'info'">{{ row[c.prop] === 1 ? '启用' : row[c.prop] === 0 ? '停用' : row[c.prop] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑' + title : '新增' + title" width="620px">
      <el-form ref="formRef" :model="form" label-width="110px">
        <el-form-item v-for="f in fields" :key="f.prop" :label="f.label" :prop="f.prop">
          <el-select v-if="f.type === 'select'" v-model="form[f.prop]" style="width:100%" :clearable="true">
            <el-option v-for="o in (f.options || [])" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-switch v-else-if="f.type === 'switch'" v-model="form[f.prop]" :active-value="1" :inactive-value="0" />
          <el-input-number v-else-if="f.type === 'number'" v-model="form[f.prop]" :min="0" style="width:100%" />
          <el-input v-else-if="f.type === 'textarea'" v-model="form[f.prop]" type="textarea" :rows="2" />
          <el-input v-else v-model="form[f.prop]" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const props = defineProps({
  title: { type: String, required: true },
  api: { type: String, required: true },
  columns: { type: Array, required: true },
  fields: { type: Array, required: true },
  parentField: { type: String, default: '' },
  parentLabel: { type: String, default: '父级' },
  parentOptions: { type: Array, default: () => [] }
})

const list = ref([]), loading = ref(false), filterParent = ref('')
const dialog = ref(false), formRef = ref(), form = reactive({})
const defaults = {}
props.fields.forEach(f => { defaults[f.prop] = f.type === 'number' ? 0 : (f.type === 'switch' ? 1 : '') })

async function load() {
  loading.value = true
  try {
    const params = {}
    if (props.parentField && filterParent.value) {
      params.parentField = props.parentField
      params.parentValue = filterParent.value
    }
    const res = await request.get(props.api + '/list', { params })
    list.value = res.data
  } finally { loading.value = false }
}
function openAdd() {
  Object.keys(form).forEach(k => delete form[k])
  Object.assign(form, defaults)
  if (props.parentField && filterParent.value) form[props.parentField] = filterParent.value
  dialog.value = true
}
function openEdit(row) {
  Object.keys(form).forEach(k => delete form[k])
  Object.assign(form, row)
  dialog.value = true
}
async function save() {
  await request.post(props.api, form)
  ElMessage.success('保存成功'); dialog.value = false; load()
}
async function remove(row) {
  await ElMessageBox.confirm('确认删除该记录？', '提示', { type: 'warning' })
  await request.delete(props.api + '/' + row.id)
  ElMessage.success('删除成功'); load()
}
watch(() => props.parentOptions, () => {
  if (props.parentField && !filterParent.value && props.parentOptions.length) {
    filterParent.value = props.parentOptions[0].value
    load()
  }
}, { immediate: true })
onMounted(load)
</script>
