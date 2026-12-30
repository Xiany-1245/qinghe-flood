// 仅在 CI 新建的空库中执行写入和模拟签发。
import {chromium} from 'playwright'
import assert from 'node:assert/strict'
assert.equal(process.env.CI, 'true')
const base='http://127.0.0.1:18088'
const browser=await chromium.launch({headless:true})
const t=()=>Date.now()
let start=t(), current
const log=(...args)=>console.log(t()-start,...args)
const btn=(p,name)=>p.getByRole('button',{name,exact:true}).click()
const frames=[]
async function login(role){
 const p=await browser.newPage({viewport:{width:1440,height:900}})
 p.setDefaultTimeout(30000)
 p.on('pageerror',e=>log('error',e.message.slice(0,100)))
 p.on('response',r=>{if(r.status()>=400)log('HTTP',new URL(r.url()).pathname,r.status())})
 p.on('websocket',ws=>ws.on('framereceived',f=>{const type=JSON.parse(f.payload).type;frames.push(type);log(role,type)}))
 await p.goto(base+'/login')
 await p.locator('#username').fill(role)
 await p.locator('#password').fill(process.env.DEMO_PASSWORD || '123456')
 await p.locator('.submit').click()
 await p.waitForURL(base+'/')
 return p
}
async function action(p,path,click){
 const wait=p.waitForResponse(r=>r.request().method()==='POST'&&r.url()===base+'/api/v1'+path)
 await click()
 const r=await wait
 const data=await r.json()
 assert.ok(r.ok(),data.message)
 log(path,r.status(),data.status,data.taskId||data.batchId)
 return data
}
try{
const f=current=await login('forecaster'), l=await login('leader')
await f.goto(base+'/observations')
await f.locator('input[type=file]').setInputFiles('flood-engine/src/test/resources/events/event4.csv')
assert.match(await f.locator('#event option:checked').innerText(),/event4/)
start=t()
const batch=await action(f,'/batches',()=>btn(f,'导入并质控'))
await f.waitForURL(/batch=/)
await f.goto(base+'/?view=start&batch='+batch.batchId)
await f.locator('button.action[type=submit]:enabled').waitFor()
const calc=t()
const task=await action(f,'/forecasts',()=>f.locator('button.action[type=submit]').click())
const path='/forecasts/'+task.taskId
await f.getByRole('button',{name:'提交审核',exact:true}).waitFor({timeout:60000})
log('Ready after',t()-calc)
await btn(f,'提交审核')
await action(f,path+'/submit',()=>btn(f,'确认提交'))
current=l
await l.goto(base+'/?task='+task.taskId)
await btn(l,'签发预报')
const product=await action(l,path+'/issue',()=>btn(l,'确认签发'))
log('issued',product.productNo,product.points.length)
assert.equal(product.points.length,40)
const trace=l.waitForResponse(r=>r.url().endsWith('/trace'))
await l.goto(base+'/products?no='+product.productNo+'&tab=trace')
assert.ok((await trace).ok())
current=f
await f.goto(base+'/?task='+task.taskId)
await btn(f,'原样重算')
const diff=f.waitForResponse(r=>r.url().endsWith('/differences'))
await action(f,path+'/replay',()=>btn(f,'开始计算'))
const d=await (await diff).json()
assert.equal(d.differenceCount,0)
assert.equal(d.points.length,40)
log('diff',d.differenceCount,d.points.length)
await f.getByText(/0 个时段存在差异/).waitFor()
assert.ok(frames.includes('MESSAGE'))
console.log('PASS')
}catch(e){console.log(e.message.slice(0,470));if(current)console.log((await current.locator('body').innerText()).slice(-380));process.exitCode=1}
finally{await browser.close();}
