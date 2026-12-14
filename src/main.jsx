import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App.jsx'
import './index.css'
import { confirmAndClearAppStorage } from './services/appStorage'

const APP_CACHE_VERSION = '2026-06-03-free-relevant-progress-v4'

async function clearStaleAppShellCache() {
  if (typeof window === 'undefined') return
  if (localStorage.getItem('knowledgePathAppCacheVersion') === APP_CACHE_VERSION) return

  try {
    if ('serviceWorker' in navigator) {
      const registrations = await navigator.serviceWorker.getRegistrations()
      await Promise.all(registrations.map(registration => registration.unregister()))
    }
    if ('caches' in window) {
      const keys = await caches.keys()
      await Promise.all(keys.map(key => caches.delete(key)))
    }
    localStorage.setItem('knowledgePathAppCacheVersion', APP_CACHE_VERSION)
    if (navigator.serviceWorker?.controller) {
      window.location.reload()
    }
  } catch (error) {
    console.warn('Unable to clear stale app shell cache:', error)
  }
}

clearStaleAppShellCache()

class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }
  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }
  componentDidCatch(error, errorInfo) {
    console.error('App crashed:', error, errorInfo);
  }
  render() {
    if (this.state.hasError) {
      return (
        <div style={{padding: 40, fontFamily: 'monospace', color: '#ef4444', background: '#fff', minHeight: '100vh'}}>
          <h2>应用崩溃</h2>
          <p style={{fontFamily: 'system-ui, sans-serif', color: '#374151', maxWidth: 520}}>
            应用遇到异常，请刷新后重试。详细错误已记录到浏览器控制台。
          </p>
          <div style={{marginTop: 20, display: 'flex', gap: 10}}>
            <button onClick={() => window.location.reload()}
              style={{padding: '10px 20px', background: '#10b981', color: '#fff', border: 'none', borderRadius: 8, cursor: 'pointer'}}>
              刷新页面
            </button>
            <button onClick={() => confirmAndClearAppStorage('确定要清除本应用数据并刷新吗？')}
              style={{padding: '10px 20px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: 8, cursor: 'pointer'}}>
              清除数据并刷新
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <ErrorBoundary>
      <App />
    </ErrorBoundary>
  </React.StrictMode>,
)
