import './setup'
import { createRoot } from 'react-dom/client'
import { App } from './App'
import { loadPersianFont } from './i18n'
import './styles.css'

loadPersianFont()

// Renderer errors are recorded locally for the crash report preview; nothing is
// sent unless the user presses Send in Settings.
window.addEventListener('error', (e) => {
  void window.bridge?.noteCrash('renderer', e.message || 'Renderer error', e.error instanceof Error ? e.error.stack : undefined).catch(() => undefined)
})
window.addEventListener('unhandledrejection', (e) => {
  const reason = e.reason as unknown
  void window.bridge?.noteCrash('renderer-rejection', reason instanceof Error ? reason.message : String(reason), reason instanceof Error ? reason.stack : undefined).catch(() => undefined)
})

createRoot(document.getElementById('root')!).render(<App />)
