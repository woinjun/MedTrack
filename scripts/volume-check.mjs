// Run with Node.js 24. Uses the exported Room schema, no device data.
import { DatabaseSync } from 'node:sqlite'
import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'

const schema = JSON.parse(readFileSync(new URL('../core/database/schemas/com.medtrack.database.MedTrackDatabase/20.json', import.meta.url))).database
const db = new DatabaseSync(':memory:')
const sizes = { DirectoryItem:400, Product:50, Customer:1000, Sale:100000, Purchase:20000, BookEntry:50000, StockCount:10000 }
for (const e of schema.entities) {
  const name = e.tableName
  for (const sql of [e.createSql,...(e.indices??[]).map(i=>i.createSql)]) db.exec(sql.replaceAll('${TABLE_NAME}',name))
}
db.exec('BEGIN')
for (const [table,count] of Object.entries(sizes)) {
  const fields = schema.entities.find(e=>e.tableName===table).fields
  const statement = db.prepare('INSERT INTO '+table+' VALUES ('+fields.map(()=>'?').join()+')')
  for (let i=0;i<count;i++) {
    const values = {
      id:table+i, name:table+i, sortOrder:i+1, active:1, kind:i<100?'HOSPITAL':'PHARMACY',
      hospital:'DirectoryItem'+i%100, customer:'Customer'+i%1000, product:'Product'+i%50,
      terminal:'DirectoryItem'+i%400, day:new Date(Date.UTC(2026,0,1+Math.floor(i/400))).toISOString().slice(0,10),
      quantity:1000, cents:8000, counted:1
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
assert.equal(one('PRAGMA quick_check'),'ok')
console.log('SQLite schema, ordering and product totals verified',sizes)
db.close()
