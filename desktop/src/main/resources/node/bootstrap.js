'use strict'

// catpaw-style node bundle host: bundles export start(config) instead of being runnable scripts.
// Mirrors fongmi's nodejs bootstrap: the host injects its bridge port and token so the bundle
// can push messages (openInternalWebview, toast, ...) back to the desktop app.

const http = require('http')
const path = require('path')
const crypto = require('crypto')

const [, , indexPath, configPath, dataRoot, bridgePortText, bridgeTokenText, nodeKeyText] = process.argv

const bridgePort = Number(bridgePortText) || 0

const bridgeToken = bridgeTokenText || ''

const nodeKey = nodeKeyText || ''

const BRIDGE_TOKEN_HEADER = 'X-CatVod-Token'

const NODE_KEY_HEADER = 'X-AVBox-Node'

if (!indexPath) {
    console.log('NODE_BOOTSTRAP_ERROR=missing bundle path')
    process.exit(2)
}

process.env.CATVOD_DISABLE_AUTOSTART = '1'
process.env.HOST = '127.0.0.1'
process.env.PORT = '0'
if (dataRoot) {
    process.env.HOME = dataRoot
    try {
        process.chdir(dataRoot)
    } catch (ignored) {
    }
}

let server = null

function isBridgeRequest(input, options = {}) {
    let host
    let port
    let requestPath
    let method = options.method
    if (typeof input === 'string' || input instanceof URL) {
        const target = new URL(input)
        host = target.hostname
        port = target.port || (target.protocol === 'https:' ? '443' : '80')
        requestPath = target.pathname
    } else if (input && typeof input === 'object') {
        host = input.hostname || input.host
        port = input.port
        requestPath = input.path || input.pathname
        method = input.method
    }
    return bridgePort > 0
        && String(method || 'GET').toUpperCase() === 'POST'
        && (host === '127.0.0.1' || host === 'localhost')
        && Number(port) === bridgePort
        && String(requestPath || '').split('?', 1)[0] === '/msg'
}

if (bridgePort > 0 && bridgeToken) {
    const originalHttpRequest = http.request
    http.request = function bridgeAuthedRequest(...args) {
        const input = args[0]
        const options = args[1] && typeof args[1] === 'object' ? args[1] : {}
        if (!isBridgeRequest(input, options)) return originalHttpRequest.apply(this, args)
        if (typeof input === 'string' || input instanceof URL) {
            const secured = {
                ...options,
                headers: { ...(options.headers || {}), [BRIDGE_TOKEN_HEADER]: bridgeToken, [NODE_KEY_HEADER]: nodeKey },
            }
            if (args[1] && typeof args[1] === 'object') args[1] = secured
            else args.splice(1, 0, secured)
        } else {
            args[0] = {
                ...input,
                headers: { ...(input.headers || {}), [BRIDGE_TOKEN_HEADER]: bridgeToken, [NODE_KEY_HEADER]: nodeKey },
            }
        }
        return originalHttpRequest.apply(this, args)
    }
}

// Without an injected bridge the bundle must not treat this server as the host,
// otherwise every messageToDart call is dropped as a self call.
globalThis.catDartServerPort = () => (bridgePort > 0 ? bridgePort : 0)

// 与 fongmi 对齐的健康探针：宿主用它区分「进程还在但服务已死」与「服务正常」。
function serveHealth(req, res) {
    req.resume()
    const actual = Buffer.from(String(req.headers['x-catvod-token'] || ''))
    const expected = Buffer.from(bridgeToken || '')
    const same = expected.length > 0 && actual.length === expected.length && crypto.timingSafeEqual(actual, expected)
    if (req.method !== 'GET' || !same) {
        res.writeHead(403)
        return res.end()
    }
    res.setHeader('Content-Type', 'application/json')
    res.end(JSON.stringify({ value: 42, pid: process.pid, version: process.version }))
}

globalThis.catServerFactory = handler => {
    server = http.createServer((req, res) => {
        if (String(req.url || '').split('?', 1)[0] !== '/__catvod_health') return handler(req, res)
        return serveHealth(req, res)
    })
    const listen = server.listen.bind(server)
    server.listen = (...args) => {
        const callback = typeof args[args.length - 1] === 'function' ? args[args.length - 1] : undefined
        return listen({ host: '127.0.0.1', port: 0, exclusive: true }, callback)
    }
    server.once('listening', () => {
        const address = server.address()
        if (address && typeof address === 'object') {
            console.log('listening on http://127.0.0.1:' + address.port)
        }
    })
    return server
}

function unwrap(module) {
    return module && (module.default || module)
}

async function main() {
    const bundle = unwrap(require(path.resolve(indexPath)))
    if (!bundle || typeof bundle.start !== 'function') {
        // Plain node server bundles start listening as a require side effect.
        return
    }
    let config = {}
    if (configPath) {
        try {
            config = unwrap(require(path.resolve(configPath))) || {}
        } catch (error) {
            console.log('NODE_BOOTSTRAP_WARN=config load failed: ' + error)
        }
    }
    await bundle.start(config)
}

main().catch(error => {
    console.log('NODE_BOOTSTRAP_ERROR=' + String((error && (error.stack || error.message)) || error))
    setTimeout(() => process.exit(1), 100)
})
