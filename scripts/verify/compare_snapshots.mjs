// 验收快照比对：对比改前/改后两份探针快照，输出逐项差异
// 用法: node compare_snapshots.mjs <改前快照.json> <改后快照.json>
import { readFileSync } from 'fs';
const [beforePath, afterPath] = process.argv.slice(2);
if (!beforePath || !afterPath) { console.error('用法: node compare_snapshots.mjs <before.json> <after.json>'); process.exit(1); }

const a = JSON.parse(readFileSync(beforePath, 'utf8')).endpoints;
const b = JSON.parse(readFileSync(afterPath, 'utf8')).endpoints;
const keys = [...new Set([...Object.keys(a), ...Object.keys(b)])].sort();
const diff = [], same = [], missing = [];
for (const k of keys) {
  if (!(k in a) || !(k in b)) { missing.push(k); continue; }
  // 允许 code 相同但业务无变化的规范化比对；http 与 body 全等才算一致
  (JSON.stringify(a[k]) === JSON.stringify(b[k]) ? same : diff).push(k);
}
console.log(`接口总数=${keys.length}  一致=${same.length}  差异=${diff.length}  缺失=${missing.length}`);
if (diff.length) {
  console.log('\n=== 差异接口（逐条标注）===');
  for (const k of diff) {
    console.log(`\n[${k}]`);
    console.log('  BEFORE:', JSON.stringify(a[k]).slice(0, 500));
    console.log('  AFTER :', JSON.stringify(b[k]).slice(0, 500));
  }
}
if (missing.length) console.log('\n缺失接口: ' + missing.join(', '));
if (!diff.length && !missing.length) console.log('\n结论: 全部接口改前改后响应完全一致，零回归');
process.exit(diff.length || missing.length ? 2 : 0);
