import { useState, useEffect, useRef } from 'react'
import { ResourceSearchIcon, CrawlerIcon } from './icons'
import { hasBackendSession } from '../services/aiService'
import { loadPersonalResources, refreshBackendResources, savePersonalResource, searchBackendResources, searchVerifiedVideos, sendResourceFeedback } from '../services/resourceService'
import { getMbtiMatchLabel, getMbtiMatchScore, getPlatformByUrl, normalizeResourceType, sanitizeResourceUrl } from '../utils/resource'

const SEARCH_URL_PATTERNS = [
  /\/search/i,
  /search_/i,
  /results\?search_query=/i,
  /keyword=/i,
  /query=/i,
  /\/s\?/i
]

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

const isSearchUrl = (url) => SEARCH_URL_PATTERNS.some(pattern => pattern.test(url || ''))

const formatResourceScore = (value) => {
  const score = Number(value);
  return Number.isFinite(score) && score > 0 ? Math.round(score) : null;
};

const formatViewCount = (value) => {
  const count = Number(value);
  if (!Number.isFinite(count) || count <= 0) return null;
  if (count >= 10000) return (count / 10000).toFixed(count >= 100000 ? 0 : 1) + '万播放';
  return Math.round(count) + '播放';
};

const formatDuration = (seconds) => {
  const total = Number(seconds);
  if (!Number.isFinite(total) || total <= 0) return null;
  const minutes = Math.floor(total / 60);
  const remainSeconds = Math.round(total % 60).toString().padStart(2, '0');
  return minutes + ':' + remainSeconds;
};

const isSafeResourceUrl = (url) => {
  if (!url || url === '#') return false;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:';
  } catch (e) {
    return false;
  }
};

const getResourceIdentity = (resource) => {
  if (!resource) return '';
  if (resource.resourceKey) return resource.resourceKey;
  if (resource.id) return 'backend:' + resource.id;
  if (resource.url) return 'url:' + resource.url;
  return 'title:' + (resource.title || '');
};

const getFeedbackKey = (resource, action) => getResourceIdentity(resource) + ':' + action;

const updateResourceInSections = (sections, identity, updater) => (
  sections.map(section => ({
    ...section,
    resources: section.resources.map(resource => (
      getResourceIdentity(resource) === identity ? updater(resource) : resource
    ))
  }))
);

const normalizeBackendResource = (resource, mbtiType) => {
  const type = normalizeResourceType(resource.type);
  const meta = getResourceTypeMeta(type);
  const normalized = {
    id: resource.id,
    ticket: resource.ticket,
    resourceKey: resource.resourceKey,
    source: resource.source,
    type,
    typeLabel: meta.label,
    title: resource.title,
    description: resource.description || '后端推荐库资源',
    url: resource.url,
    platform: resource.platform || getPlatformByUrl(resource.url)?.name || '后端资源库',
    tags: resource.tags,
    qualityScore: resource.qualityScore || 0,
    recommendationScore: resource.recommendationScore || resource.qualityScore || 0,
    recommendationReason: resource.recommendationReason || '',
    clickCount: resource.clickCount || 0,
    favoriteCount: resource.favoriteCount || 0,
    completeCount: resource.completeCount || 0,
    verified: Boolean(resource.verified),
    curated: resource.source?.sourceType === 'curated-reference',
    directVideo: Boolean(resource.directVideo),
    verificationNote: resource.verificationNote || '',
    viewCount: resource.viewCount || 0,
    durationSeconds: resource.durationSeconds || 0,
    mbtiMatchScore: resource.mbtiMatchScore || 0,
    isVerifiedVideo: type === 'video' && Boolean(resource.verified) && Boolean(resource.directVideo),
    isSearchEntry: isSearchUrl(resource.url),
    icon: meta.icon,
    rating: resource.recommendationScore || resource.qualityScore || undefined,
    isBackend: Boolean(resource.id)
  };
  return {
    ...normalized,
    mbtiMatchScore: normalized.mbtiMatchScore || getMbtiMatchScore(normalized, mbtiType),
    mbtiScore: getMbtiMatchLabel(normalized, mbtiType)
  };
};

const resourceSortScore = (resource) => (
  (resource.isVerifiedVideo ? 20 : 0) + (resource.recommendationScore || 0)
);

