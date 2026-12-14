import { useEffect, useReducer } from 'react'
import { getAccessToken } from '../services/apiClient'
import {
  createVideoSummaryState,
  formatDuration,
  getVideoSummaryMeta,
  requestVideoSummary,
  videoSummaryReducer
} from '../services/resourceService'

/**
 * 视频总结卡：仅基于可验证字幕/文本稿渲染摘要与时间戳。
 * 字幕已验证但尚无摘要时，请求后端生成摘要；带加载态与失败降级，
 * 失败仅提示错误，不伪造摘要、不阻塞资源展示。
 */
export default function VideoSummaryCard({ resource, aiOptions }) {
  if (resource?.type !== 'video') return null
  return <VideoSummary key={resource.url || resource.id || resource.ticket} resource={resource} aiOptions={aiOptions} />
}

function VideoSummary({ resource, aiOptions }) {
  const [summaryState, dispatch] = useReducer(videoSummaryReducer, resource, createVideoSummaryState)
  const meta = getVideoSummaryMeta(resource)

  useEffect(() => {
    const canRequest = meta.canSummarize
      && Boolean(resource.id || resource.ticket)
      && !summaryState.summary
      && Boolean(getAccessToken())
    if (!canRequest) return undefined
    let cancelled = false
    dispatch({ type: 'request' })
    requestVideoSummary(resource, aiOptions)
      .then((summary) => {
        if (!cancelled) dispatch({ type: 'success', summary })
      })
      .catch((error) => {
        if (!cancelled) dispatch({ type: 'failure', error: error?.message })
      })
    return () => {
      cancelled = true
    }
  }, [
    resource.id,
    resource.ticket,
    resource.url,
    meta.canSummarize,
    summaryState.summary,
    aiOptions?.provider,
    aiOptions?.model,
    aiOptions?.customApiBaseUrl,
    aiOptions?.customApiModel
  ])

  const keyPoints = Array.isArray(summaryState.keyPoints) ? summaryState.keyPoints : []
  const terms = Array.isArray(summaryState.terms) ? summaryState.terms : []
  const timestamps = Array.isArray(summaryState.timestamps) ? summaryState.timestamps : []

  return (
    <div className="video-summary-card">
      <div className="video-summary-head">
        <div>
          <span className="video-summary-kicker">视频总结</span>
          <h4 className="video-summary-title">{resource.title}</h4>
        </div>
        <span className={'video-summary-status ' + (meta.canSummarize ? 'ok' : 'warn')}>{meta.label}</span>
      </div>
      {meta.canSummarize ? (
        <>
          {!resource.id && !resource.ticket && !summaryState.summary && (
            <p className="video-summary-note">请重新搜索该视频以获取摘要。</p>
          )}
          {summaryState.status === 'loading' && (
            <p className="video-summary-loading">正在基于已校验字幕生成摘要…</p>
          )}
          {summaryState.status === 'failed' && (
            <div className="video-summary-error">
              <p>{summaryState.error || '摘要生成失败，请稍后重试。'}</p>
            </div>
          )}
          {summaryState.status === 'ready' && (
            <>
              {summaryState.summary && <p className="video-summary-text">{summaryState.summary}</p>}
              {keyPoints.length > 0 && (
                <ul className="video-summary-points">
                  {keyPoints.map((point, index) => (
                    <li key={index}>{point}</li>
                  ))}
                </ul>
              )}
              {(timestamps.length > 0 || terms.length > 0) && (
                <div className="video-summary-meta">
                  {timestamps.length > 0 && (
                    <div className="video-summary-timestamps">
                      <strong>时间戳</strong>
                      <ul>
                        {timestamps.slice(0, 6).map((item, index) => (
                          <li key={index}>
                            {item.time && <span className="video-summary-time">{item.time}</span>}
                            <span>{item.text || item}</span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                  {terms.length > 0 && (
                    <div className="video-summary-terms">
                      <strong>术语</strong>
                      <div className="video-summary-term-list">
                        {terms.slice(0, 8).map((term, index) => <span key={index}>{term}</span>)}
                      </div>
                    </div>
                  )}
                </div>
              )}
              {summaryState.sanitized && (
                <p className="video-summary-note">字幕包含可疑指令，已隔离后生成摘要。</p>
              )}
            </>
          )}
          {resource.durationSeconds ? (
            <p className="video-summary-foot">预计时长 {formatDuration(resource.durationSeconds)}</p>
          ) : null}
          {meta.reason && <p className="video-summary-note">{meta.reason}</p>}
        </>
      ) : (
        <div className="video-summary-unavailable">
          <span className="video-summary-warn-icon" aria-hidden="true">⚠</span>
          <p>{meta.reason || '该视频没有可验证字幕或转录，不能生成内容总结。'}</p>
        </div>
      )}
    </div>
  )
}
