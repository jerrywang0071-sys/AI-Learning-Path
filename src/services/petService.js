import { apiBlobRequest, apiRequest } from './apiClient';

export async function loadActivePetState() {
  return apiRequest('/pet/me');
}

export async function loadPetAssets() {
  const result = await apiRequest('/pet/assets');
  return result?.assets || [];
}

export async function loadPetAssetBlob(contentUrl) {
  if (!contentUrl) return null;
  const apiPath = contentUrl.startsWith('/api/') ? contentUrl.slice(4) : contentUrl;
  return apiBlobRequest(apiPath);
}

export async function performPetAction(action, actionVersion) {
  return apiRequest('/pet/actions', {
    method: 'POST',
    body: JSON.stringify({ action, actionVersion })
  });
}

export async function uploadPetAsset(file, visualMode) {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('visualMode', visualMode);
  return apiRequest('/pet/assets', {
    method: 'POST',
    body: formData
  });
}

export async function setActivePetAsset(assetId) {
  return apiRequest('/pet/active-asset', {
    method: 'PUT',
    body: JSON.stringify({ assetId: assetId || null })
  });
}
