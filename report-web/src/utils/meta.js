import request from './request'

export async function loadModuleOptions() {
  const res = await request.get('/meta/module/page', { params: { pageNum: 1, pageSize: 200 } })
  return (res.data.records || []).map(m => ({ label: m.moduleName + ' (' + m.moduleCode + ')', value: m.id, shortName: m.shortName, moduleCode: m.moduleCode }))
}

export async function loadModelOptions() {
  const res = await request.get('/meta/model/list')
  return (res.data || []).map(m => ({ label: m.modelName + ' (' + m.modelCode + ')', value: m.id }))
}
