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

request.interceptors.response.use(response => {
  // 文件下载（blob）直接返回原始响应
  if (response.config && response.config.responseType === 'blob') return response
  const res = response.data
  if (res.code !== 0) {
    ElMessage.error(res.message || '操作失败')
    if (res.code === 401) {
      sessionStorage.removeItem('token')
      sessionStorage.removeItem('userInfo')
      router.push('/login')
    }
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
