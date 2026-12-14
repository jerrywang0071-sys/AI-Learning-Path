export const FREE_MAINSTREAM_PLATFORMS = [
  { name: '德州仪器 TI', domains: ['ti.com.cn', 'ti.com'], types: ['course', 'article'], note: '官方应用笔记及课程' },
  { name: 'B站', domains: ['bilibili.com'], types: ['video'], note: '公开视频播放页' },
  { name: 'YouTube', domains: ['youtube.com', 'youtu.be'], types: ['video'], note: '免费公开教程视频' },
  { name: '中国大学MOOC', domains: ['icourse163.org'], types: ['course'], note: '免费课程/可旁听课程' },
  { name: '学堂在线', domains: ['xuetangx.com'], types: ['course'], note: '免费公开课' },
  { name: '国家智慧教育公共服务平台', domains: ['smartedu.cn'], types: ['course'], note: '国家平台免费课程' },
  { name: 'freeCodeCamp', domains: ['freecodecamp.org'], types: ['course', 'article'], note: '免费编程课程和文档' },
  { name: 'MDN Web Docs', domains: ['developer.mozilla.org'], types: ['article'], note: '免费官方 Web 文档' },
  { name: 'Kaggle Learn', domains: ['kaggle.com'], types: ['course'], note: '免费数据科学微课程' },
  { name: 'Google Machine Learning Crash Course', domains: ['developers.google.com'], types: ['course', 'article'], note: '免费机器学习课程' },
  { name: '官方技术文档', domains: ['python.org', 'react.dev', 'vuejs.org', 'pytorch.org', 'tensorflow.org', 'scikit-learn.org', 'javascript.info'], types: ['article'], note: '免费官方文档和教程' },
  { name: '菜鸟教程', domains: ['runoob.com'], types: ['article'], note: '免费中文入门教程' },
  { name: '廖雪峰教程', domains: ['liaoxuefeng.com'], types: ['article'], note: '免费中文体系教程' }
]

export const normalizeResourceType = (type) => {
  const value = String(type || '').toLowerCase()
  if (value === 'video' || value === '视频') return 'video'
  if (value === 'course' || value === '课程' || value === 'mooc') return 'course'
  if (value === 'article' || value === '文章' || value === 'doc' || value === 'docs' || value === '文档') return 'article'
  return 'article'
}

export const getHostname = (url) => {
  try {
    return new URL(url).hostname.replace(/^www\./, '')
  } catch {
    return ''
  }
}

export const getPlatformByUrl = (url) => {
  const hostname = getHostname(url)
  return FREE_MAINSTREAM_PLATFORMS.find(platform =>
    platform.domains.some(domain => hostname === domain || hostname.endsWith('.' + domain))
  )
}

export const sanitizeResourceUrl = (url) => {
  if (!url) return url
  try {
    const parsed = new URL(url)
    const hostname = parsed.hostname.replace(/^www\./, '')
    const bilibiliMatch = parsed.pathname.match(/^\/video\/(BV[0-9A-Za-z]+)/i)
    if (hostname === 'bilibili.com' && bilibiliMatch) {
      const clean = new URL('https://www.bilibili.com/video/' + bilibiliMatch[1])
      const page = parsed.searchParams.get('p')
      if (page && /^\d+$/.test(page)) {
        clean.searchParams.set('p', page)
      }
      return clean.toString()
    }
    return parsed.toString()
  } catch {
    return url
  }
}

export const getMbtiMatchScore = (resource, mbtiType) => {
  if (!mbtiType || mbtiType.length !== 4) return 0

  let score = 1
  const text = ((resource.title || '') + ' ' + (resource.description || '')).toLowerCase()
  if (mbtiType[0] === 'E' && resource.type === 'video') score += 1
  if (mbtiType[0] === 'I' && resource.type === 'article') score += 1
  if (mbtiType[1] === 'S' && /实战|案例|项目|练习|入门|操作/.test(text)) score += 1
  if (mbtiType[1] === 'N' && /原理|理论|体系|框架|概念|文档/.test(text)) score += 1
  if (mbtiType[2] === 'T' && /逻辑|机制|源码|规范|标准|分析/.test(text)) score += 1
  if (mbtiType[2] === 'F' && /案例|场景|体验|故事|应用/.test(text)) score += 1
  if (mbtiType[3] === 'J' && resource.type === 'course') score += 1
  if (mbtiType[3] === 'P' && /专题|实践|项目|探索/.test(text)) score += 1

  return Math.min(score, 5)
}

export const getMbtiMatchLabel = (resource, mbtiType) => {
  const score = getMbtiMatchScore(resource, mbtiType)
  if (!score) return null
  return 'MBTI匹配 ' + score + '/5'
}
