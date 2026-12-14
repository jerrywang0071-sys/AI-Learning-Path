import { useRef, useEffect } from 'react'
import { SparkleIcon, LockIcon } from './icons'
import KnowledgeNode from './KnowledgeNode'
import GoalMap from './GoalMap'
import ClarificationCard from './ClarificationCard'
import AiPhaseProgress, { getScopeItems } from './AiPhaseProgress'

function isAIGenerationMessage(message) {
  const text = message?.text || ''
  return !message?.isUser && (text.includes('正在使用AI') || text.includes('仍在处理中') || text.includes('正在生成'))
}

function ChatBubble({ message, isUser }) {
  return (
    <div className={'chat-bubble ' + (isUser ? 'user' : 'ai')}>
      <div className="bubble-content">
        {!isUser && (
          <div className="ai-avatar">
            <SparkleIcon />
          </div>
        )}
        <div className="bubble-text">{message}</div>
      </div>
    </div>
  )
}

function KnowledgePathCard({ pathData, scopeProfile, onNodeComplete, onViewResource, onReplaceResource, shakingNodeId, onOpenCrawlerWithQuery, mbtiType, onBeforeOpenExternal, aiOptions, onPassed, onStudyChange, onReviseGoal }) {
  const scopeItems = getScopeItems(scopeProfile)
  return (
    <div className="knowledge-path-card">
      <div className="path-header">
        <h2 className="path-title">{pathData.title}</h2>
        <p className="path-subtitle">{pathData.subtitle || pathData.description}</p>
        {scopeItems.length > 0 && (
          <div className="path-scope-summary" aria-label="当前学习路径范围">
            {scopeItems.map(item => (
              <span key={item.key} title={`${item.label}：${item.value}`}>
                <small>{item.label}</small>{item.value}
              </span>
            ))}
          </div>
        )}
      </div>
      {pathData.goal && <GoalMap path={pathData} onRevise={onReviseGoal} />}
      <div className="path-timeline">
        {pathData.nodes.map((node, index) => {
          if (node.status === 'locked') {
            if (pathData.goal) return null;
            const prevNode = pathData.nodes[index - 1];
            if (prevNode && prevNode.status === 'locked') {
              return null;
            }
            return (
              <div key={node.id} className="locked-placeholder">
                <div className="node-connector">
                  <div className="connector-line"></div>
                  <div className="connector-dot">
                    <LockIcon />
                  </div>
                </div>
                <div className="node-card locked-card">
                  <div className="node-header">
                    <span className="node-index">#{node.order}</span>
                    <span className="node-status-badge">未解锁</span>
                  </div>
                  <h3 className="node-title">???</h3>
                  <p className="node-desc">完成前置知识点后解锁</p>
                </div>
              </div>
            );
          }
          return (
            <KnowledgeNode
              key={JSON.stringify([pathData.id, node.order, node.title])}
              scopeProfile={scopeProfile}
              onStudyChange={patch => onStudyChange(node.id, patch)}
              onPassed={review => onPassed(node.id, review)}
              node={node}
              pathId={pathData.id}
              pathTopic={pathData.topic || pathData.title}
              onComplete={onNodeComplete}
              onViewResource={onViewResource}
              onReplaceResource={onReplaceResource}
              shakingNodeId={shakingNodeId}
              onOpenCrawlerWithQuery={onOpenCrawlerWithQuery}
              mbtiType={mbtiType}
              onBeforeOpenExternal={onBeforeOpenExternal}
              aiOptions={aiOptions}
            />
          );
        })}
      </div>
    </div>
  )
}

export default function ChatArea({
  messages,
  knowledgePath,
  onStudyChange,
  onPassed,
  onReviseGoal,
  onNodeComplete,
  onViewResource,
  onReplaceResource,
  shakingNodeId,
  onOpenCrawlerWithQuery,
  mbtiType,
  clarification,
  clarificationSending,
  onClarificationAnswer,
  onClarificationCancel,
  aiJob,
  aiJobStartedAt,
  scopeProfile,
  onRetryGeneration,
  onModifyTopic,
  onCancelGeneration,
  onBeforeOpenExternal,
  selectedModel,
  customApiBaseUrl,
  customApiModel
}) {
  const messagesEndRef = useRef(null);
  const aiOptions = {
    provider: selectedModel || '',
    model: selectedModel || '',
    customApiBaseUrl: customApiBaseUrl || '',
    customApiModel: customApiModel || ''
  };

  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  };

  useEffect(() => {
    if (knowledgePath) {
      messagesEndRef.current?.previousElementSibling?.scrollIntoView({ block: 'start' });
    } else {
      scrollToBottom();
    }
  }, [messages, knowledgePath?.id]);

  return (
    <div className="chat-area">
      <div className="chat-messages">
        {messages.map((msg, index) => {
          const showInlineProgress = (aiJob || clarification) && isAIGenerationMessage(msg)
          if (showInlineProgress) return null
          return <ChatBubble key={index} message={msg.text} isUser={msg.isUser} />
        })}
        {aiJob && !clarification && (
          <AiPhaseProgress
            job={aiJob}
            startedAt={aiJobStartedAt}
            errorMessage={aiJob.errorMessage}
            onRetry={onRetryGeneration}
            onModifyTopic={onModifyTopic}
            onCancel={onCancelGeneration}
          />
        )}
        {clarification && (
          <ClarificationCard
            clarification={clarification}
            sending={clarificationSending}
            onAnswer={onClarificationAnswer}
            onCancel={onClarificationCancel}
          />
        )}
        {knowledgePath && (
          <KnowledgePathCard
            pathData={knowledgePath}
            scopeProfile={knowledgePath.scopeProfile || scopeProfile}
            onStudyChange={onStudyChange}
            onPassed={onPassed}
            onReviseGoal={onReviseGoal}
            onNodeComplete={onNodeComplete}
            onViewResource={onViewResource}
            onReplaceResource={onReplaceResource}
            shakingNodeId={shakingNodeId}
            onOpenCrawlerWithQuery={onOpenCrawlerWithQuery}
            mbtiType={mbtiType}
            onBeforeOpenExternal={onBeforeOpenExternal}
            aiOptions={aiOptions}
          />
        )}
        <div ref={messagesEndRef} />
      </div>
    </div>
  )
}
