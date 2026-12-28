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
          <el-form-item v-if="captchaEnabled" prop="captcha">
            <div class="captcha-row">
              <el-input v-model="form.captcha" placeholder="验证码" maxlength="4" size="large" />
              <img v-if="captchaImg" :src="captchaImg" class="captcha-img" alt="验证码" title="点击刷新" @click="fetchCaptcha" />
            </div>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="handleLogin">登录</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-dialog v-model="pwdDialog" title="首次登录需修改密码" width="420px"
        :close-on-click-modal="false" :close-on-press-escape="false" :show-close="false">
        <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="90px">
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="pwdForm.newPassword" type="password" show-password
              placeholder="8-32位，含大小写字母、数字、特殊字符" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="再次输入新密码" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="cancelForceChange">退出登录</el-button>
          <el-button type="primary" :loading="pwdLoading" @click="submitForceChange">确认修改</el-button>
        </template>
      </el-dialog>
    </main>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '', captcha: '', captchaId: '' })
const captchaEnabled = ref(false)
const captchaImg = ref('')
const pwdDialog = ref(false)
const pwdFormRef = ref()
const pwdLoading = ref(false)
const pwdForm = reactive({ newPassword: '', confirmPassword: '' })
const pendingOldPassword = ref('')
const pwdRules = {
  newPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' }],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  captcha: [{
    validator: (rule, value, callback) => {
      if (captchaEnabled.value && !value) callback(new Error('请输入验证码'))
      else callback()
    },
    trigger: 'blur'
  }]
}

async function fetchCaptcha() {
  try {
    const res = await request.get('/auth/captcha')
    const data = res.data || {}
    captchaEnabled.value = data.enabled === true
    form.captchaId = data.captchaId || ''
    captchaImg.value = data.image || ''
    form.captcha = ''
  } catch (e) {
    // 获取失败时保留界面，用户可点击图片重试
  }
}

onMounted(fetchCaptcha)

function handleLogin() {
  formRef.value.validate(async valid => {
    if (!valid) return
    loading.value = true
    try {
      const oldPassword = form.password
      const res = await request.post('/auth/login', {
        username: form.username,
        password: form.password,
        captchaId: form.captchaId,
        captcha: form.captcha
      })
      sessionStorage.setItem('token', res.data.token)
      sessionStorage.setItem('userInfo', JSON.stringify(res.data))
      if (res.data.mustChangePassword) {
        pendingOldPassword.value = oldPassword
        pwdForm.newPassword = ''
        pwdForm.confirmPassword = ''
        pwdDialog.value = true
        ElMessage.warning('首次登录请先修改密码')
        return
      }
      ElMessage.success('登录成功')
      router.push('/welcome')
    } catch (e) {
      fetchCaptcha()
    } finally {
      loading.value = false
    }
  })
}

async function submitForceChange() {
  await pwdFormRef.value.validate()
  pwdLoading.value = true
  try {
    await request.put('/auth/password', {
      oldPassword: pendingOldPassword.value,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    clearLoginState()
  } finally {
    pwdLoading.value = false
  }
}

function cancelForceChange() {
  clearLoginState()
}

function clearLoginState() {
  sessionStorage.removeItem('token')
  sessionStorage.removeItem('userInfo')
  pwdDialog.value = false
  form.password = ''
  pendingOldPassword.value = ''
  fetchCaptcha()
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
.captcha-row { display: flex; align-items: center; gap: 10px; width: 100%; }
.captcha-img { height: 40px; width: 112px; flex: none; cursor: pointer; border-radius: var(--wb-radius); border: 1px solid var(--wb-border, #dcdfe6); object-fit: cover; }
@media (max-width: 800px) {
  .login-page { grid-template-columns: 1fr; }
  .brand { display: none; }
}
</style>
