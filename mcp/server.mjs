import {McpServer} from '@modelcontextprotocol/sdk/server/mcp.js'
import {StdioServerTransport} from '@modelcontextprotocol/sdk/server/stdio.js'
import {z} from "zod"
import {history, restore, schema, current, publish, compile} from './plan.mjs'

const server=new McpServer({name:'yapi-rehberi',version:'0.11.0'})
const guide='Minecraft Java 26.4.1. Write Turkish instructions. Each step is one horizontal layer with inclusive rectangles x,z to x2,z2 (defaults to one cell). Origin northwest. +x east, +z south. At most 6 block types per step. Build bottom up, no overlaps. Use vanilla solid placeable blocks with a 1:1 item ratio. Always specify facing (direction stairs ascend) and half for stairs, half for slabs, axis for logs. Describe orientation in instructions. If there is a pool, specify its interior as the pool field with a full floor and solid sides. No double-height blocks.'
function tool(name,description,inputSchema,action) {
  server.registerTool(name,{description,inputSchema},async args=>{
    try {return {content:[{type:'text',text:JSON.stringify(await action(args))}]}}
    catch(e) {return {isError:true,content:[{type:'text',text:e.message}]}}
  })
}
tool('plan_preview','Check counts and geometry without saving. '+guide,schema,p=>compile(p).summary)
tool('plan_publish','Replace active local Fabric guide. Open with B in game. '+guide,schema,publish)
tool('plan_read','Read current local guide and materials.',{},current)
tool('plan_list','List saved Minecraft plans, most recent first, 20 per page.',{offset:z.number().int().nonnegative().optional()},history)
tool('plan_restore','Activate a previously saved Minecraft plan using its id from plan_list.',{id:z.string().regex(/^[a-f0-9]{24}$/)},restore)
await server.connect(new StdioServerTransport())
