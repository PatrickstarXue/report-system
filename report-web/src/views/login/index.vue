<template>
  <div class="login-page">
    <aside class="brand">
      <div class="brand-mark">RS</div>
      <div class="brand-name">综合报送平台</div>
      <div class="brand-meta">REPORTING SYSTEM</div>
      <div class="brand-line"></div>
      <div class="brand-note">数据采集 · 校验 · 审批 · 报送</div>
    </aside>
    <main class="form-side">
      <div class="login-card">
        <h2>登录</h2>
        <p class="subtitle">国产信创银行综合报送系统</p>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="0" @keyup.enter="handleLogin">
          <el-form-item prop="username">
            <el-input v-model="form.username" placeholder="登录账号" prefix-icon="User" size="large" />
          </el-form-item>
          <el-form-item prop="password">
            <el-input v-model="form.password" type="password" placeholder="密码" prefix-icon="Lock" size="large" show-password />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="handleLogin">登录</el-button>
          </el-form-item>
        </el-form>
        <div class="tip">初始账号：admin / Admin@123456</div>
      </div>
    </main>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: 'admin', password: 'Admin@123456' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function handleLogin() {
  formRef.value.validate(async valid => {
    if (!valid) return
    loading.value = true
    try {
      const res = await request.post('/auth/login', form)
      sessionStorage.setItem('token', res.data.token)
      sessionStorage.setItem('userInfo', JSON.stringify(res.data))
      ElMessage.success('登录成功')
      router.push('/welcome')
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.login-page { height: 100%; display: grid; grid-template-columns: minmax(280px, 38%) 1fr; background: transparent; }
/* 品牌侧属于功能层：玻璃只在这里出现，表单侧是内容层 */
.brand { background: var(--wb-side-bg); color: var(--wb-side-text-strong); display: flex; flex-direction: column; justify-content: center; padding: var(--wb-s10); border-right: 1px solid var(--wb-side-border); -webkit-backdrop-filter: blur(var(--wb-glass-blur, 26px)) saturate(var(--wb-glass-sat, 1.4)); backdrop-filter: blur(var(--wb-glass-blur, 26px)) saturate(var(--wb-glass-sat, 1.4)); }
.brand-mark { width: 52px; height: 52px; display: flex; align-items: center; justify-content: center; border: 1px solid var(--wb-side-mark-border, var(--wb-side-border)); background: var(--wb-side-mark-bg); color: var(--wb-side-mark-ink, var(--wb-side-text-strong)); border-radius: var(--wb-radius); font-size: 18px; font-weight: 600; letter-spacing: .08em; }
.brand-name { margin-top: var(--wb-s6); font-size: 26px; font-weight: 600; letter-spacing: -.02em; }
.brand-meta { margin-top: var(--wb-s2); font-size: 11px; letter-spacing: .22em; color: var(--wb-side-text); }
.brand-line { width: 48px; height: 2px; background: var(--wb-side-text); margin: var(--wb-s6) 0 var(--wb-s4); }
.brand-note { font-size: 13px; color: var(--wb-side-text); }
.form-side { display: flex; align-items: center; justify-content: center; background: transparent; padding: var(--wb-s8); }
.login-card { width: 100%; max-width: 380px; }
.login-card h2 { font-size: 22px; color: var(--wb-ink); font-weight: 600; }
.subtitle { color: var(--wb-ink-3); margin: var(--wb-s1) 0 var(--wb-s8); font-size: 13px; }
.tip { color: var(--wb-ink-4); font-size: 12px; margin-top: var(--wb-s3); }
@media (max-width: 800px) {
  .login-page { grid-template-columns: 1fr; }
  .brand { display: none; }
}
</style>
