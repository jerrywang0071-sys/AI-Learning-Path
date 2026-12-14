import { PlusIcon, SettingsIcon, ArrowBackIcon, BookOpenIcon, CrawlerIcon, TrashIcon, PetIcon } from './icons'
import BackendAuthPanel from './BackendAuthBar'
import { useState } from 'react'
import { checkApiHealth, getApiBaseUrl } from '../services/apiClient'
import { getModelHintLines, MODEL_GROUPS } from '../data/modelCatalog'
import { getDailyGoalProgress } from '../utils/dailyGoal'

export default function Sidebar({ isOpen, onClose, desktop = false, conversations, currentConversationId, onSelectConversation, onNewConversation, onDeleteConversation, apiKey, onApiKeyChange, showSettings, onOpenCrawler, onOpenLearningStats, showToast, onCloseSettings, selectedModel, onModelChange, customApiBaseUrl, onCustomApiBaseUrlChange, customApiModel, onCustomApiModelChange, mbtiType, onOpenMbti, dailyGoal, onDailyGoalChange, dailyCompleted, petImage, petMode, backendUser, onBackendLogin, onBackendRegister, onBackendLogout, onSaveBackendAiKey }) {
  const [healthStatus, setHealthStatus] = useState('')
  const modelHintLines = getModelHintLines(selectedModel)
  const apiBaseUrl = getApiBaseUrl()
  const dailyProgress = getDailyGoalProgress(dailyCompleted, dailyGoal)

  const runHealthCheck = async () => {
    setHealthStatus('检查中...')
    try {
      const result = await checkApiHealth()
      setHealthStatus(result.status === 'UP' ? '后端连接正常' : '后端状态：' + result.status)
    } catch (error) {
      setHealthStatus(error.message || '后端连接失败')
    }
  }

  const sidebarContent = (
    <>
      <div className="sidebar-header">
          <div className="sidebar-avatar">
            <PetIcon petImage={petImage} petMode={petMode} />
          </div>
          <span className="sidebar-name">AI Learning</span>
          <button className="new-chat-btn" onClick={onNewConversation} title="新建对话">
            <PlusIcon />
          </button>
        </div>

      {showSettings ? (
          <div className="settings-panel">
            <div className="settings-header">
              <button className="settings-back-btn" onClick={() => onCloseSettings()}>
                <ArrowBackIcon />
              </button>
              <h3 className="settings-title">⚙️ API设置</h3>
            </div>
            <div className="settings-form">
              <BackendAuthPanel
                user={backendUser}
                onLogin={onBackendLogin}
                onRegister={onBackendRegister}
                onLogout={onBackendLogout}
              />
              <label className="settings-label">
                <span>选择AI模型</span>
                <select
                  className="model-select"
                  value={selectedModel}
                  onChange={(e) => onModelChange(e.target.value)}
                >
                  {MODEL_GROUPS.map(group => (
                    <optgroup key={group.label} label={group.label}>
                      {group.models.map(model => (
                        <option key={model.id} value={model.id}>{model.label}</option>
                      ))}
                    </optgroup>
                  ))}
                </select>
              </label>
              {selectedModel === 'custom-openai' && (
                <>
                  <label className="settings-label">
                    <span>API Base URL</span>
                    <input
                      type="url"
                      className="api-key-input"
                      placeholder="例如：https://openrouter.ai/api/v1"
                      value={customApiBaseUrl}
                      onChange={(e) => onCustomApiBaseUrlChange(e.target.value)}
                    />
                  </label>
                  <label className="settings-label">
                    <span>模型名称</span>
                    <input
                      type="text"
                      className="api-key-input"
                      placeholder="例如：openai/gpt-5.1 或 deepseek-ai/DeepSeek-V3"
                      value={customApiModel}
                      onChange={(e) => onCustomApiModelChange(e.target.value)}
                    />
                  </label>
                </>
              )}
              <div className="settings-section">
                <div className="settings-label">
                  <span>服务入口</span>
                  <p className="settings-hint api-address-guide">
                    当前 API 入口为 <code>{apiBaseUrl}</code>。可在构建时配置 <code>VITE_API_BASE_URL=https://你的域名/api</code>，或退出账号后手动设置可信的 HTTPS 后端地址。
                  </p>
                </div>
                <div className="settings-inline-actions">
                  <button className="save-api-btn secondary" type="button" onClick={runHealthCheck}>健康检查</button>
                </div>
                {healthStatus && <p className="settings-hint">{healthStatus}</p>}
              </div>
              <div className="settings-section mbti-settings-section">
                <label className="settings-label">
                  <span>🎯 MBTI人格类型</span>
                  {mbtiType ? (
                    <div className="mbti-display">
                      <span className="mbti-badge">{mbtiType}</span>
                      <button className="mbti-change-btn" onClick={onOpenMbti}>重新测试</button>
                    </div>
                  ) : (
                    <button className="mbti-test-btn" onClick={onOpenMbti}>
                      开始MBTI测试 → 获取个性化资源推荐
                    </button>
                  )}
                </label>
                {mbtiType && <p className="settings-hint">系统将根据你的{mbtiType}人格推荐最合适的学习资源</p>}
              </div>
              <label className="settings-label">
                <span>API Key</span>
                <input
                  type="password"
                  className="api-key-input"
                  placeholder="输入你的API Key..."
                  value={apiKey}
                  onChange={(e) => onApiKeyChange(e.target.value)}
                />
              </label>
              <button className="save-api-btn secondary" type="button" onClick={onSaveBackendAiKey} disabled={!backendUser}>
                保存 API Key 到后端加密库
              </button>
              <p className="settings-hint">API Key 会加密保存在本机数据库中，不会写入浏览器 localStorage。</p>
              {selectedModel === 'deepseek-v4-pro' && (
                <p className="settings-hint">DeepSeek V4 Pro 适合最终验收和复杂主题；日常试跑建议先用 Flash，避免重复消耗额度。</p>
              )}
              <div className="api-hints">
                <p className="hints-title">💡 使用提示</p>
                {modelHintLines.length > 0 && (
                  <ul className="hints-list">
                    {modelHintLines.map(line => <li key={line}>• {line}</li>)}
                  </ul>
                )}
              </div>
              <div className="settings-section">
                <label className="settings-label">
                  <span>📊 每日学习目标（知识点数）</span>
                  <div className="daily-goal-setting">
                    <button className="goal-btn" onClick={() => onDailyGoalChange(Math.max(1, dailyGoal - 1))}>−</button>
                    <span className="goal-value">{dailyGoal}</span>
                    <button className="goal-btn" onClick={() => onDailyGoalChange(Math.min(10, dailyGoal + 1))}>+</button>
                  </div>
                </label>
                <p className="settings-hint">今日已完成：{dailyProgress.displayedCompleted}/{dailyProgress.goal}</p>
                <button type="button" className="stats-open-btn" onClick={onOpenLearningStats}>查看学习统计</button>
              </div>
              <button className="save-api-btn" onClick={() => {
                showToast('设置已保存！');
              }}>
                💾 保存设置
              </button>
            </div>
          </div>
      ) : (
          <>
            <div className="conversations-header">
              <span>历史对话</span>
              <div className="header-actions">
                <button className="crawler-btn" onClick={onOpenCrawler} title="资源搜索">
                  <CrawlerIcon />
                </button>
                <button className="settings-btn" onClick={() => onSelectConversation('settings')}>
                  <SettingsIcon />
                </button>
              </div>
            </div>
            <ul className="conversation-list">
              {conversations.length === 0 ? (
                <li className="no-conversations">暂无对话记录</li>
              ) : (
                conversations.map(conv => (
                  <li
                    key={conv.id}
                    className={'conversation-item ' + (currentConversationId === conv.id ? 'active' : '')}
                    onClick={() => onSelectConversation(conv.id)}
                  >
                    <div className="conversation-info">
                      <span className="conversation-title">{conv.topic || '新对话'}</span>
                      {conv.knowledgePath && (
                        <div className="conversation-meta">
                          <span className="meta-tag">
                            <BookOpenIcon />
                            {conv.knowledgePath.nodes.filter(n => n.status === 'completed').length}/{conv.knowledgePath.nodes.length}
                          </span>
                        </div>
                      )}
                      <span className="conversation-date">
                        {new Date(conv.createdAt).toLocaleDateString()}
                      </span>
                    </div>
                    <button
                      className="delete-btn"
                      onClick={(e) => {
                        e.stopPropagation();
                        onDeleteConversation(conv.id);
                      }}
                    >
                      <TrashIcon />
                    </button>
                  </li>
                ))
              )}
            </ul>
          </>
      )}
    </>
  )

  if (desktop) {
    return (
      <aside className="sidebar sidebar-desktop" aria-label="导航">
        {sidebarContent}
      </aside>
    )
  }

  return (
    <>
      <div className={'sidebar-overlay ' + (isOpen ? 'active' : '')} onClick={onClose}></div>
      <aside className={'sidebar ' + (isOpen ? 'open' : '')}>
        {sidebarContent}
      </aside>
    </>
  )
}
