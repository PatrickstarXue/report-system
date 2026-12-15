import request from './request'

// 元数据/机构树在多个页面重复加载。这里做短 TTL + 请求去重，写操作通过
// refreshModels()/refreshOrgTree() 主动失效，避免同一屏内反复请求同一份只读数据。
const CACHE_TTL = 60 * 1000
const cache = new Map()

function cacheKey(prefix, params) {
  return prefix + ':' + JSON.stringify(params || {})
}

async function cachedLoad(key, url, params, refresh) {
  const now = Date.now()
  const hit = cache.get(key)
  if (hit && now - hit.at < CACHE_TTL) {
    if (hit.promise) return hit.promise
    return refresh ? JSON.parse(JSON.stringify(hit.value)) : hit.value
  }
  const promise = request.get(url, params ? { params } : undefined)
    .then(res => {
      cache.set(key, { at: Date.now(), value: res.data })
      return refresh ? JSON.parse(JSON.stringify(res.data)) : res.data
    })
    .catch(e => { cache.delete(key); throw e })
  cache.set(key, { at: now, promise })
  return promise
}

export function refreshModels() {
  for (const key of Array.from(cache.keys())) {
    if (key.startsWith('models:')) cache.delete(key)
  }
}

export function refreshOrgTree() {
  cache.delete('org:tree:{}')
}

export async function loadModels(params = {}) {
  return cachedLoad(cacheKey('models', params), '/meta/model/list', params, true)
}

export async function loadModuleOptions() {
  const res = await request.get('/meta/module/page', { params: { pageNum: 1, pageSize: 200 } })
  return (res.data.records || []).map(m => ({ label: m.moduleName + ' (' + m.moduleCode + ')', value: m.id, shortName: m.shortName, moduleCode: m.moduleCode }))
}

export async function loadModelOptions() {
  const list = await loadModels()
  return (list || []).map(m => ({ label: m.modelName + ' (' + m.modelCode + ')', value: m.id }))
}

export async function loadOrgTree() {
  return cachedLoad('org:tree:{}', '/system/org/tree', null, true)
}
