import {createHash} from "node:crypto"
import {z} from 'zod'
import {mkdir, writeFile, rename, readFile, readdir, stat} from 'node:fs/promises'
import {join} from 'node:path'
import {homedir} from 'node:os'

const blocks = new Set((await readFile(new URL('./blocks.txt', import.meta.url),'utf8')).trim().split(/\r?\n/))
const coord = z.number().int().min(0).max(111)
const height = z.number().int().min(0).max(223)
const label = n => z.string().trim().min(1).max(n).regex(/^[^§\u0000-\u001f]+$/u)
export const schema = z.object({
  title: label(50),
  pool: z.object({x:coord,z:coord,x2:coord,z2:coord,y:height}).strict().optional()
    .describe('Optional one-deep automatic pool. Include solid floor and four sealed side walls in steps.'),
  steps: z.array(z.object({
    title: label(40), instruction: label(150),
    y: height.describe('Height above base, starting at 0'),
    areas: z.array(z.object({
      block: z.string().regex(/^minecraft:[a-z0-9_]{1,64}$/),
      facing: z.enum(['north','east','south','west']).optional().describe('Stairs rise toward this direction before world rotation'),
      half: z.enum(['bottom','top']).optional().describe('Stairs or slabs'),
      axis: z.enum(['x','y','z']).optional().describe('Log or pillar axis'),
      x: coord, z: coord, x2: coord.optional(), z2: coord.optional()
    }).strict()).min(1).max(256)
  }).strict()).min(1).max(512)
}).strict()

export function compile(input) {
  const plan = schema.parse(input)
  const seen = new Set(), counts = {}
  let width = 0, depth = 0, height = 0
  for (const {y,areas} of plan.steps) {
    if(new Set(areas.map(a=>a.block)).size>6) throw Error("Bir adımda en fazla 6 blok türü kullan.")
    for (const {block,x,z,x2=x,z2=z,facing,half,axis} of areas) {
      if (!blocks.has(block))
        throw Error('Desteklenmeyen blok: '+block+' (mcp/blocks.txt)')
      if (facing && !block.endsWith('_stairs')) throw Error('Yön yalnızca merdivenler için geçerli.')
      if (half && !/_(stairs|slab)$/.test(block)) throw Error('Yarım blok veya merdiven seç.')
      if (axis && (['minecraft:mushroom_stem','minecraft:smooth_basalt'].includes(block) || !/_(log|wood|stem|hyphae|pillar|basalt|bamboo_block)$/.test(block) && !['minecraft:basalt','minecraft:bamboo_block'].includes(block)))
        throw Error('Bu blok eksen desteklemiyor.')
      if (x2<x || z2<z) throw Error('Bitiş koordinatı başlangıçtan küçük.')
      for(let i=x;i<=x2;i++) for(let j=z;j<=z2;j++) {
        const key = [i,y,j].join(',')
        if (seen.has(key)) throw Error('Çakışan blok: '+key)
        seen.add(key)
        if (seen.size>131072) throw Error('131072 blok sınırı aşıldı.')
        counts[block]=(counts[block]??0)+1
      }
      width=Math.max(width,x2+1)
      depth=Math.max(depth,z2+1)
      height=Math.max(height,y+1)
    }
  }
  if(plan.pool) {
    const {x,z,x2,z2,y}=plan.pool
    if(x2<x || z2<z || y===0) throw Error('Havuz sınırı geçersiz.')
    const full=(a,b,c)=>seen.has([a,b,c].join(','))
    for(let i=x;i<=x2;i++)for(let j=z;j<=z2;j++){
      if(full(i,y,j) || !full(i,y-1,j) || (i===x&&!full(i-1,y,j)) || (i===x2&&!full(i+1,y,j))
        || (j===z&&!full(i,y,j-1)) || (j===z2&&!full(i,y,j+1)))
        throw Error('Havuzun içi boş, tabanı ve kenarları kapalı olmalı.')
    }
  }
  if(Buffer.byteLength(JSON.stringify(plan))>6000000) throw Error('Plan çok büyük.')
  return {plan,summary:{title:plan.title,width,depth,height,steps:plan.steps.length,total:seen.size,counts}}
}

async function planDirectory() {
  if(process.env.YAPI_DIR) return process.env.YAPI_DIR
  try {
    return JSON.parse(await readFile(new URL('./local.json',import.meta.url),'utf8')).directory
  } catch(e) {
    if(e.code!=='ENOENT') throw e
    return join(homedir(),'.yapi-rehberi')
  }
}
const dir=await planDirectory()
const file=join(dir,'active.json')
const library=join(dir,'plans')
async function atomicSave(destination,plan) {
  const temp=join(dir,crypto.randomUUID()+'.tmp')
  await writeFile(temp,JSON.stringify(plan),{flag:'wx'})
  await rename(temp,destination)
}
async function archive(plan) {
  const id=createHash('sha256').update(JSON.stringify(plan)).digest('hex').slice(0,24)
  await atomicSave(join(library,id+'.json'),plan)
  return id
}
export async function publish(input) {
  const {plan,summary}=compile(input)
  await mkdir(library,{recursive:true})
  try {
    const previous=JSON.parse(await readFile(file,'utf8'))
    if(schema.safeParse(previous).success) await archive(previous)
  } catch(e) {
    if(e.code!=='ENOENT' && !(e instanceof SyntaxError)) throw e
  }
  const id=await archive(plan)
  await atomicSave(file,plan)
  return {...summary,id}
}
export async function history({offset=0}={}) {
  await mkdir(library,{recursive:true})
  const entries=[]
  for(const name of await readdir(library)) {
    if(!/^[a-f0-9]{24}\.json$/.test(name)) continue
    const path=join(library,name)
    entries.push({path,id:name.slice(0,24),time:(await stat(path)).mtimeMs})
  }
  const plans=[]
  for(const {path,id,time} of entries.sort((a,b)=>b.time-a.time).slice(offset,offset+20)) {
    try {
      const {title,steps}=schema.parse(JSON.parse(await readFile(path,'utf8')))
      plans.push({id,title,steps:steps.length,saved:new Date(time).toISOString()})
    } catch {plans.push({id,error:'Plan okunamadı'})}
  }
  return {total:entries.length,plans}
}
export async function restore({id}) {
  if(!/^[a-f0-9]{24}$/.test(id)) throw Error('Geçersiz plan kimliği')
  return publish(JSON.parse(await readFile(join(library,id+'.json'),'utf8')))
}
export async function current() {
  try {return compile(JSON.parse(await readFile(file,'utf8')))}
  catch(e) {
    if(e.code!=='ENOENT') throw e
    return compile(JSON.parse(await readFile(new URL('../src/main/resources/demo.json',import.meta.url),'utf8')))
  }
}
