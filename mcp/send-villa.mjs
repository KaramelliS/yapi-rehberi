import {Client} from '@modelcontextprotocol/sdk/client/index.js'
import {StdioClientTransport} from '@modelcontextprotocol/sdk/client/stdio.js'
import {readFile} from 'node:fs/promises'
import assert from 'node:assert/strict'
import {fileURLToPath} from 'node:url'
const client=new Client({name:'villa',version:'3'})
await client.connect(new StdioClientTransport({command:process.execPath,args:[fileURLToPath(new URL('./server.mjs',import.meta.url))]}))
try {
 const plan=JSON.parse(await readFile(new URL('../plans/villa.json',import.meta.url),'utf8'))
 async function call(name,args={}){const r=await client.callTool({name,arguments:args});assert(!r.isError,r.content[0].text);return JSON.parse(r.content[0].text)}
 const preview=await call('plan_preview',plan)
 const prior=await call('plan_read')
 assert.equal(preview.title,prior.summary.title)
 assert.deepEqual(preview.counts,prior.summary.counts)
 const result=await call('plan_publish',plan)
 assert.deepEqual((await call('plan_read')).plan,plan)
 console.log(result)
}finally{await client.close()}
