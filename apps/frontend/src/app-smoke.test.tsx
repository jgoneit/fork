/** @vitest-environment jsdom */

import type { Root } from 'react-dom/client'
import { afterEach, expect, it, vi } from 'vitest'
import indexHtml from '../index.html?raw'

const originalStorage = Object.getOwnPropertyDescriptor(window, 'localStorage')
let appRoot: Root | null = null

afterEach(() => {
  appRoot?.unmount()
  appRoot = null
  vi.resetModules()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  if (originalStorage) {
    Object.defineProperty(window, 'localStorage', originalStorage)
  }
  document.body.innerHTML = ''
})

it('renders the application when browser storage is unavailable', async () => {
  const blockedStorage = {
    getItem: vi.fn(() => {
      throw new DOMException('Storage is blocked', 'SecurityError')
    }),
    setItem: vi.fn(() => {
      throw new DOMException('Storage is blocked', 'SecurityError')
    }),
  }
  Object.defineProperty(window, 'localStorage', {
    configurable: true,
    value: blockedStorage,
  })

  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue({
    ok: true,
    status: 200,
    statusText: 'OK',
    headers: new Headers({ 'Content-Type': 'application/json' }),
    text: async () => '[]',
  } as Response)
  vi.stubGlobal('fetch', fetchMock)
  const shellDocument = new DOMParser().parseFromString(indexHtml, 'text/html')
  const shellRoot = shellDocument.getElementById('root')
  if (!shellRoot) throw new Error('HTML shell root is missing')
  document.body.innerHTML = `<div id="root">${shellRoot.innerHTML}</div>`

  const { mountForkApp } = await import('./bootstrap')
  appRoot = mountForkApp(document.getElementById('root')!)
  await waitFor(
    () =>
      document.querySelector('h1')?.textContent === '내 계획' &&
      document.body.textContent?.includes('아직 만든 계획이 없습니다') === true,
  )

  expect(document.body.textContent).toContain('아직 만든 계획이 없습니다')
  expect(document.getElementById('boot-fallback')).toBeNull()
  expect(fetchMock).toHaveBeenCalled()
})

it('keeps actionable guidance in the HTML shell when the app cannot start', () => {
  expect(indexHtml).toContain('이 안내가 계속 보이면 HTML 파일을 직접 열지 말고')
  expect(indexHtml).toContain('docker compose up --build --wait')
  expect(indexHtml).toContain('docker compose port frontend 8080')
  expect(indexHtml).toContain('http://localhost:3000/')
})

async function waitFor(predicate: () => boolean): Promise<void> {
  for (let attempt = 0; attempt < 50; attempt += 1) {
    if (predicate()) return
    await new Promise((resolve) => setTimeout(resolve, 20))
  }
  throw new Error('Application did not render before the timeout')
}
