import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 登录态改为按标签页隔离（sessionStorage），避免同源多窗口共用一个 token 而互相顶号。
// 首次加载时把旧版 localStorage 中的登录信息迁移过来，并清理共享存储。
;['token', 'userInfo', 'activeModuleId'].forEach(key => {
  const oldValue = localStorage.getItem(key)
  if (oldValue !== null) {
    if (sessionStorage.getItem(key) === null) sessionStorage.setItem(key, oldValue)
    localStorage.removeItem(key)
  }
})

request.interceptors.request.use(config => {
  const token = sessionStorage.getItem('token')
  if (token) {
    config.headers.Authorization = 'Bearer ' + token
  }
  return config
}, error => Promise.reject(error))

function handleUnauthorized() {
  sessionStorage.removeItem('token')
  sessionStorage.removeItem('userInfo')
  router.push('/login')
}

request.interceptors.response.use(async response => {
  // 文件下载（blob）：后端异常时返回 JSON 错误体，这里识别后按错误处理，避免把错误 JSON 当文件保存
  if (response.config && response.config.responseType === 'blob') {
    const data = response.data
    if (data instanceof Blob && (data.type || '').toLowerCase().includes('json')) {
      let payload = null
      try { payload = JSON.parse(await data.text()) } catch (e) { payload = null }
      const msg = (payload && (payload.message || payload.msg)) || '文件下载失败'
      ElMessage.error(msg)
      if (payload && payload.code === 401) handleUnauthorized()
      return Promise.reject(payload || new Error(msg))
    }
    return response
  }
  const res = response.data
  if (res === null || res === undefined || typeof res !== 'object') {
    ElMessage.error('服务返回数据异常')
    return Promise.reject(new Error('服务返回数据异常'))
  }
  if (res.code !== 0) {
    ElMessage.error(res.message || '操作失败')
    if (res.code === 401) handleUnauthorized()
    return Promise.reject(res)
  }
  return res
}, error => {
  if (error.response && error.response.status === 401) {
    sessionStorage.removeItem('token')
    sessionStorage.removeItem('userInfo')
    router.push('/login')
    ElMessage.error('登录已过期，请重新登录')
  } else {
    ElMessage.error(error.message || '网络异常')
  }
  return Promise.reject(error)
})

export default request
