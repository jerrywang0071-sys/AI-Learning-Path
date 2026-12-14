export const MODEL_GROUPS = [
  {
    label: 'OpenAI',
    models: [
      { id: 'openai-gpt-62-astra', label: 'GPT-6.2 Astra' },
      { id: 'openai-gpt-62-sol', label: 'GPT-6.2 Sol' },
      { id: 'openai-gpt-61-terra', label: 'GPT-6.1 Terra' },
      { id: 'openai-gpt-6-luna', label: 'GPT-6 Luna' },
      { id: 'openai-gpt-56-sol', label: 'GPT-5.6 Sol' },
      { id: 'openai-gpt-56-terra', label: 'GPT-5.6 Terra' },
      { id: 'openai-gpt-56-luna', label: 'GPT-5.6 Luna' },
      { id: 'openai-gpt-55', label: 'GPT-5.5' },
      { id: 'openai-gpt-54-mini', label: 'GPT-5.4 mini' }
    ]
  },
  {
    label: 'Anthropic',
    models: [
      { id: 'claude-fable-5-2', label: 'Claude Fable 5.2' },
      { id: 'claude-opus-5-5', label: 'Claude Opus 5.5' },
      { id: 'claude-sonnet-5-5', label: 'Claude Sonnet 5.5' },
      { id: 'claude-haiku-5-5', label: 'Claude Haiku 5.5' },
      { id: 'claude-fable-5', label: 'Claude Fable 5' },
      { id: 'claude-sonnet-5', label: 'Claude Sonnet 5' },
      { id: 'claude-opus-48', label: 'Claude Opus 4.8' },
      { id: 'claude-sonnet-46', label: 'Claude Sonnet 4.6' },
      { id: 'claude-haiku-45', label: 'Claude Haiku 4.5' }
    ]
  },
  {
    label: '智谱 GLM',
    models: [
      { id: 'glm-54', label: 'GLM-5.4' },
      { id: 'glm-53-flash', label: 'GLM-5.3-Flash' },
      { id: 'glm-52', label: 'GLM-5.2' }
    ]
  },
  {
    label: 'Kimi',
    models: [
      { id: 'kimi-k3-1-pro', label: 'Kimi K3.1 Pro' },
      { id: 'kimi-k3-1-pro-highspeed', label: 'Kimi K3.1 Pro Highspeed' },
      { id: 'kimi-k3', label: 'Kimi K3' }
    ]
  },
  {
    label: 'DeepSeek',
    models: [
      { id: 'deepseek-v4-flash', label: 'DeepSeek V4.1 Flash' },
      { id: 'deepseek-v4-pro', label: 'DeepSeek V4 Pro (0813)' }
    ]
  },
  {
    label: '豆包',
    models: [
      { id: 'doubao-seed-21-pro', label: 'Doubao Seed 2.1 Pro' },
      { id: 'doubao-seed-21-lite', label: 'Doubao Seed 2.1 Lite' },
      { id: 'doubao-seed-21-turbo', label: 'Doubao Seed 2.1 Turbo' },
      { id: 'doubao-seed-evolving', label: 'Doubao Seed Evolving' },
      { id: 'doubao-seed-20-pro', label: 'Doubao Seed 2.0 Pro' },
      { id: 'doubao-seed-20-mini', label: 'Doubao Seed 2.0 Mini' }
    ]
  },
  {
    label: 'Google',
    models: [
      { id: 'gemini-4-carbon', label: 'Gemini 4 Carbon' },
      { id: 'gemini-4-neon', label: 'Gemini 4 Neon' },
      { id: 'gemini-4-hydrogen', label: 'Gemini 4 Hydrogen' },
      { id: 'gemini-38-flash', label: 'Gemini 3.8 Flash' },
      { id: 'gemini-36-flash', label: 'Gemini 3.6 Flash' },
      { id: 'gemini-35-flash-lite', label: 'Gemini 3.5 Flash-Lite' },
      { id: 'gemini-31-pro-preview', label: 'Gemini 3.1 Pro Preview' }
    ]
  },
  {
    label: 'OpenAI兼容服务',
    models: [
      { id: 'custom-openai', label: '自定义兼容接口' }
    ]
  }
]

const MODEL_HINTS = {
  openai: [
    'API Key 格式：sk-xxxxxxxxxxxxxxxxxx',
    '获取地址：platform.openai.com'
  ],
  glm: [
    '获取地址：open.bigmodel.cn'
  ],
  kimi: [
    '获取地址：platform.moonshot.cn'
  ],
  deepseek: [
    'API Key 格式：sk-xxxxxxxxxxxxxxxxxx',
    '获取地址：platform.deepseek.com'
  ],
  doubao: [
    '获取地址：console.volcengine.com/ark'
  ],
  gemini: [
    'API Key 格式：AIzaSyxxxxxxxxxxxxx',
    '获取地址：aistudio.google.com'
  ],
  claude: [
    'API Key 格式：sk-ant-xxxxxxxxxxxxxxxxxx',
    '获取地址：platform.claude.com'
  ],
  custom: [
    '适用于 OpenRouter、硅基流动、火山方舟、302.AI 等 OpenAI 兼容服务',
    'Base URL 填到 /v1 即可；也支持直接填完整 /chat/completions',
    '模型名称按服务商文档填写'
  ]
}

const MODEL_GROUP_BY_ID = new Map(MODEL_GROUPS.flatMap(group => group.models.map(model => [model.id, group])))

const REPLACEMENT_MODELS = new Map([
  ['doubao-seed-20-lite', 'doubao-seed-21-lite'],
  ['doubao-seed-20-code', 'doubao-seed-evolving'],
  ['gemini-35-flash', 'gemini-36-flash']
])

export const getModelHintLines = (selectedModel) => {
  if (selectedModel === 'custom-openai') return MODEL_HINTS.custom
  const group = MODEL_GROUP_BY_ID.get(selectedModel)
  if (!group) return []
  const provider = selectedModel.split('-')[0]
  const modelNames = group.models.map(model => model.label).join('、')
  return [...MODEL_HINTS[provider], `模型：${modelNames}`]
}

export const isSelectableModel = (modelId) => MODEL_GROUP_BY_ID.has(modelId)

export const resolveSelectableModelId = (savedModelId) => {
  const modelId = REPLACEMENT_MODELS.get(savedModelId) ?? savedModelId
  return isSelectableModel(modelId) ? modelId : 'deepseek-v4-flash'
}
