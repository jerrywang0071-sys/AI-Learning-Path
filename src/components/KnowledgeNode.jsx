import { useState } from 'react'
import { CheckIcon, LockIcon, ArrowDownIcon } from './icons'
import { formatDuration, searchBackendResources, searchVerifiedVideos, sortResourcesTextFirst } from '../services/resourceService'
import NodeCoach from './NodeCoach'
import { LEVEL_NAMES } from '../utils/learningPlan'
import { sanitizeResourceUrl } from '../utils/resource'
import VideoSummaryCard from './VideoSummaryCard'

const getResourceTypeMeta = (type) => {
  switch (type) {
    case 'video':
      return { icon: '🎬', label: '视频', color: 'var(--primary)' };
    case 'course':
      return { icon: '🎓', label: '课程', color: 'var(--primary-dark)' };
    default:
      return { icon: '📄', label: '文章', color: 'var(--secondary)' };
  }
}

const isSafeResourceUrl = (url) => {
  if (!url || url === '#') return false;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:';
  } catch (e) {
    return false;
  }
};

export default function KnowledgeNode({ node, pathId, pathTopic, onComplete, onViewResource, onReplaceResource, shakingNodeId, onOpenCrawlerWithQuery, mbtiType, onBeforeOpenExternal, aiOptions, scopeProfile, onStudyChange, onPassed }) {
  const isShaking = shakingNodeId === node.id;
  const resources = node.resources || [];
  const subject = node.task || pathTopic?.length > 32 ? scopeProfile?.domain : pathTopic;
  const resourceQuery = [...new Set([subject, node.title].filter(Boolean))].join(' ');
  const hasResources = resources.length > 0;
  const hasViewedResources = (node.viewedResources || []).length > 0;
  const displayResources = sortResourcesTextFirst(resources);
  const isEnriching = node.resourceStatus === 'enriching';
  const [resourceChoices, setResourceChoices] = useState([]);
  const [resourceChoiceStatus, setResourceChoiceStatus] = useState('');
  const [resourceChoiceLoading, setResourceChoiceLoading] = useState(false);

  const getStatusClass = () => {
    switch (node.status) {
      case 'completed': return 'completed';
      case 'unlocked': return 'unlocked';
      case 'locked': return 'locked';
      default: return '';
    }
  }

  const handleNodeClick = (e) => {
    if (e.target.closest('a') || e.target.closest('.resource-card') || e.target.closest('.resource-card-small') || e.target.closest('.resource-choice-panel') || e.target.closest('.node-action-btn')) {
      return;
    }
    if (node.status === 'locked') {
      onComplete(node.id, true);
    }
  }

  const handleCompleteClick = () => {
    if (node.status === 'unlocked') {
      onComplete(node.id, false);
    }
  }

  const handleResourceClick = (e, resource, index) => {
    e.stopPropagation();
    onViewResource(node.id, index);
    const safeUrl = sanitizeResourceUrl(resource.url);
    if (isSafeResourceUrl(safeUrl)) {
      onBeforeOpenExternal?.(node, resource, index);
      window.open(safeUrl, '_blank', 'noopener,noreferrer');
      return;
    }
    if (onOpenCrawlerWithQuery) {
      onOpenCrawlerWithQuery(resourceQuery);
    }
  }

  const handleMarkViewed = (event) => {
    event.stopPropagation();
    if ((node.resources || []).length > 0) {
      onViewResource(node.id, 0);
    }
  }

  const handleLoadResourceChoices = async (event) => {
    event.stopPropagation();
    setResourceChoiceLoading(true);
    setResourceChoiceStatus('');
    try {
      const currentUrls = new Set((node.resources || []).map(resource => resource.url).filter(Boolean));
      const results = await Promise.allSettled([
        searchBackendResources(resourceQuery, mbtiType),
        searchVerifiedVideos(resourceQuery, mbtiType, 6)
      ]);
      if (results.every(result => result.status === 'rejected')) throw results[0].reason;
      const choices = sortResourcesTextFirst(results.flatMap(result => result.value || []))
        .filter(resource => {
          if (!isSafeResourceUrl(resource.url) || currentUrls.has(resource.url)) return false;
          currentUrls.add(resource.url);
          return true;
        }).slice(0, 8);
      setResourceChoices(choices);
      setResourceChoiceStatus(choices.length ? '选择一项作为当前资料。' : '暂未找到其他资料，可以尝试不同关键词或使用节点讲解。');
    } catch (error) {
      setResourceChoiceStatus(error.message || '资源搜索暂不可用，请稍后重试。');
    } finally {
      setResourceChoiceLoading(false);
    }
  }

  const handleReplaceResource = (event, resource) => {
    event.stopPropagation();
    onReplaceResource?.(node.id, resource);
    setResourceChoices([]);
    setResourceChoiceStatus('已更新资料。');
  }

  return (
    <div
      className={'knowledge-node ' + getStatusClass() + ' ' + (isShaking ? 'shake' : '')}
      onClick={handleNodeClick}
      data-node-id={node.id}
    >
      <div className="node-connector">
        <div className="connector-line"></div>
        <div className="connector-dot">
          {node.status === 'completed' && <CheckIcon />}
          {node.status === 'locked' && <LockIcon shaking={isShaking} />}
          {node.status === 'unlocked' && <ArrowDownIcon />}
        </div>
      </div>
      <div className="node-card">
        <div className="node-header">
          <span className="node-index">#{node.order}{node.task && `　L${node.task.level} ${LEVEL_NAMES[node.task.level]}`}</span>
          <span className="node-status-badge">
            {node.status === 'completed' && '已完成'}
            {node.status === 'unlocked' && '进行中'}
            {node.status === 'locked' && '未解锁'}
          </span>
        </div>
        <h3 className="node-title">{node.title}</h3>
        <p className="node-desc">{node.description}</p>

        {node.status === 'unlocked' && (
          <div className="node-resources">
            {hasResources ? (
              <>
                <h4 className="resources-title">📚 学习资源（{resources.length}个）</h4>
                <div className="resource-list-small">
                  {displayResources.map((resource, displayIndex) => {
                    const originalIndex = resources.indexOf(resource);
                    const typeMeta = getResourceTypeMeta(resource.type);
                    const isViewed = node.viewedResources && node.viewedResources.includes(originalIndex);
                    return (
                      <div key={displayIndex} className="resource-card-wrap">
                        <button
                          className={'resource-card-small ' + (isViewed ? 'viewed' : '')}
                          onClick={(e) => handleResourceClick(e, resource, originalIndex)}
                        >
                          <span className="resource-type-icon" title={typeMeta.label}>{typeMeta.icon}</span>
                          <div className="resource-info-small">
                            <div className="resource-name-row">
                              <span className="resource-name-small">{resource.title}</span>
                              <span className="resource-type-tag" style={{background: typeMeta.color}}>{typeMeta.label}</span>
                              {resource._isSearch && <span className="resource-search-tag" title="搜索辅助链接">🔍</span>}
                              {!resource._isSearch && <span className="resource-real-tag" title="免费主流平台资源">▶</span>}
                            </div>
                            <span className="resource-desc-small">{resource.description}</span>
                            <span className="resource-meta-row">
                              {(resource.platform || resource.source?.provider) && (
                                <span className="resource-meta-source">{resource.platform || resource.source.provider}</span>
                              )}
                              {formatDuration(resource.durationSeconds) && (
                                <span className="resource-meta-duration">{formatDuration(resource.durationSeconds)}</span>
                              )}
                              {resource.source?.sourceType === 'curated-reference' ? (
                                <span className="resource-meta-source">精选参考</span>
                              ) : resource.verified || resource.source?.contentTrusted ? (
                                <span className="resource-meta-verified">已验证</span>
                              ) : (
                                <span className="resource-meta-unverified">未验证</span>
                              )}
                            </span>
                            {resource._isSearch && <span className="resource-search-hint">点击搜索相关资源</span>}
                            {resource.mbtiScore && <span className="resource-mbti-tag" title="MBTI匹配度">{resource.mbtiScore}</span>}
                          </div>
                          {isViewed && (
                            <span className="viewed-badge">✓</span>
                          )}
                          <span className="external-link-icon">↗</span>
                        </button>
                        {resource.type === 'video' && <VideoSummaryCard resource={resource} aiOptions={aiOptions} />}
                      </div>
                    );
                  })}
                </div>
              </>
            ) : isEnriching ? (
              <p className="resource-choice-status enriching">
                ⏳ 资源补全中，生成完成后会自动出现在这里。
              </p>
            ) : (
              <p className="resource-choice-status">
                {node.resourceWarning && !/请在资源库中补全/.test(node.resourceWarning)
                  ? node.resourceWarning : '暂未匹配到合适的外部资料。可以先学习本节讲解，或补习前置知识。'}
              </p>
            )}
          </div>
        )}

        <NodeCoach node={node} pathId={pathId} pathTopic={pathTopic} scopeProfile={scopeProfile}
          onPassed={onPassed} onStudyChange={onStudyChange} aiOptions={aiOptions} />
        {node.status === 'unlocked' && (
          <>
            <div className="resource-choice-panel">
              <div className="resource-choice-header">
                <span>{hasResources ? '查找其他资料' : '查找文档、课程或视频'}</span>
                <div className="resource-choice-actions">
                  <button type="button" onClick={handleLoadResourceChoices} disabled={resourceChoiceLoading}>
                    {resourceChoiceLoading ? '搜索中' : hasResources ? '换一批' : '搜索资料'}
                  </button>
                  {onOpenCrawlerWithQuery && (
                    <button type="button" onClick={(event) => {
                      event.stopPropagation();
                      onOpenCrawlerWithQuery(resourceQuery);
                    }}>
                      资源库
                    </button>
                  )}
                  {(node.resources || []).length > 0 && (
                    <button type="button" onClick={handleMarkViewed}>
                      标记已查看
                    </button>
                  )}
                </div>
              </div>
              {resourceChoiceStatus && <p className="resource-choice-status">{resourceChoiceStatus}</p>}
              {resourceChoices.length > 0 && (
                <div className="resource-choice-list">
                  {resourceChoices.map((resource) => (
                    <button
                      key={resource.url || resource.title}
                      type="button"
                      className="resource-choice-item"
                      onClick={(event) => handleReplaceResource(event, resource)}
                    >
                      <span>{resource.title}</span>
                      <small>{resource.platform || resource.source?.provider} · {getResourceTypeMeta(resource.type).label}
                        {resource.source?.sourceType === 'curated-reference' ? ' · 精选参考' : ''}</small>
                    </button>
                  ))}
                </div>
              )}
            </div>
            <button
              className={'node-action-btn ' + (node.task || !hasViewedResources ? 'node-practice' : '')}
              onClick={handleCompleteClick}
            >
              {node.task ? '做选择题练习（不计入验收）' : hasViewedResources || node.study?.lesson ? '开始节点测验' : '我已掌握，直接测验'}
            </button>
          </>
        )}
        {node.status === 'completed' && (
          <div className="node-progress">
            <div className="progress-bar">
              <div className="progress-fill" style={{width: '100%'}}></div>
            </div>
            <span className="progress-text">100%</span>
          </div>
        )}
      </div>
    </div>
  )
}
