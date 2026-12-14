// MBTI test questions and personality type mappings

export const MBTI_SIMPLE = [
  { dimension: 'EI', question: '在学习新知识时，你更喜欢哪种方式？', options: [
    { text: '与他人讨论交流，在互动中学习', value: 'E', icon: '🗣️' },
    { text: '独自阅读思考，在安静中消化', value: 'I', icon: '📖' },
    { text: '不确定 / 两者都有', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '学习遇到卡点时，你通常会？', options: [
    { text: '找同学、老师或社群聊一聊', value: 'E', icon: '🙋' },
    { text: '先自己查资料，整理清楚再说', value: 'I', icon: '🔎' },
    { text: '不确定 / 看情况', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '完成一个阶段学习后，你更想？', options: [
    { text: '和别人分享成果或复盘心得', value: 'E', icon: '📣' },
    { text: '安静地总结笔记，自己消化', value: 'I', icon: '📝' },
    { text: '不确定 / 两者都有', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '面对一个新概念，你更倾向于？', options: [
    { text: '先看具体例子和应用场景', value: 'S', icon: '🔍' },
    { text: '先理解抽象原理和理论框架', value: 'N', icon: '💡' },
    { text: '不确定 / 两者都有', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '看教程时，哪种内容更容易让你进入状态？', options: [
    { text: '一步步操作、截图、示例代码', value: 'S', icon: '🧩' },
    { text: '整体图谱、核心模型、设计思路', value: 'N', icon: '🗺️' },
    { text: '不确定 / 都有帮助', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '判断自己是否学会时，你更看重？', options: [
    { text: '能不能做出一个具体结果', value: 'S', icon: '🛠️' },
    { text: '能不能解释背后的规律', value: 'N', icon: '🧠' },
    { text: '不确定 / 两者都重要', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '在解决问题时，你更看重？', options: [
    { text: '逻辑分析和客观标准', value: 'T', icon: '🧠' },
    { text: '人际关系和价值影响', value: 'F', icon: '❤️' },
    { text: '不确定 / 两者都有', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '选择学习资源时，你更容易被什么打动？', options: [
    { text: '结构严谨、定义清楚、证据充分', value: 'T', icon: '📐' },
    { text: '讲得亲切、有场景、有鼓励感', value: 'F', icon: '🌱' },
    { text: '不确定 / 都会考虑', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '复盘失败时，你第一反应是？', options: [
    { text: '找出原因、改流程、补漏洞', value: 'T', icon: '🔧' },
    { text: '先照顾状态，再慢慢调整', value: 'F', icon: '💬' },
    { text: '不确定 / 看情况', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '学习计划方面，你更倾向于？', options: [
    { text: '制定清晰计划，按步骤执行', value: 'J', icon: '📋' },
    { text: '保持灵活，根据兴趣调整', value: 'P', icon: '🎯' },
    { text: '不确定 / 两者都有', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '面对一周学习任务，你更习惯？', options: [
    { text: '提前排好时间表，完成后打勾', value: 'J', icon: '📅' },
    { text: '先抓重点，按当天状态推进', value: 'P', icon: '🌊' },
    { text: '不确定 / 都会用', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '学习过程中出现新兴趣点时，你会？', options: [
    { text: '先记下来，按原计划学完再看', value: 'J', icon: '✅' },
    { text: '顺着兴趣探索，可能临时换方向', value: 'P', icon: '✨' },
    { text: '不确定 / 看重要程度', value: null, icon: '🤔' }
  ]}
]

export const MBTI_PRECISE = [
  { dimension: 'EI', question: '参加学习小组讨论时，你通常会？', options: [
    { text: '积极发言，通过讨论理清思路', value: 'E', icon: '🗣️' },
    { text: '先倾听和思考，再谨慎发言', value: 'I', icon: '📖' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '长时间独自学习后，你感觉？', options: [
    { text: '感到孤独，需要与人交流充电', value: 'E', icon: '🔋' },
    { text: '感到舒适，独处让你恢复精力', value: 'I', icon: '🧘' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '遇到不懂的问题时，你首先？', options: [
    { text: '直接找人请教或讨论', value: 'E', icon: '🙋' },
    { text: '自己搜索资料和研究', value: 'I', icon: '🔎' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '做长期学习计划时，你更需要？', options: [
    { text: '有人一起监督、打卡或交流进度', value: 'E', icon: '👥' },
    { text: '独立空间和不被打扰的节奏', value: 'I', icon: '🕯️' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '学会一个新技能后，你通常会？', options: [
    { text: '很想演示给别人看，听听反馈', value: 'E', icon: '🎤' },
    { text: '先自己打磨，确认成熟后再分享', value: 'I', icon: '🧪' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'EI', question: '参加线上课程直播时，你更像？', options: [
    { text: '愿意发弹幕、提问、参与互动', value: 'E', icon: '💬' },
    { text: '更喜欢旁听、记录、课后整理', value: 'I', icon: '📓' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '阅读教程时，你更喜欢？', options: [
    { text: 'Step-by-step的操作指南', value: 'S', icon: '📝' },
    { text: '先理解整体架构和设计理念', value: 'N', icon: '🏗️' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '学习新技术时，你更相信？', options: [
    { text: '自己动手实践得出的经验', value: 'S', icon: '🔧' },
    { text: '官方文档和底层原理解释', value: 'N', icon: '📚' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '解决Bug时，你的做法是？', options: [
    { text: '逐行调试，观察实际运行状态', value: 'S', icon: '🐛' },
    { text: '分析逻辑链，推理问题根因', value: 'N', icon: '🔬' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '面对一门陌生学科，你更想先拿到？', options: [
    { text: '入门案例、常见问题和实操清单', value: 'S', icon: '🧰' },
    { text: '知识地图、概念关系和底层模型', value: 'N', icon: '🗺️' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '判断一个知识点重要不重要时，你更看？', options: [
    { text: '它在真实任务里出现得多不多', value: 'S', icon: '📌' },
    { text: '它是不是连接很多概念的关键', value: 'N', icon: '🔗' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'SN', question: '做笔记时，你更常记录？', options: [
    { text: '步骤、命令、例子、易错点', value: 'S', icon: '📋' },
    { text: '框架、规律、假设、延伸问题', value: 'N', icon: '💡' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '评价一个技术方案时，你优先看？', options: [
    { text: '性能数据、效率指标、可行性', value: 'T', icon: '📊' },
    { text: '对团队协作和用户体验的影响', value: 'F', icon: '👥' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '给别人讲解知识时，你倾向于？', options: [
    { text: '用逻辑清晰的要点和论证来说服', value: 'T', icon: '📐' },
    { text: '用生动的故事和案例来启发', value: 'F', icon: '📖' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '收到批评反馈时，你更关注？', options: [
    { text: '反馈中的具体问题和改进方法', value: 'T', icon: '🎯' },
    { text: '反馈者的态度和表达方式', value: 'F', icon: '💬' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '和别人意见不一致时，你更倾向于？', options: [
    { text: '把标准、证据、推理链摆清楚', value: 'T', icon: '⚖️' },
    { text: '先理解对方感受和立场来源', value: 'F', icon: '🤝' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '选择学习路线时，你更担心？', options: [
    { text: '路线不够高效，浪费时间', value: 'T', icon: '⏱️' },
    { text: '过程太挫败，难以坚持', value: 'F', icon: '🌦️' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'TF', question: '你更认可哪种老师？', options: [
    { text: '要求明确、标准严格、逻辑清楚', value: 'T', icon: '📏' },
    { text: '善于鼓励、理解差异、表达温和', value: 'F', icon: '🌻' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '面对一个月的学习周期，你会？', options: [
    { text: '制定周计划，每天有明确目标', value: 'J', icon: '📅' },
    { text: '设定大方向，根据进度灵活调整', value: 'P', icon: '🌊' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '完成一个项目时，你倾向于？', options: [
    { text: '按里程碑推进，尽量不偏离计划', value: 'J', icon: '✅' },
    { text: '保持开放，随时吸收新的想法', value: 'P', icon: '💭' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '学习环境方面，你更喜欢？', options: [
    { text: '整洁有序、一切都在计划之中', value: 'J', icon: '🗂️' },
    { text: '随意自在、灵感来时就开工', value: 'P', icon: '🎨' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '开始一个新项目时，你更想先？', options: [
    { text: '确定范围、截止时间和交付标准', value: 'J', icon: '🧭' },
    { text: '先试试看，在探索中逐渐定型', value: 'P', icon: '🧪' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '学习资料很多时，你通常会？', options: [
    { text: '筛选一套主线资料，按顺序推进', value: 'J', icon: '📚' },
    { text: '多个资源交叉看，随时跳转比较', value: 'P', icon: '🔀' },
    { text: '不确定', value: null, icon: '🤔' }
  ]},
  { dimension: 'JP', question: '临近截止日期时，你更像？', options: [
    { text: '尽量提前完成，留时间检查', value: 'J', icon: '🛡️' },
    { text: '压力上来后效率更高，最后冲刺', value: 'P', icon: '🚀' },
    { text: '不确定', value: null, icon: '🤔' }
  ]}
]

export const MBTI_STYLE_MAP = {
  'E': { preferVideo: true, preferInteractive: true, preferGroupLearning: true, style: '互动型' },
  'I': { preferVideo: false, preferInteractive: false, preferGroupLearning: false, style: '独立型' },
  'S': { preferConcrete: true, preferExamples: true, preferTheory: false, style: '实践型' },
  'N': { preferConcrete: false, preferExamples: false, preferTheory: true, style: '理论型' },
  'T': { preferLogic: true, preferData: true, preferStories: false, style: '分析型' },
  'F': { preferLogic: false, preferData: false, preferStories: true, style: '人文型' },
  'J': { preferStructured: true, preferSequential: true, preferFlexible: false, style: '计划型' },
  'P': { preferStructured: false, preferSequential: false, preferFlexible: true, style: '探索型' }
}

export const MBTI_RESOURCE_WEIGHTS = {
  'video': { 'E': 1.3, 'I': 0.8, default: 1.0 },
  'article': { 'E': 0.8, 'I': 1.3, default: 1.0 },
  'course': { 'J': 1.2, 'P': 0.9, default: 1.0 },
  'interactive': { 'E': 1.3, 'I': 0.7, default: 1.0 },
  'theory': { 'N': 1.3, 'S': 0.8, default: 1.0 },
  'practice': { 'S': 1.3, 'N': 0.8, default: 1.0 },
  'logical': { 'T': 1.3, 'F': 0.8, default: 1.0 },
  'story': { 'F': 1.3, 'T': 0.8, default: 1.0 }
}
