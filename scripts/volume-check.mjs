// Run with Node.js 24. Uses the exported Room schema, no device data.
import { DatabaseSync } from 'node:sqlite'
import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'

const schema = JSON.parse(readFileSync(new URL('../core/database/schemas/com.medtrack.database.MedTrackDatabase/21.json', import.meta.url))).database
const db = new DatabaseSync(':memory:')
const sizes = { DirectoryItem:400, Product:50, Customer:1000, Sale:300000, Purchase:80000, BookEntry:100000, StockCount:20000 }
for (const e of schema.entities) {
  const name = e.tableName
  for (const sql of [e.createSql,...(e.indices??[]).map(i=>i.createSql)]) db.exec(sql.replaceAll('${TABLE_NAME}',name))
}
db.exec('BEGIN')
const choice=db.prepare('INSERT INTO SourceChoice(bucket,monthly,changed) VALUES(?,0,1)')
for(let i=0;i<1000;i++)choice.run('bucket'+i)
for (const [table,count] of Object.entries(sizes)) {
  const fields = schema.entities.find(e=>e.tableName===table).fields
  const statement = db.prepare('INSERT INTO '+table+' VALUES ('+fields.map(()=>'?').join()+')')
  for (let i=0;i<count;i++) {
    const values = {
      id:table+i, name:table+i, sortOrder:i+1, active:1, kind:i<100?'HOSPITAL':'PHARMACY',
      hospital:'DirectoryItem'+i%100, customer:'Customer'+i%1000, product:'Product'+i%50,
      terminal:'DirectoryItem'+i%400, day:new Date(Date.UTC(2026,0,1+(table==='StockCount'?Math.floor(i/400):i%28))).toISOString().slice(0,10),
      month:'2026-01',bucket:'bucket'+i%1000,quantity:1000, cents:8000, counted:1
    }
    statement.run(...fields.map(f=>values[f.columnName]??(!f.notNull?null:f.affinity==='TEXT'?'':0)))
  }
}
db.exec('COMMIT')
const one = sql => Object.values(db.prepare(sql).get())[0]
const list = db.prepare('SELECT c.id FROM Customer c LEFT JOIN DirectoryItem h ON h.id=c.hospital ORDER BY h.active DESC,h.sortOrder,h.name,h.id,c.sortOrder,c.name,c.id')
assert.equal(list.all()[0].id,'Customer0')
db.exec("UPDATE DirectoryItem SET sortOrder=CASE WHEN id='DirectoryItem99' THEN 1 WHEN id='DirectoryItem0' THEN 100 ELSE sortOrder END")
assert.equal(list.all()[0].id,'Customer99')
for (const table of ['Sale','Purchase','StockCount','BookEntry']) {
  const field = table==='BookEntry'?'cents':'quantity'
  const rows = db.prepare('SELECT product, SUM('+field+') total FROM '+table+' GROUP BY product').all()
  assert.equal(rows.length,50)
  for (const row of rows) assert.equal(row.total,sizes[table]/50*(field==='cents'?8000:1000))
}
// Compare what the old full-list observer and a scoped observer return to the app.
const counted='s.voided=0 AND (s.day IS NULL) = (SELECT monthly FROM SourceChoice WHERE bucket=s.bucket ORDER BY seq DESC LIMIT 1)'
const ordering=' ORDER BY s.month DESC, s.day DESC, s.created DESC'
const full='SELECT s.*, ('+counted+') AS counted FROM Sale s'+ordering
const current="SELECT s.* FROM Sale s WHERE s.product='Product0' AND "+counted+ordering
function run(sql){
  const start=performance.now()
  let fetched=0, total=0
  for (const row of db.prepare(sql).iterate()){
    fetched++
    if(row.product==='Product0' && row.counted!==0)total+=row.quantity
  }
  return {fetched,total,ms:Math.round(performance.now()-start)}
}
const scoped=run(current)
const baseline=run(full)
assert.equal(scoped.total,baseline.total)
assert.equal(scoped.total,6000000)
assert.equal(scoped.fetched,6000)
assert.equal(baseline.fetched,300000)
assert.ok(db.prepare('EXPLAIN QUERY PLAN '+current).all().some(r=>r.detail.includes('SEARCH s USING INDEX')))
console.log('In-memory SQLite, one product out of 50:',{baseline,scoped})
assert.equal(one('PRAGMA quick_check'),'ok')
assert.equal(db.prepare('PRAGMA foreign_key_check').all().length,0)
console.log('SQLite schema, ordering and product totals verified',sizes)
db.close()
