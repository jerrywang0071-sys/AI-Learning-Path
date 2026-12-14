import { useEffect, useState } from 'react'
import { apiRequest } from '../services/apiClient'

export default function AdminPanel({ onClose }) {
  const [overview, setOverview] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => {
    let active = true
    apiRequest('/admin/overview')
      .then(data => { if (active) setOverview(data) })
      .catch(() => { if (active) setError('无法读取管理数据，请检查当前账号权限。') })
    return () => { active = false }
  }, [])

  return (
    <>
      <div className="modal-overlay active" onClick={onClose} />
      <section role="dialog" aria-label="管理概览" className="admin-panel">
        <div className="admin-header">
          <h3>管理概览</h3>
          <button className="close-btn" aria-label="关闭" onClick={onClose}>×</button>
        </div>
        <div className="admin-section">
          {error || (overview ? <p>注册用户数　{overview.userCount}</p> : '正在读取…')}
        </div>
      </section>
    </>
  )
}
