import { apiRequest } from './apiClient';

export function normalizeConversation(conversation) {
  if (!conversation) return null;
  return {
    ...conversation,
    id: conversation.id,
    topic: conversation.topic || conversation.title || null,
    messages: (conversation.messages || []).map(message => ({
      id: message.id,
      text: message.text || '',
      isUser: Boolean(message.userMessage),
      createdAt: message.createdAt
    })),
    completedNodes: Number(conversation.completedNodes) || 0,
    learningPathId: conversation.learningPathId || null
  };
}

export async function listConversations() {
  const conversations = await apiRequest('/conversations');
  return (conversations || []).map(normalizeConversation);
}

export async function createConversation(payload = {}) {
  return normalizeConversation(await apiRequest('/conversations', {
    method: 'POST',
    body: JSON.stringify({
      topic: payload.topic || null,
      title: payload.title || null,
      learningPathId: payload.learningPathId || null
    })
  }));
}

export async function loadConversation(id) {
  if (!id) return null;
  return normalizeConversation(await apiRequest(`/conversations/${id}`));
}

export async function updateConversation(id, payload = {}) {
  if (!id) return null;
  return normalizeConversation(await apiRequest(`/conversations/${id}`, {
    method: 'PUT',
    body: JSON.stringify({
      topic: payload.topic || null,
      title: payload.title || null,
      learningPathId: payload.learningPathId || null
    })
  }));
}

export async function deleteConversation(id) {
  if (!id) return null;
  return apiRequest(`/conversations/${id}`, { method: 'DELETE' });
}

export async function addConversationMessage(id, message) {
  if (!id || !message) return null;
  return apiRequest(`/conversations/${id}/messages`, {
    method: 'POST',
    body: JSON.stringify({
      text: message.text || '',
      userMessage: Boolean(message.isUser)
    })
  });
}
