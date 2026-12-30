import {readFileSync, readdirSync} from 'node:fs'
import assert from 'node:assert/strict'
import {join} from 'node:path'

// 对照两个服务的控制器和契约，忽略路径变量的命名差异。
for (const [module, file] of [['flood-server','flood-server'],['flood-model-service','model-service']]) {
  const root = module + '/src/main/java'
  const normalize = path => path.replace(/\{[^}]+\}/g, '{}')
  const routes = []
  for (const name of readdirSync(root, {recursive:true}).filter(n=>n.endsWith('.java'))) {
    const code = readFileSync(join(root,name),'utf8')
    if (!code.includes('@RestController')) continue
    const prefix = code.match(/@RequestMapping\("([^"]+)"\)/)?.[1] || ''
    const constant = code.match(/String PATH = "([^"]+)"/)?.[1] || ''
    for (const [,verb,params=''] of code.matchAll(/@(Get|Post|Put|Patch|Delete)Mapping(?:\(([^)]*)\))?/g)) {
      const path = prefix + (params.startsWith('PATH') ? constant : '') + (params.match(/"(\/[^"]*)"/)?.[1] || '')
      routes.push(verb.toUpperCase()+' '+normalize(path))
    }
  }
  const expected = []
  let current
  const doc = readFileSync('contracts/'+file+'.yaml','utf8')
  for (const line of doc.split(/\r?\n/)) {
    if (line.startsWith('  /')) current = normalize(line.trim().slice(0,-1))
    const op = line.match(/^    (get|post|put|patch|delete):/)
    if (op) expected.push(op[1].toUpperCase()+' '+current)
  }
  assert.deepEqual(routes.sort(),expected.sort())
  console.log(file, routes.length, 'HTTP routes matched')
}