const buildResourceSections = (backendResources) => {
  const verifiedVideos = backendResources.filter(resource => resource.isVerifiedVideo);
  const backendOnly = backendResources.filter(resource => !resource.isVerifiedVideo);
  const sections = [];

  if (verifiedVideos.length > 0) {
    sections.push({
      id: 'verified-video',
      icon: '✅',
      title: '已验证视频',
      description: '后端已解析为直达视频页，优先展示可直接观看的资源。',
      resources: verifiedVideos
    });
  }
  if (backendOnly.length > 0) {
    sections.push({
      id: 'backend',
      icon: '🧠',
      title: '参考资料',
      description: '包括专业文档、课程和资源库推荐。精选参考未实时检查可访问性。',
      resources: backendOnly
    });
  }
  return sections;
};

export default function CrawlerPanel({ backendUser, ...props }) {
  return <ResourceBrowser key={backendUser?.id ?? 'guest'} backendUser={backendUser} {...props} />;
}

function ResourceBrowser({ isOpen, onClose, onSelectResource, initialQuery = '', mbtiType = null, backendUser }) {
  const signedIn = Boolean(backendUser && hasBackendSession());
  const admin = signedIn && backendUser.role === 'ADMIN';
  const [searchQuery, setSearchQuery] = useState(initialQuery);
  const [searchResults, setSearchResults] = useState([]);
  const searchId = useRef(0);
  const [personal, setPersonal] = useState(false);
  const [favorites, setFavorites] = useState([]);
  const [loadingFavorites, setLoadingFavorites] = useState(false);
  const [favoritesError, setFavoritesError] = useState('');
  const [favoriteCategory, setFavoriteCategory] = useState('all');
  const [isSearching, setIsSearching] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [feedbackPending, setFeedbackPending] = useState({});
  const [selectedCategory, setSelectedCategory] = useState('all');
  const [hasAutoSearched, setHasAutoSearched] = useState(false);
  const [hasSearched, setHasSearched] = useState(false);
  const [backendStatus, setBackendStatus] = useState('');

  const categories = [
    { id: 'all', name: '全部', icon: '📋' },
    { id: 'video', name: '视频', icon: '🎬' },
    { id: 'course', name: '课程', icon: '🎓' },
    { id: 'article', name: '文章', icon: '📄' }
  ];

  useEffect(() => {
    if (isOpen && initialQuery && !hasAutoSearched) {
      setSearchQuery(initialQuery);
      setHasAutoSearched(true);
      searchResources(initialQuery);
    }
    if (!isOpen) {
      setHasAutoSearched(false);
      setPersonal(false);
      setFavoriteCategory('all');
    }
  }, [isOpen, initialQuery, hasAutoSearched]);

  useEffect(() => {
    if (!isOpen || !signedIn) return;
    let active = true;
    setLoadingFavorites(true);
    setFavoritesError('');
    loadPersonalResources()
      .then(items => {
        if (active) setFavorites(items);
      })
      .catch(error => {
        if (active) setFavoritesError(error.message || '暂时无法加载收藏，请重新打开资源库。');
      })
      .finally(() => {
        if (active) setLoadingFavorites(false);
      });
    return () => { active = false; };
  }, [isOpen, signedIn]);

  const searchResources = async (query, categoryOverride) => {
    if (!query.trim()) return;

    const id = ++searchId.current;
    setIsSearching(true);
    setSearchResults([]);
    setBackendStatus('');
    setHasSearched(true);

    const cat = categoryOverride || selectedCategory;
    const requests = [searchBackendResources(query, mbtiType)];
    if (cat === 'all' || cat === 'video') {
      requests.push(searchVerifiedVideos(query, mbtiType, 5));
    }
    const results = await Promise.allSettled(requests);
    if (id !== searchId.current) return;
    const failure = results.find(result => result.status === 'rejected');
    const sourceError = failure && (failure.reason?.message || '资源搜索暂不可用');
    const deduped = new Map();
    results.flatMap(result => result.value || [])
      .map(resource => normalizeBackendResource(resource, mbtiType))
      .filter(resource => cat === 'all' || resource.type === cat)
      .forEach(resource => {
        const key = resource.resourceKey || resource.url || resource.title;
        const previous = deduped.get(key);
        if (!previous || (resource.id && !previous.id)
            || (Boolean(resource.id) === Boolean(previous.id) && resource.recommendationScore > previous.recommendationScore)) {
          deduped.set(key, resource);
        }
      });
    const normalizedBackend = Array.from(deduped.values())
      .sort((a, b) => {
        if (mbtiType) {
          const mbtiDiff = (b.mbtiMatchScore || 0) - (a.mbtiMatchScore || 0);
          if (mbtiDiff !== 0) return mbtiDiff;
        }
        return resourceSortScore(b) - resourceSortScore(a);
      });
    setSearchResults(buildResourceSections(normalizedBackend));
    if (normalizedBackend.length > 0) {
      setBackendStatus(sourceError ? '已展示部分资源（' + sourceError + '）。' : '已按主题整理相关资料。');
    } else {
      setBackendStatus(sourceError || '未找到通过校验的相关资源，请尝试更具体的关键词。');
    }
    setIsSearching(false);
  };

  const handleRefreshBackendResources = async () => {
    const topic = searchQuery.trim();
    if (!admin || !topic || isRefreshing) return;
    setIsRefreshing(true);
    setBackendStatus('正在提交公共库联网收录任务…');
    try {
      await refreshBackendResources(topic);
      setBackendStatus('已提交公共库收录任务。通过校验的视频将对所有用户可见。');
    } catch (error) {
      setBackendStatus(error.message || '公共库收录任务提交失败。');
    } finally {
      setIsRefreshing(false);
    }
  };

  const handleSearch = (e) => {
    e.preventDefault();
    searchResources(searchQuery);
  };

  const handleCategoryChange = (categoryId) => {
    if (personal) {
      setFavoriteCategory(categoryId);
      return;
    }
    setSelectedCategory(categoryId);
    if (searchQuery.trim()) {
      searchResources(searchQuery, categoryId);
    }
  };

  const handleResourceClick = (resource) => {
    const safeUrl = sanitizeResourceUrl(resource.url);
    if (!isSafeResourceUrl(safeUrl)) {
      setBackendStatus('这个条目没有可打开的安全链接。');
      return;
    }
    if (onSelectResource) {
      onSelectResource(resource);
    }
    if (resource.id && signedIn) {
      const identity = getResourceIdentity(resource);
      sendResourceFeedback(resource.id, 'click').then(clickCount => {
        setSearchResults(prev => updateResourceInSections(prev, identity, item => ({
          ...item,
          clickCount
        })));
      }).catch(() => setBackendStatus('已打开资源，访问反馈未保存。'));
    }
    window.open(safeUrl, '_blank', 'noopener,noreferrer');
  };

  const handleFeedback = async (event, resource, action) => {
    event.stopPropagation();
    if (!signedIn || (action === 'complete' && !resource.id)) return;
    const identity = getResourceIdentity(resource);
    const countKey = action === 'complete' ? 'completeCount' : 'favoriteCount';
    const pendingKey = getFeedbackKey(resource, action);
    if (feedbackPending[pendingKey]) return;

    setFeedbackPending(prev => ({ ...prev, [pendingKey]: true }));
    let saved = false;
    try {
      if (action === 'favorite') {
        const item = await savePersonalResource(resource.ticket);
        saved = true;
        setFavorites(prev => [item, ...prev.filter(entry => getResourceIdentity(entry) !== getResourceIdentity(item))]);
        setBackendStatus('已加入我的收藏。');
        if (!resource.id) return;
      }
      // Public feedback is separate from the private bookmark. Only public rows have an ID.
      const count = await sendResourceFeedback(resource.id, action);
      setSearchResults(prev => updateResourceInSections(prev, identity, item => ({
        ...item,
        [countKey]: count
      })));
      if (action === 'complete') setBackendStatus('已记录完成反馈，不计入学习进度。');
    } catch (error) {
      setBackendStatus(saved ? '已加入我的收藏，公共收藏统计暂未更新。' : (error.message || '保存失败，请稍后重试。'));
    } finally {
      setFeedbackPending(prev => {
        const next = { ...prev };
        delete next[pendingKey];
        return next;
      });
    }
  };

  if (!isOpen) return null;

  const favoriteKeys = new Set(favorites.map(getResourceIdentity));
  const sections = personal
    ? buildResourceSections(favorites.map(item => normalizeBackendResource(item, mbtiType))
        .filter(item => favoriteCategory === 'all' || item.type === favoriteCategory))
    : searchResults;
  const loading = personal ? loadingFavorites : isSearching;
  const status = personal ? favoritesError : backendStatus;

  return (
    <>
      <div className="crawler-overlay active" onClick={onClose}></div>
      <div className="crawler-panel open" role="dialog" aria-label="学习资源">
        <div className="crawler-header">
          <h2>📚 学习资源</h2>
          <button className="close-btn" aria-label="关闭资源库" onClick={onClose}>×</button>
        </div>

        {signedIn && (
          <div className="resource-views" role="group" aria-label="资源视图">
            <button type="button" aria-pressed={!personal} onClick={() => setPersonal(false)}>搜索资源</button>
            <button type="button" aria-pressed={personal} onClick={() => setPersonal(true)}>我的收藏</button>
          </div>
        )}
        {!personal && <form className="crawler-search-form" onSubmit={handleSearch}>
          <input
            type="text"
            className="crawler-search-input"
            aria-label="搜索学习资源"
            placeholder="输入关键词搜索学习资源..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
          />
          <button type="submit" className="crawler-search-btn" disabled={isSearching || !searchQuery.trim()}>
            <ResourceSearchIcon />
            <span>{isSearching ? '搜索中...' : '搜索'}</span>
          </button>
        </form>}

        {!personal && <div className="resource-engine-bar">
          <span className={signedIn ? 'engine-chip online' : 'engine-chip'}>
            {signedIn ? '公共库与联网搜索' : '仅搜索已有资料'}
          </span>
          {admin && <button
            type="button"
            className="refresh-resource-btn"
            onClick={handleRefreshBackendResources}
            disabled={isRefreshing || isSearching || !searchQuery.trim()}
            title="按关键词联网检索视频，将通过校验的结果加入公共资源库"
          >
            {isRefreshing ? '正在提交…' : '联网收录到公共库'}
          </button>}
        </div>}
        {status && <p className="resource-engine-status" role="status">{status}</p>}

        <div className="crawler-categories">
          {categories.map(cat => (
            <button
              key={cat.id}
              className={'category-btn ' + ((personal ? favoriteCategory : selectedCategory) === cat.id ? 'active' : '')}
              aria-pressed={(personal ? favoriteCategory : selectedCategory) === cat.id}
              onClick={() => handleCategoryChange(cat.id)}
            >
              <span>{cat.icon}</span>
              <span>{cat.name}</span>
            </button>
          ))}
        </div>

        <div className="crawler-results" key={personal ? 'personal' : 'search'}>
          {!sections.length && !loading && !personal && (
            <div className="crawler-empty">
              <CrawlerIcon />
              <p>{hasSearched ? '暂未找到合适的资料' : '输入关键词搜索学习资料'}</p>
              <p className="crawler-hint">{hasSearched ? '请尝试更具体的关键词。' : signedIn ? '点击收藏，稍后即可在「我的收藏」中查看。' : '登录后可联网搜索并保存收藏。'}</p>
            </div>
          )}

          {!sections.length && !loading && personal && !favoritesError && (
            <div className="crawler-empty">
              <CrawlerIcon />
              <p>{favorites.length ? '这个分类还没有收藏' : '还没有收藏的资料'}</p>
              <p className="crawler-hint">{favorites.length ? '切换到「全部」查看收藏。' : '在搜索结果中点击「收藏」即可保存资料。'}</p>
            </div>
          )}

          {loading && (
            <div className="crawler-loading">
              <div className="loading-spinner"></div>
              <p>{personal ? '正在读取收藏…' : '正在搜索…'}</p>
            </div>
          )}

          {!loading && sections.length > 0 && (
            <div className="results-list">
              {sections.map(section => (
                <section className={'result-section result-section-' + section.id} key={section.id}>
                  <div className="result-section-header">
                    <span className="result-section-icon">{section.icon}</span>
                    <div className="result-section-copy">
                      <h3>{section.title}</h3>
                      <p>{section.description}</p>
                    </div>
                    <span className="result-section-count">{section.resources.length}</span>
                  </div>
                  <div className="result-section-list">
                    {section.resources.map((resource, index) => {
                      const recommendationScore = formatResourceScore(resource.recommendationScore || resource.rating);
                      const qualityScore = formatResourceScore(resource.qualityScore);
                      const viewLabel = formatViewCount(resource.viewCount);
                      const durationLabel = formatDuration(resource.durationSeconds);
                      const canOpen = isSafeResourceUrl(resource.url);
                      const saved = favoriteKeys.has(getResourceIdentity(resource));
                      const favoritePending = feedbackPending[getFeedbackKey(resource, 'favorite')];
                      const completePending = feedbackPending[getFeedbackKey(resource, 'complete')];

                      return (
                        <div
                          key={getResourceIdentity(resource) || section.id + '-' + index}
                          className={'result-item ' + (canOpen ? 'openable' : 'not-openable')}
                          role={canOpen ? 'button' : undefined}
                          tabIndex={canOpen ? 0 : undefined}
                          onClick={() => handleResourceClick(resource)}
                          onKeyDown={(event) => {
                            if (event.target === event.currentTarget && canOpen && (event.key === 'Enter' || event.key === ' ')) {
                              event.preventDefault();
                              handleResourceClick(resource);
                            }
                          }}
                        >
                          <div className="result-icon">{resource.icon}</div>
                          <div className="result-info">
                            <div className="resource-name-row">
                              <h4 className="result-title">{resource.title}</h4>
                              {resource.isVerifiedVideo && <span className="result-verified">已验证视频</span>}
                              {resource.curated && <span className="result-verified">精选参考</span>}
                            </div>
                            <p className="result-desc">{resource.description}</p>
                            <div className="result-meta">
                              <span className="result-type">{resource.typeLabel || getResourceTypeMeta(resource.type).label}</span>
                              <span className="result-platform">{resource.platform}</span>
                              {resource.isSearchEntry && (
                                <span className="result-search-entry">搜索入口</span>
                              )}
                              {recommendationScore && (
                                <span className="result-rating">推荐 {recommendationScore}</span>
                              )}
                              {qualityScore && (
                                <span className="result-quality">质量 {qualityScore}/5</span>
                              )}
                              {resource.mbtiScore && (
                                <span className="result-rating">{resource.mbtiScore}</span>
                              )}
                              {viewLabel && (
                                <span className="result-signal">{viewLabel}</span>
                              )}
                              {durationLabel && (
                                <span className="result-signal">{durationLabel}</span>
                              )}
                            </div>
                            {(resource.recommendationReason || resource.localReason) && (
                              <div className="resource-reason">
                                {resource.recommendationReason || resource.localReason}
                              </div>
                            )}
                            {resource.verificationNote && (
                              <div className="resource-reason verified-note">
                                {resource.verificationNote}
                              </div>
                            )}
                            {!personal && resource.isBackend && (
                              <div className="resource-signal-row">
                                <span>点击 {resource.clickCount}</span>
                                <span>收藏 {resource.favoriteCount}</span>
                                <span>完成 {resource.completeCount}</span>
                              </div>
                            )}
                            {!personal && signedIn && (
                              <div className="resource-feedback-row" onClick={(event) => event.stopPropagation()}>
                                <button
                                  type="button"
                                  onClick={(event) => handleFeedback(event, resource, 'favorite')}
                                  disabled={favoritePending || saved || loadingFavorites || !resource.ticket}
                                >
                                  {saved ? '已收藏' : favoritePending ? '收藏中…' : '收藏'}
                                </button>
                                {resource.isBackend && <button
                                  type="button"
                                  onClick={(event) => handleFeedback(event, resource, 'complete')}
                                  disabled={completePending}
                                >
                                  {completePending ? '记录中' : '完成'}
                                </button>}
                              </div>
                            )}
                          </div>
                          <div className="result-action" aria-hidden="true">
                            <span>{canOpen ? '↗' : '—'}</span>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </section>
              ))}
            </div>
          )}
        </div>
      </div>
    </>
  );
}
