<template>
  <div>
    <el-card style="margin-bottom:16px">
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">报送系统总地图</span>
          <el-tag type="info">仅展示有权限的入口</el-tag>
        </div>
      </template>
    </el-card>

    <el-row :gutter="16">
      <el-col v-for="category in categories" :key="category.code" :span="6">
        <el-card shadow="never" class="category-card">
          <template #header>
            <span class="category-title">{{ category.name }}</span>
          </template>
          <div class="link-list">
            <template v-for="item in category.children" :key="item.id">
              <el-button v-if="item.allowed" class="map-link" @click="go(item.path)">
                <span class="map-link-label">{{ item.name }}</span>
                <el-tag v-if="item.cycleLabel" size="small" :type="cycleTagType(item.cycleLabel)" class="cycle-tag">{{ item.cycleLabel }}</el-tag>
              </el-button>
            </template>
            <el-empty v-if="!category.children.length" description="暂无入口" :image-size="36" />
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../../utils/request'

const router = useRouter()
const categories = ref([])

async function load() {
  try { categories.value = (await request.get('/portal/map')).data?.categories || [] }
  catch { categories.value = [] }
}
function go(path) { if (path) router.push(path) }
function cycleTagType(label) {
  return { '日报': 'primary', '月报': 'success', '季报': 'warning', '年报': 'danger' }[label] || 'info'
}
onMounted(load)
</script>

<style scoped>
.category-card { min-height: 240px; }
.category-title { font-weight: 600; }
.link-list { display: flex; flex-direction: column; align-items: stretch; gap: 8px; }
.map-link { width: 100%; margin: 0; white-space: normal; height: auto; min-height: 32px; padding: 6px 10px; display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.map-link-label { flex: 1; text-align: left; white-space: normal; }
.cycle-tag { flex: none; }
</style>
