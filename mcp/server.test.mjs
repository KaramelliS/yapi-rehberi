import test from 'node:test'
import assert from 'node:assert/strict'
import {mkdtemp,rm} from 'node:fs/promises'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {Client} from '@modelcontextprotocol/sdk/client/index.js'
import {StdioClientTransport} from '@modelcontextprotocol/sdk/client/stdio.js'
import {compile} from './plan.mjs'
const a={block:'minecraft:stone',x:0,z:0,x2:3,z2:2}
const plan={title:'Test',steps:[{title:'Kat',instruction:'Taş koy.',y:0,areas:[a]}]}
test('Geometri ve sınırlar',()=>{
  assert.equal(compile(plan).summary.total,12)
  for(const area of [a,{...a,x:5},{...a,z2:64},{...a,block:"minecraft:air"},{...a,block:"minecraft:uydurma"}]){
    assert.throws(()=>compile({...plan,steps:[{...plan.steps[0],areas:[a,area]}]}))
  }
})
test('MCP üzerinden örnek, önizleme, kayıt ve hatalı plan sonrası okuma',async t=>{
  const dir=await mkdtemp(join(tmpdir(),'yapi-'))
  const client=new Client({name:'test',version:'1'})
  t.after(async()=>{await client.close();await rm(dir,{recursive:true,force:true})})
  await client.connect(new StdioClientTransport({command:process.execPath,args:['server.mjs'],env:{YAPI_DIR:dir}}))
  const call=async(name,args={})=>client.callTool({name,arguments:args})
  const data=async(...args)=>JSON.parse((await call(...args)).content[0].text)
  assert.equal((await client.listTools()).tools.length,5)
  assert.equal((await data('plan_preview',plan)).total,12)
  assert.equal((await data('plan_read')).summary.total,82)
  assert.equal((await data('plan_publish',plan)).counts[a.block],12)
  assert.ok((await call('plan_publish',{...plan,steps:plan.steps.concat(plan.steps)})).isError)
  assert.deepEqual((await data('plan_read')).plan,plan)
  const {plans:[{id}]}=await data('plan_list')
  await data('plan_publish',{...plan,title:'İkinci'})
  assert.equal((await data('plan_list')).total,2)
  assert.equal((await data('plan_restore',{id})).title,plan.title)
  assert.equal((await data('plan_list')).total,2)
  assert.ok((await call('plan_restore',{id:'../../file'})).isError)
  assert.deepEqual((await data('plan_read')).plan,plan)
})

test('Merdiven, kütük ve yarım blok yönleri',()=>{
  const area=(block,props)=>({...plan,steps:[{...plan.steps[0],areas:[{...a,block:'minecraft:'+block,...props}]}]})
  for(const facing of ['north','east','south','west']){
    const input=area('oak_stairs',{facing,half:'bottom'})
    assert.deepEqual(compile(input).plan,input)
  }
  assert.throws(()=>compile(area('oak_stairs',{facing:'up'})))
  assert.throws(()=>compile(area('oak_stairs',{axis:'z'})))
  assert.throws(()=>compile(area('glass',{half:'top'})))
  assert.throws(()=>compile(area('smooth_basalt',{axis:'x'})))
  assert.equal(compile(area('oak_log',{axis:'x'})).summary.total,12)
  assert.equal(compile(area('oak_slab',{half:'top'})).summary.total,12)
})

test('Otomatik havuzun tabanı ve kenarları kapalı olmalı',async()=>{
  const {readFile}=await import('node:fs/promises')
  const villa=JSON.parse(await readFile(new URL('../plans/villa.json',import.meta.url),'utf8'))
  assert.equal(compile(villa).summary.total,1459)
  assert.throws(()=>compile({...villa,pool:{...villa.pool,y:2}}))
  assert.throws(()=>compile({...villa,pool:{...villa.pool,x:1}}))
})
