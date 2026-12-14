const DB_NAME = 'knowledge-path-pets'
const DB_VERSION = 1
const STORE_NAME = 'assets'
export const ACTIVE_LOCAL_PET_ASSET_KEY = 'activeLocalPetAssetId'
let activeLocalPetAssetId = readActiveLocalPetAssetId()

function readActiveLocalPetAssetId() {
  try {
    return localStorage.getItem(ACTIVE_LOCAL_PET_ASSET_KEY) || null
  } catch {
    return null
  }
}

function writeActiveLocalPetAssetId(id) {
  activeLocalPetAssetId = id || null
  try {
    if (activeLocalPetAssetId) {
      localStorage.setItem(ACTIVE_LOCAL_PET_ASSET_KEY, activeLocalPetAssetId)
    } else {
      localStorage.removeItem(ACTIVE_LOCAL_PET_ASSET_KEY)
    }
  } catch {
    // IndexedDB remains the source of stored assets even when localStorage is unavailable.
  }
}

function openDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION)
    request.onerror = () => reject(request.error)
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(STORE_NAME)) {
        request.result.createObjectStore(STORE_NAME, { keyPath: 'id' })
      }
    }
    request.onsuccess = () => resolve(request.result)
  })
}

async function withStore(mode, callback) {
  const database = await openDatabase()
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(STORE_NAME, mode)
    const store = transaction.objectStore(STORE_NAME)
    let result
    transaction.oncomplete = () => {
      database.close()
      resolve(result)
    }
    transaction.onerror = () => {
      database.close()
      reject(transaction.error)
    }
    transaction.onabort = transaction.onerror
    result = callback(store)
  })
}

export async function saveLocalPetAsset(asset) {
  const id = crypto.randomUUID()
  const now = Date.now()
  await withStore('readwrite', store => store.put({
    id,
    ...asset,
    originalFilename: asset.originalFilename || asset.filename || '本地宠物',
    sizeBytes: asset.sizeBytes || asset.blob?.size || 0,
    local: true,
    createdAt: now,
    updatedAt: now
  }))
  writeActiveLocalPetAssetId(id)
  return id
}

export async function loadActiveLocalPetAsset() {
  const id = activeLocalPetAssetId || readActiveLocalPetAssetId()
  if (!id) return null
  return loadLocalPetAsset(id)
}

export async function loadLocalPetAsset(id) {
  if (!id) return null
  const database = await openDatabase()
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(STORE_NAME, 'readonly')
    const request = transaction.objectStore(STORE_NAME).get(id)
    request.onsuccess = () => {
      database.close()
      resolve(request.result || null)
    }
    request.onerror = () => {
      database.close()
      reject(request.error)
    }
  })
}

export async function listLocalPetAssets() {
  const assets = await withStore('readonly', store => {
    const request = store.getAll()
    return new Promise((resolve, reject) => {
      request.onsuccess = () => resolve(request.result || [])
      request.onerror = () => reject(request.error)
    })
  })
  return assets
    .map(asset => ({ ...asset, local: true }))
    .sort((left, right) => (right.createdAt || right.updatedAt || 0) - (left.createdAt || left.updatedAt || 0))
}

export function setActiveLocalPetAsset(id) {
  writeActiveLocalPetAssetId(id)
}

export function clearActiveLocalPetAsset() {
  writeActiveLocalPetAssetId(null)
}
