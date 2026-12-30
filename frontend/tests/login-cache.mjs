import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/utils/auth.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
})
const cache = new Map([['loginForm', { password: 'legacy', rememberMe: true }]])
const auth = {}
runInNewContext(outputText, {
  exports: auth,
  require(name) {
    assert.equal(name, '@/hooks/web/useCache')
    return { useCache: () => ({ wsCache: cache }), CACHE_KEY: { LoginForm: 'loginForm' } }
  }
})
assert.equal(cache.has('loginForm'), false)
const account = { tenantName: 'example', username: 'test', rememberMe: true }
const input = Object.freeze({ ...account, password: 'test-only', captchaVerification: 'temporary' })
auth.setLoginForm(input)
assert.deepEqual({ ...cache.get('loginForm') }, account)
assert.deepEqual({ ...auth.getLoginForm() }, account)
auth.setLoginForm({ ...input, rememberMe: false })
assert.equal(cache.has('loginForm'), false)
assert.equal(auth.getLoginForm(), undefined)
