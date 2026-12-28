import { createRouter, createWebHistory } from 'vue-router'
import Layout from '../layout/index.vue'

const routes = [
  { path: '/login', component: () => import('../views/login/index.vue'), meta: { public: true } },
  {
    path: '/',
    component: Layout,
    redirect: '/welcome',
    children: [
      { path: 'welcome', component: () => import('../views/portal/Welcome.vue'), meta: { title: '欢迎' } },
      { path: 'portal/overview', component: () => import('../views/portal/Overview.vue'), meta: { title: '报送全景' } },
      { path: 'ai/center', component: () => import('../views/ai/AiCenter.vue'), meta: { title: '智能协同' } },
      { path: 'module/home', component: () => import('../views/module/Cockpit.vue'), meta: { title: '驾驶舱' } },
      { path: 'module/generate', component: () => import('../views/module/ReportGenerate.vue'), meta: { title: '报表生成' } },
      { path: 'module/reapply', component: () => import('../views/module/Reapply.vue'), meta: { title: '重报申请' } },
      { path: 'module/query', component: () => import('../views/module/ReportQuery.vue'), meta: { title: '报表查询' } },
      { path: 'module/validate', component: () => import('../views/module/ValidationResult.vue'), meta: { title: '校验结果' } },
      { path: 'module/rule-manage', component: () => import('../views/module/RuleManage.vue'), meta: { title: '校验规则管理' } },
      { path: 'module/file', component: () => import('../views/module/FileManage.vue'), meta: { title: '文件与报文' } },
      { path: 'schedule/job', component: () => import('../views/schedule/Job.vue'), meta: { title: '作业管理' } },
      { path: 'schedule/plan', component: () => import('../views/schedule/Plan.vue'), meta: { title: '计划管理' } },
      { path: 'schedule/monitor', component: () => import('../views/schedule/Monitor.vue'), meta: { title: '调度监控' } },
      { path: 'monitor/alert', component: () => import('../views/monitor/Alert.vue'), meta: { title: '预警监控' } },
      { path: 'monitor/error', component: () => import('../views/monitor/ErrorHandle.vue'), meta: { title: '差错处理' } },
      { path: 'system/org', component: () => import('../views/system/Org.vue'), meta: { title: '机构管理' } },
      { path: 'system/user', component: () => import('../views/system/User.vue'), meta: { title: '用户管理' } },
      { path: 'system/role', component: () => import('../views/system/Role.vue'), meta: { title: '角色管理' } },
      { path: 'system/dict', component: () => import('../views/system/Dict.vue'), meta: { title: '数据字典' } },
      { path: 'system/audit', component: () => import('../views/system/Audit.vue'), meta: { title: '审计日志' } },
      { path: 'meta/module', component: () => import('../views/meta/Module.vue'), meta: { title: '报送模块' } },
      { path: 'meta/model', component: () => import('../views/meta/Model.vue'), meta: { title: '报表模型' } },
      { path: 'meta/field', component: () => import('../views/meta/Field.vue'), meta: { title: '字段定义' } },
      { path: 'meta/proc', component: () => import('../views/meta/Proc.vue'), meta: { title: '加工配置' } },
      { path: 'meta/datawarehouse', component: () => import('../views/meta/Datawarehouse.vue'), meta: { title: '数据仓库' } },
      { path: 'report/data', component: () => import('../views/report/DataEntry.vue'), meta: { title: '报送数据填报' } },
      { path: 'report/initial', component: () => import('../views/report/InitialData.vue'), meta: { title: '初始数据' } },
      { path: 'report/record-compare', component: () => import('../views/report/RecordCountCompare.vue'), meta: { title: '记录数比对' } },
      { path: 'workflow/task', component: () => import('../views/workflow/Task.vue'), meta: { title: '待办事项' } },
      { path: 'workflow/task/data', component: () => import('../views/workflow/ReportDataView.vue'), meta: { title: '报表数据' } },
      { path: 'workflow/definition', component: () => import('../views/workflow/Definition.vue'), meta: { title: '流程定义' } },
      { path: 'workflow/instance', component: () => import('../views/workflow/Instance.vue'), meta: { title: '流程实例' } },
      { path: 'workflow/delegate', component: () => import('../views/workflow/Delegate.vue'), meta: { title: '委托代办' } },
      { path: 'message', component: () => import('../views/message/Message.vue'), meta: { title: '消息中心' } }
    ]
  }
]

const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach((to, from, next) => {
  const token = sessionStorage.getItem('token')
  if (to.meta.public || token) {
    next()
  } else {
    next('/login')
  }
})

export default router
