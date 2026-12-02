/* UI integration with controlled API fixtures; Neo4j/MySQL are verified separately by JUnit. */
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const http = require('node:http')
const { chromium } = require(process.env.WMS_PLAYWRIGHT_PATH || 'playwright')

const root = path.resolve(__dirname, '../../pressure-wms-frontend/dist')
const screenshots = path.join(__dirname, 'screenshots')
fs.mkdirSync(screenshots, { recursive: true })
const nodes = [{ id: 'a', name: '库管员', type: '角色', degree: 2 }, { id: 'b', name: '入库单', type: '单据', degree: 2 }, { id: 'd', name: '仓储规范.txt', type: '文档', degree: 2 }]
const links = [{ id: 'r1', source: 'a', target: 'b', type: '审核', weight: 1, docId: 9, filename: '仓储规范.txt', evidence: '库管员审核入库单。<img src=x onerror="window.badEvidence=true">' }, { id: 'r2', source: 'd', target: 'a', type: '提及', weight: 1, docId: 9, filename: '仓储规范.txt' }]
const graph = { nodes, links, available: true, seeds: ['库管员'], truncated: false }
const graphStatus = { available: true, entities: 2, relations: 1, documents: 1, pendingDocuments: 0 }
const status = { documentCount: 1, graph: graphStatus, chat: { mode: 'fixture', fallback: true } }

async function main() {
  const server = http.createServer((request, response) => {
    let file = path.join(root, decodeURIComponent(new URL(request.url, 'http://localhost').pathname))
    if (!file.startsWith(root)) { response.writeHead(403); return response.end() }
    if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) file = path.join(root, 'index.html')
    const types = { '.html': 'text/html', '.js': 'application/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png', '.ttf': 'font/ttf', '.woff': 'font/woff' }
    response.setHeader('Content-Type', types[path.extname(file)] || 'application/octet-stream')
    fs.createReadStream(file).pipe(response)
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  const browser = await chromium.launch({ channel: 'msedge', headless: true })
  const page = await browser.newPage({ viewport: { width: 1440, height: 1050 } })
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  await page.addInitScript(() => { localStorage.setItem('token', 'ui-test-token'); localStorage.setItem('username', '图谱演示') })
  await page.route('**/api/**', async route => {
    const request = route.request(), url = new URL(request.url())
    let data = {}
    if (url.pathname.endsWith('/user/info')) data = { userId: 7, username: '图谱演示', realName: '图谱演示', roles: ['admin'], permissions: [] }
    else if (url.pathname.endsWith('/graph/status')) data = graphStatus
    else if (url.pathname.endsWith('/graph/subgraph')) data = url.searchParams.get('keyword') === 'no-match' ? { nodes: [], links: [], available: true, note: '没有匹配的已同步图谱' } : graph
    else if (url.pathname.endsWith('/graph/rebuild')) data = { available: true, synced: 1, pendingDocuments: 0, note: '图谱重建完成' }
    else if (url.pathname.endsWith('/rag/status')) data = status
    else if (url.pathname.endsWith('/rag/history')) data = []
    else if (url.pathname.endsWith('/rag/chat')) {
      const payload = request.postDataJSON(), degraded = payload.question.includes('未知')
      data = { sessionId: payload.sessionId, mode: degraded ? 'rag' : payload.mode, requestedMode: payload.mode,
        answer: degraded ? '当前私有知识库中没有可引用的相关资料。' : '库管员负责审核入库单。[1]',
        sources: [], degradeNote: degraded ? '图谱未找到可引用的明确关系，本次使用 RAG' : '',
        graph: degraded ? { facts: [] } : { view: graph, facts: ['库管员 —[审核]→ 入库单，来源《仓储规范.txt》，原文：库管员审核入库单。'] } }
    }
    await route.fulfill({ json: { code: 200, data } })
  })
  const address = 'http://127.0.0.1:' + server.address().port
  try {
    await page.goto(address + '/#/rag/graph')
    await page.getByText('实体关系网络', { exact: true }).waitFor()
    await page.locator('.knowledge-graph canvas').waitFor()
    await page.locator('.graph-relations .el-table__row').first().click()
    await page.getByText('关系依据', { exact: true }).waitFor()
    assert.equal(await page.locator('.graph-detail img').count(), 0, 'evidence must render as text')
    assert.equal(await page.evaluate(() => window.badEvidence), undefined)
    links[0].evidence = '库管员审核入库单。'
    await page.getByRole('button', { name: '查询图谱', exact: true }).click()
    await page.locator('.graph-relations .el-table__row').first().click()
    await page.screenshot({ path: path.join(screenshots, 'graph-desktop.png'), fullPage: true })
    await page.getByPlaceholder('搜索实体或文件名').fill('no-match')
    await page.getByRole('button', { name: '查询图谱', exact: true }).click()
    await page.getByText('没有匹配的已同步图谱', { exact: true }).waitFor()
    await page.getByRole('button', { name: '查看全图', exact: true }).click()
    await page.locator('.graph-relations .el-table__row').first().waitFor()
    await page.getByRole('button', { name: '重建图谱', exact: true }).click()
    await page.getByText('图谱已重建：1 份文档', { exact: true }).waitFor()
    // Feedback has been asserted; dismiss its transient overlay before capturing the layouts.
    await page.locator('.el-message').evaluateAll(elements => elements.forEach(element => element.remove()))
    await page.setViewportSize({ width: 390, height: 844 })
    await page.screenshot({ path: path.join(screenshots, 'graph-mobile.png'), fullPage: true })
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'graph must fit mobile viewport')
    await page.setViewportSize({ width: 1440, height: 1050 })
    await page.goto(address + '/#/rag/chat')
    await page.getByRole('button', { name: 'GraphRAG 沿实体关系查找' }).click()
    await page.getByPlaceholder('例如：谁负责审核入库单？Ctrl + Enter 发送').fill('谁审核入库单？')
    await page.getByRole('button', { name: '发送问题', exact: true }).click()
    await page.getByText('库管员负责审核入库单。[1]', { exact: true }).waitFor()
    await page.getByText('本次检索的关系图', { exact: true }).waitFor()
    await page.screenshot({ path: path.join(screenshots, 'chat-desktop.png'), fullPage: true })
    await page.getByPlaceholder('例如：谁负责审核入库单？Ctrl + Enter 发送').fill('未知问题')
    await page.getByRole('button', { name: '发送问题', exact: true }).click()
    await page.getByText('图谱未找到可引用的明确关系，本次使用 RAG', { exact: true }).waitFor()
    assert.equal(await page.locator('.assistant .el-tag').last().innerText(), 'RAG')
    await page.setViewportSize({ width: 390, height: 844 })
    await page.locator('.chat-log').evaluate(element => { element.scrollTop = element.scrollHeight })
    await page.screenshot({ path: path.join(screenshots, 'chat-mobile.png'), fullPage: true })
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'chat must fit mobile viewport')
    await page.getByRole('button', { name: '新会话', exact: true }).click()
    assert.equal(await page.locator('.chat-message').count(), 0)
    assert.deepEqual(errors, [])
    console.log('PASS: graph rendering, evidence safety, search, rebuild, GraphRAG, fallback, session reset, desktop/mobile layout; no page errors.')
  } finally { await browser.close(); await new Promise(resolve => server.close(resolve)) }
}
main().catch(error => { console.error(error); process.exit(1) })
