import JSZip from 'jszip'

export const PET_ATLAS = Object.freeze({
  columns: 8,
  rows: 9,
  cellWidth: 192,
  cellHeight: 208,
  width: 1536,
  height: 1872
})

export const PET_ACTIONS = Object.freeze({
  idle: { row: 0, durations: [280, 110, 110, 140, 140, 320] },
  'running-right': { row: 1, durations: [120, 120, 120, 120, 120, 120, 120, 220] },
  'running-left': { row: 2, durations: [120, 120, 120, 120, 120, 120, 120, 220] },
  waving: { row: 3, durations: [140, 140, 140, 280] },
  jumping: { row: 4, durations: [140, 140, 140, 140, 280] },
  failed: { row: 5, durations: [140, 140, 140, 140, 140, 140, 140, 240] },
  waiting: { row: 6, durations: [150, 150, 150, 150, 150, 260] },
  running: { row: 7, durations: [120, 120, 120, 120, 120, 220] },
  review: { row: 8, durations: [150, 150, 150, 150, 150, 280] }
})

const ACTION_ALIASES = Object.freeze({
  walking: 'running-right',
  dragging: 'running-right',
  curious: 'waiting',
  happy: 'waving',
  excited: 'jumping',
  love: 'waving',
  low: 'waiting',
  sleepy: 'waiting',
  sick: 'failed',
  dead: 'failed'
})

const textDecoder = new TextDecoder('ascii')

export function normalizePetAction(action, facing = 1) {
  if ((action === 'walking' || action === 'dragging') && facing < 0) {
    return 'running-left'
  }
  const normalized = ACTION_ALIASES[action] || action || 'idle'
  return PET_ACTIONS[normalized] ? normalized : 'idle'
}

function asBytes(input) {
  if (input instanceof Uint8Array) return input
  if (input instanceof ArrayBuffer) return new Uint8Array(input)
  throw new Error('宠物素材必须是 PNG、WebP 或 PetDex ZIP 文件')
}

function readUint24LE(bytes, offset) {
  return bytes[offset] | (bytes[offset + 1] << 8) | (bytes[offset + 2] << 16)
}

export function readImageDimensions(input) {
  const bytes = asBytes(input)
  if (bytes.length >= 24
      && bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47) {
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
    return { type: 'image/png', width: view.getUint32(16), height: view.getUint32(20) }
  }

  if (bytes.length >= 30
      && textDecoder.decode(bytes.subarray(0, 4)) === 'RIFF'
      && textDecoder.decode(bytes.subarray(8, 12)) === 'WEBP') {
    const chunk = textDecoder.decode(bytes.subarray(12, 16))
    if (chunk === 'VP8X') {
      return {
        type: 'image/webp',
        width: 1 + readUint24LE(bytes, 24),
        height: 1 + readUint24LE(bytes, 27)
      }
    }
    if (chunk === 'VP8L' && bytes.length >= 25) {
      const bits = bytes[21] | (bytes[22] << 8) | (bytes[23] << 16) | (bytes[24] << 24)
      return { type: 'image/webp', width: (bits & 0x3fff) + 1, height: ((bits >>> 14) & 0x3fff) + 1 }
    }
    if (chunk === 'VP8 ' && bytes.length >= 30) {
      const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
      return { type: 'image/webp', width: view.getUint16(26, true) & 0x3fff, height: view.getUint16(28, true) & 0x3fff }
    }
  }

  throw new Error('无法识别宠物图集格式，请使用 PNG 或 WebP')
}

export function validatePetAtlas(input) {
  const dimensions = readImageDimensions(input)
  if (dimensions.width !== PET_ATLAS.width || dimensions.height !== PET_ATLAS.height) {
    throw new Error(`PetDex 图集尺寸必须为 ${PET_ATLAS.width}x${PET_ATLAS.height}，当前为 ${dimensions.width}x${dimensions.height}`)
  }
  return dimensions
}

function isZipFile(file) {
  return file?.type === 'application/zip' || /\.zip$/i.test(file?.name || '')
}

function findSpritesheet(zip, manifest) {
  const configured = manifest?.spritesheetPath || manifest?.spritesheet || ''
  const candidates = [configured, 'spritesheet.webp', 'spritesheet.png'].filter(Boolean)
  return candidates.map(path => zip.file(path)).find(Boolean)
}

export async function parsePetAssetFile(file) {
  if (!file) throw new Error('请选择宠物素材文件')

  if (!isZipFile(file)) {
    const bytes = new Uint8Array(await file.arrayBuffer())
    const dimensions = validatePetAtlas(bytes)
    return {
      blob: file,
      filename: file.name,
      contentType: dimensions.type,
      visualMode: 'petdex',
      manifest: null,
      dimensions
    }
  }

  const zip = await JSZip.loadAsync(await file.arrayBuffer())
  const manifestEntry = zip.file('pet.json')
  if (!manifestEntry) throw new Error('PetDex ZIP 缺少 pet.json')
  const manifest = JSON.parse(await manifestEntry.async('string'))
  const spritesheetEntry = findSpritesheet(zip, manifest)
  if (!spritesheetEntry) throw new Error('PetDex ZIP 缺少 spritesheet.webp 或 spritesheet.png')
  const bytes = await spritesheetEntry.async('uint8array')
  const dimensions = validatePetAtlas(bytes)
  return {
    blob: new Blob([bytes], { type: dimensions.type }),
    filename: spritesheetEntry.name,
    contentType: dimensions.type,
    visualMode: 'petdex',
    manifest,
    dimensions
  }
}
