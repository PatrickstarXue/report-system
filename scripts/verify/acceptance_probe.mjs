// 验收基线探针：遍历验收清单中的只读查询接口，规范化后输出快照 JSON
// 用法: node acceptance_probe.mjs <输出文件>
// 严格只读：不含任何 generate/run/approve/upload/save/delete 等副作用接口
import { writeFileSync } from 'fs';

const BASE = 'http://localhost:8890';
const OUT = process.argv[2] || 'probe-snapshot.json';

// 验收清单覆盖的核心只读 GET 接口（按业务域）
const ENDPOINTS = [
  ['auth',        '/api/auth/me'],
  ['portal-map',  '/api/portal/map'],
  ['my-menu',     '/api/portal/my-menu'],
  ['overview',    '/api/portal/overview'],
  ['org-tree',    '/api/system/org/tree'],
  ['user-page',   '/api/system/user/page?pageNum=1&pageSize=5'],
  ['role-permtree','/api/system/role/permission-tree'],
  ['dict-report', '/api/system/dict-data/report/page?pageNum=1&pageSize=5'],
  ['dict-mapping','/api/system/dict-data/mapping/page?pageNum=1&pageSize=5'],
  ['dict-upstream','/api/system/dict-data/upstream/systems'],
  ['meta-module', '/api/meta/module/page?pageNum=1&pageSize=5'],
  ['gen-list',    '/api/report/generate/list?pageNum=1&pageSize=5'],
  ['reapply-page','/api/report/reapply/page?pageNum=1&pageSize=5'],
  ['valid-result','/api/validation/result/page?pageNum=1&pageSize=5'],
  ['task-page',   '/api/workflow/task/page?pageNum=1&pageSize=5'],
  ['task-counts', '/api/workflow/task/counts'],
  ['msg-page',    '/api/message/page?pageNum=1&pageSize=5'],
  ['msg-unread',  '/api/message/unread-count'],
  ['alert-page',  '/api/monitor/alert/page?pageNum=1&pageSize=5'],
  ['job-page',    '/api/schedule/job/page?pageNum=1&pageSize=5'],
  ['plan-page',   '/api/schedule/plan/page?pageNum=1&pageSize=5'],
  ['ai-status',   '/api/ai/status'],
  ['dw-strategy', '/api/datawarehouse/strategy/list'],
];

// 递归规范化：剥离动态字段、对象键排序（保证可重复比对）
// loginTime/lastLoginTime 随每次探针登录变化；id/createTime 随审计/记录写入变化——仅对确知易变字段处理
const DYNAMIC_KEYS = new Set([
  'timestamp', 'traceId', 'requestId', 'cost', 'elapsed', 'serverTime',
  'loginTime', 'lastLoginTime', 'costMs',
]);
function normalize(v) {
  if (Array.isArray(v)) return v.map(normalize);
  if (v && typeof v === 'object') {
    const out = {};
    Object.keys(v).sort().forEach(k => {
      if (DYNAMIC_KEYS.has(k)) return;
      out[k] = normalize(v[k]);
    });
    return out;
  }
  return v;
}

const login = await fetch(`${BASE}/api/auth/login`, {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'admin', password: 'Admin@123456' }),
});
const loginBody = await login.json();
const token = loginBody?.data?.token;
if (!token) { console.error('LOGIN FAILED', JSON.stringify(loginBody).slice(0, 300)); process.exit(1); }

const results = {};
for (const [key, path] of ENDPOINTS) {
  let rec;
  try {
    const resp = await fetch(`${BASE}${path}`, {
      headers: { 'Authorization': `Bearer ${token}` }, signal: AbortSignal.timeout(12000),
    });
    const text = await resp.text();
    let body;
    try { body = normalize(JSON.parse(text)); }
    catch { body = { _nonJson: text.slice(0, 200) }; }
    rec = { http: resp.status, body };
  } catch (e) {
    rec = { http: -1, body: { _error: String(e).slice(0, 200) } };
  }
  results[key] = rec;
}

const snapshot = { generatedAt: new Date().toISOString(), endpoints: results };
writeFileSync(OUT, JSON.stringify(snapshot, null, 2), 'utf8');
console.log(`WROTE ${OUT} with ${Object.keys(results).length} endpoints`);
for (const [k, v] of Object.entries(results)) {
  const code = v.body?.code;
  console.log(`${k.padEnd(16)} http=${v.http} code=${code}`);
}
