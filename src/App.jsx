import { useState, useRef, useEffect } from 'react'
import './App.css'
import { currentUserFromSession, login, logout, register, saveAiCredential } from './services/authService'
import { answerAiJobClarification, cancelAiJob, createLearningPathJob, getAiJob, hasBackendSession, isAiJobNeedsInputError, isAiJobPendingError, requestQuiz } from './services/aiService'
import { apiRequest, SESSION_CLEARED_EVENT } from './services/apiClient'
import { SESSION_STORAGE_KEYS } from './services/appStorage'
import { resolveSelectableModelId } from './data/modelCatalog'
import { AppStateConflictError, loadAppState, resetAppStateClient, saveAppState, updateAppStateNavigation } from './services/appStateService'
import { loadLearningPath, normalizeLearningPath, saveLearningPath } from './services/learningService'
import { createPathUpdateQueue } from './services/pathUpdateQueue'
import { consumePathReturnState, loadPathReturnState, rememberPathReturnState } from './services/returnStateService'
import { addConversationMessage, createConversation, deleteConversation as removeConversation, listConversations, loadConversation, updateConversation } from './services/conversationService'
import { loadRecordSummary, loadTodayRecord, updatePomodoro } from './services/dailyRecordService'
import { saveMbtiResult } from './services/mbtiService'
import { loadActivePetState, loadPetAssetBlob, loadPetAssets, setActivePetAsset, performPetAction, uploadPetAsset } from './services/petService'
import { clearActiveLocalPetAsset, listLocalPetAssets, loadActiveLocalPetAsset, loadLocalPetAsset, saveLocalPetAsset, setActiveLocalPetAsset } from './services/petAssetStore'
import ChatArea from './components/ChatArea'
import GoalWizard from './components/GoalWizard'
import { unlockReadyNodes, goalForRevision } from './utils/learningPlan'
import BottomInput from './components/BottomInput'
import Toast from './components/Toast'
import PetPopup from './components/PetPopup'
import MBTITestPanel from './components/MBTITestPanel'
import PomodoroTimer from './components/PomodoroTimer'
import QuizModal from './components/QuizModal'
import AdminPanel from './components/AdminPanel'
import TopNav from './components/TopNav'
import Sidebar from './components/Sidebar'
import PetPanel from './components/PetPanel'
import CrawlerPanel from './components/CrawlerPanel'
import LearningStatsPanel from './components/LearningStatsPanel'
import BackendAuthPanel from './components/BackendAuthBar'
import PetDock from './components/PetDock'
import { DEFAULT_PET_VISUAL_MODE, PetVisual } from './components/icons'
import { parsePetAssetFile } from './utils/petAtlas'
import { MBTI_STYLE_MAP } from './data/mbti'
import { POMODORO_CONFIG } from './data/pomodoro'
import { getMbtiMatchLabel, getPlatformByUrl, normalizeResourceType } from './utils/resource'
import { getPetBounds, clampPetPosition } from './utils/petPlacement'
import {
  readStoredPetPosition,
  persistPetPosition,
  readLocalUiFlag,
  writeLocalUiFlag,
  LEFT_RAIL_KEY,
  RIGHT_RAIL_KEY
} from './utils/uiPersistence'

const PENDING_LEARNING_PATH_MESSAGE = 'AI 生成仍在处理中，完成后会自动保存学习路径。你可以先停留在当前页面，我会继续检查结果。'
const PENDING_LEARNING_PATH_POLL_MS = 10000

function isLearningPathProgressMessage(message) {
  const text = message?.text || ''
  return !message?.isUser && (text.includes('正在使用AI') || text.includes('仍在处理中'))
}

function readPendingLearningPathJob() {
  try {
    const raw = typeof sessionStorage === 'undefined'
      ? ''
      : sessionStorage.getItem(SESSION_STORAGE_KEYS.PENDING_LEARNING_PATH_JOB)
    const pending = raw ? JSON.parse(raw) : null
    return pending?.jobId && pending?.topic && pending?.conversationId ? pending : null
  } catch {
    return null
  }
}

function writePendingLearningPathJob(pending) {
  try {
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.setItem(SESSION_STORAGE_KEYS.PENDING_LEARNING_PATH_JOB, JSON.stringify(pending))
    }
  } catch {
    // Ignore storage failures; the in-memory pending state can still recover this page session.
  }
}

function removePendingLearningPathJob() {
  try {
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.removeItem(SESSION_STORAGE_KEYS.PENDING_LEARNING_PATH_JOB)
    }
  } catch {
    // Ignore storage failures so cleanup never blocks the main flow.
  }
}

const PET_ASSET_MAX_BYTES = 8 * 1024 * 1024
const PET_IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif']
const PETDEX_SPRITE_TYPES = ['image/png', 'image/webp']
const PET_DEATH_NOTICE_STORAGE_KEY = 'petDeathReviveNoticeDate'

const PET_DEATH_REVIVE_MESSAGE = '我已经死亡了。想让我复活，需要连续3天完成每日学习目标。'

function DesktopPet({ petStats, petImage, petMode, position, onPositionChange, onOpenPanel, onPet, onFeed, onDeadPetClick, coins }) {
  const [reaction, setReaction] = useState('idle');
  const [menuOpen, setMenuOpen] = useState(false);
  const [facing, setFacing] = useState(1);
  const dragRef = useRef(null);
  const reactionTimerRef = useRef(null);

  const moodState = petStats.isDead
    ? 'dead'
    : petStats.isSick
      ? 'sick'
      : (petStats.hp < 25 || petStats.hunger < 20 || petStats.thirst < 20 || petStats.mood < 25)
        ? 'low'
        : petStats.mood > 85
          ? 'happy'
          : 'idle';

  const playReaction = (nextReaction = 'happy', duration = 1400) => {
    if (reactionTimerRef.current) clearTimeout(reactionTimerRef.current);
    setReaction(nextReaction);
    reactionTimerRef.current = setTimeout(() => setReaction('idle'), Math.min(duration, 1400));
  };

  useEffect(() => {
    return () => {
      if (reactionTimerRef.current) clearTimeout(reactionTimerRef.current);
    };
  }, []);

  useEffect(() => {
    if (petStats.isDead || petStats.isSick) return undefined;
    const handlePointerMove = (event) => {
      if (dragRef.current?.active) return;
      const centerX = position.x + 46;
      const centerY = position.y + 46;
      const dx = event.clientX - centerX;
      const dy = event.clientY - centerY;
      const distance = Math.sqrt(dx * dx + dy * dy);
      if (distance < 128) {
        setFacing(dx >= 0 ? 1 : -1);
      }
    };
    window.addEventListener('pointermove', handlePointerMove, { passive: true });
    return () => window.removeEventListener('pointermove', handlePointerMove);
  }, [petStats.isDead, petStats.isSick, position.x, position.y]);

  useEffect(() => {
    if (petStats.isDead) {
      playReaction('dead', 1400);
    } else if (petStats.isSick) {
      playReaction('sick', 1400);
    }
  }, [petStats.isDead, petStats.isSick]);

  useEffect(() => {
    if (petStats.isDead || petStats.isSick) return;
    const timer = setInterval(() => {
      if (dragRef.current?.active) return;
      if (Math.random() < 0.55) {
        const direction = Math.random() > 0.5 ? 1 : -1;
        setFacing(direction);
        setReaction('walking');
        onPositionChange({
          x: position.x + direction * (24 + Math.random() * 42),
          y: position.y + (Math.random() * 18 - 9)
        });
        if (reactionTimerRef.current) clearTimeout(reactionTimerRef.current);
        reactionTimerRef.current = setTimeout(() => setReaction('idle'), 900);
      }
    }, 5200);
    return () => clearInterval(timer);
  }, [petStats.isDead, petStats.isSick, position.x, position.y]);

  const handlePointerDown = (event) => {
    event.preventDefault();
    event.currentTarget.setPointerCapture?.(event.pointerId);
    dragRef.current = {
      active: true,
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      originX: position.x,
      originY: position.y,
      moved: false
    };
    setReaction('dragging');
    setMenuOpen(false);
  };

  const handlePointerMove = (event) => {
    const drag = dragRef.current;
    if (!drag?.active || drag.pointerId !== event.pointerId) return;
    const dx = event.clientX - drag.startX;
    const dy = event.clientY - drag.startY;
    if (Math.abs(dx) + Math.abs(dy) > 6) drag.moved = true;
    if (dx > 4) setFacing(1);
    if (dx < -4) setFacing(-1);
    onPositionChange({ x: drag.originX + dx, y: drag.originY + dy });
  };

  const handlePointerUp = (event) => {
    const drag = dragRef.current;
    if (!drag?.active || drag.pointerId !== event.pointerId) return;
    event.currentTarget.releasePointerCapture?.(event.pointerId);
    dragRef.current = null;
    if (drag.moved) {
      playReaction('happy', 1400);
      return;
    }

    if (petStats.isDead) {
      onDeadPetClick?.();
    } else {
      onPet(false);
    }
    setMenuOpen(prev => !prev);
    playReaction(petStats.isDead ? 'dead' : 'happy', 1400);
  };

  const handleQuickFeed = (event, item) => {
    event.stopPropagation();
    onFeed(item);
    playReaction('excited', 1400);
    setMenuOpen(false);
  };

  const handleOpen = (event) => {
    event.stopPropagation();
    setMenuOpen(false);
    onOpenPanel();
  };

  const emote = petStats.isDead ? '×' : petStats.isSick ? '🤒' : moodState === 'low' ? '…' : reaction === 'excited' ? '✨' : '♪';

  return (
    <div
      className={'desktop-pet ' + moodState + ' ' + reaction + (menuOpen ? ' menu-open' : '')}
      style={{ left: position.x, top: position.y, '--pet-facing': facing }}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={() => { dragRef.current = null; setReaction('idle'); }}
      role="button"
      aria-label="桌面宠物"
      title="拖动或点击宠物"
    >
      <div className="desktop-pet-sprite">
        <span className="desktop-pet-aura"></span>
        <PetVisual src={petImage} mode={petMode} state={reaction === 'idle' ? moodState : reaction} className="desktop-pet-image" alt="Pet" />
        <span className="desktop-pet-emote">{emote}</span>
      </div>
      <div className="desktop-pet-shadow"></div>
      {!petStats.isDead && (
        <div className="desktop-pet-needs" aria-hidden="true">
          <span style={{ width: petStats.hp + '%' }}></span>
          <span style={{ width: petStats.hunger + '%' }}></span>
          <span style={{ width: petStats.mood + '%' }}></span>
        </div>
      )}
      {menuOpen && !petStats.isDead && (
        <div className="desktop-pet-menu" onPointerDown={(event) => event.stopPropagation()}>
          <button type="button" onClick={handleOpen} title="打开宠物面板">⌂</button>
          <button type="button" onClick={(event) => handleQuickFeed(event, 'food')} disabled={coins < 10} title="喂食">🍖</button>
          <button type="button" onClick={(event) => handleQuickFeed(event, 'water')} disabled={coins < 5} title="喂水">💧</button>
        </div>
      )}
    </div>
  );
}

// --- 所有学习路径和资源推荐现在完全由 AI 驱动（无内置模板）---

const initialMessages = [
  { text: '今天想学什么，或想做出什么？选择「学课程」按知识点学习，或选「做项目」从想法出发，先比较方案、试一试，再确定从哪里学起。首次使用请登录并在设置里保存模型 API Key。', isUser: false }
]

const getDefaultPetStats = () => ({
  hp: 100.00,
  hunger: 80.00,
  thirst: 80.00,
  mood: 80.00,
  isSick: false,
  sickStartTime: null,
  isDead: false,
  lastSickDate: null,
  sicknessRate: 0,
  firstUseDate: Date.now(),
  sickNotificationShown: false,
  experience: 0
});

const getDesktopPetBounds = () => {
  if (typeof window === 'undefined') {
    return getPetBounds(446, 520);
  }
  return getPetBounds(window.innerWidth, window.innerHeight);
};

const clampDesktopPetPosition = (position) => {
  return clampPetPosition(position, getDesktopPetBounds());
};

const getDefaultDesktopPetPosition = () => clampDesktopPetPosition({});

function App() {
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [messages, setMessages] = useState(initialMessages);
  const [knowledgePath, renderPath] = useState(null);
  const activePathRef = useRef(null);
  const setKnowledgePath = path => {
    activePathRef.current = path;
    renderPath(path);
  };
  const [studyMode, setStudyMode] = useState('course');
  const [wizard, setWizard] = useState(null);
  const lastGoalRef = useRef(readPendingLearningPathJob()?.goal || null);
  const [inputValue, setInputValue] = useState('');
  const [toast, setToast] = useState({ visible: false, message: '' });
  const [shakingNodeId, setShakingNodeId] = useState(null);
  const [coins, setCoins] = useState(50);
  const [petStats, setPetStats] = useState(getDefaultPetStats);
  const [petPanelOpen, setPetPanelOpen] = useState(false);
  const [petPopup, setPetPopup] = useState({ show: false, emotion: 'normal', message: null });
  const [petImage, setPetImage] = useState(null);
  const [petVisualMode, setPetVisualMode] = useState(DEFAULT_PET_VISUAL_MODE);
  const [petAssets, setPetAssets] = useState([]);
  const [activePetAssetId, setActivePetAssetId] = useState(null);
  const [desktopPetPosition, setDesktopPetPosition] = useState(() => {
    const stored = readStoredPetPosition(null, clampDesktopPetPosition);
    return stored || getDefaultDesktopPetPosition();
  });
  const petPositionLastPersistRef = useRef(0);
  const [crawlerPanelOpen, setCrawlerPanelOpen] = useState(false);
  const [crawlerInitialQuery, setCrawlerInitialQuery] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [backendUser, setBackendUser] = useState(() => currentUserFromSession());
  const [petBackendReady, setPetBackendReady] = useState(() => !hasBackendSession());
  const [appStateReady, setAppStateReady] = useState(() => !hasBackendSession());
  const appStateHydratedRef = useRef(!hasBackendSession());
  const appStateSaveTimerRef = useRef(null);
  const accountEpoch = useRef(0);
  const petPending = useRef(false);
  const snapshotRequest = useRef(0);
  const timerPending = useRef(false);
  const timerDeadline = useRef(0);
  const [timerRevision, setTimerRevision] = useState(null);
  const pendingLearningPathPollRef = useRef(null);

  useEffect(() => {
    const handleSessionCleared = () => {
      setBackendUser(null);
      setPetBackendReady(true);
      resetAccountState();
      setAppStateReady(true);
    };
    window.addEventListener(SESSION_CLEARED_EVENT, handleSessionCleared);
    return () => window.removeEventListener(SESSION_CLEARED_EVENT, handleSessionCleared);
  }, []);

  const [conversations, setConversations] = useState([]);
  const [currentConversationId, renderConversationId] = useState(null);
  const activeConversationRef = useRef(null);
  const setCurrentConversationId = id => {
    activeConversationRef.current = id;
    renderConversationId(id);
  };
  const nodeSaveRef = useRef(null);
  const [currentLearningPathId, setCurrentLearningPathId] = useState(null);
  const [pendingLearningPathJob, setPendingLearningPathJob] = useState(() => readPendingLearningPathJob());
  const [aiJobSnapshot, setAiJobSnapshot] = useState(null);
  const [lockedScopeProfile, setLockedScopeProfile] = useState(() => readPendingLearningPathJob()?.scopeProfile || null);
  const [clarification, setClarification] = useState(null);
  const [clarificationSending, setClarificationSending] = useState(false);
  const [isMobile, setIsMobile] = useState(() => (
    typeof window !== 'undefined' && window.matchMedia?.('(max-width: 700px)').matches
  ));
  const [isDesktop, setIsDesktop] = useState(() => (
    typeof window !== 'undefined' && window.matchMedia?.('(min-width: 820px)').matches
  ));
  const [isWideDesktop, setIsWideDesktop] = useState(() => (
    typeof window !== 'undefined' && window.matchMedia?.('(min-width: 1240px)').matches
  ));
  const [leftRailCollapsed, setLeftRailCollapsed] = useState(() => readLocalUiFlag(LEFT_RAIL_KEY, false));
  const [rightRailCollapsed, setRightRailCollapsed] = useState(() => readLocalUiFlag(RIGHT_RAIL_KEY, false));
  const [apiKey, setApiKey] = useState('');
  const [showSettings, setShowSettings] = useState(false);
  const [selectedModel, setSelectedModel] = useState('deepseek-v4-flash');
  const [customApiBaseUrl, setCustomApiBaseUrl] = useState('');
  const [customApiModel, setCustomApiModel] = useState('');

  const [mbtiType, setMbtiType] = useState(null);
  const [mbtiPanelOpen, setMbtiPanelOpen] = useState(false);
  const [pomodoroOpen, setPomodoroOpen] = useState(false);
  const [pomodoroCount, setPomodoroCount] = useState(0);
  const [pomodoroTimeLeft, setPomodoroTimeLeft] = useState(POMODORO_CONFIG.studyMinutes * 60);
  const [pomodoroIsRunning, setPomodoroIsRunning] = useState(false);
  const [pomodoroIsBreak, setPomodoroIsBreak] = useState(false);
  const [pomodoroSessions, setPomodoroSessions] = useState(0);
  const [pomodoroStudyMin, setPomodoroStudyMin] = useState(POMODORO_CONFIG.studyMinutes);
  const [pomodoroBreakMin, setPomodoroBreakMin] = useState(POMODORO_CONFIG.breakMinutes);
  const [dailyGoal, setDailyGoal] = useState(3);
  const [quizOpen, setQuizOpen] = useState(false);
  const quizRequestId = useRef(0);
  const [quizNode, setQuizNode] = useState(null);
  const [quizQuestions, setQuizQuestions] = useState(null);
  const [quizBatchRound, setQuizBatchRound] = useState(0);
  const [dailyCompleted, setDailyCompleted] = useState(0);
  const [dailyCoinDelta, setDailyCoinDelta] = useState(0);
  const adminMode = backendUser?.role === 'ADMIN';
  const [adminPanelOpen, setAdminPanelOpen] = useState(false);
  const [learningStatsOpen, setLearningStatsOpen] = useState(false);
  const summaryRequest = useRef(0);
  const [learningSummary, setLearningSummary] = useState(null);
  const [learningSummaryLoading, setLearningSummaryLoading] = useState(false);
  const pathUpdateQueueRef = useRef(null);
  const lastSubmittedTopicRef = useRef(readPendingLearningPathJob()?.topic || '');

  const applyPetBlob = (blob) => {
    setPetImage(previous => {
      if (previous?.startsWith('blob:')) {
        URL.revokeObjectURL(previous);
      }
      return blob ? URL.createObjectURL(blob) : null;
    });
  };

  const toLocalPetAssetOption = (asset) => ({
    ...asset,
    id: asset.id,
    local: true,
    visualMode: asset.visualMode || DEFAULT_PET_VISUAL_MODE,
    originalFilename: asset.originalFilename || asset.filename || '本地宠物',
    contentType: asset.contentType || asset.blob?.type || 'image/png',
    sizeBytes: asset.sizeBytes || asset.blob?.size || 0
  });

  const resetAccountState = () => {
    setWizard(null);
    lastGoalRef.current = null;
    lastSubmittedTopicRef.current = '';
    appStateHydratedRef.current = false;
    resetAppStateClient();
    setMessages([...initialMessages]);
    setKnowledgePath(null);
    setConversations([]);
    setCurrentConversationId(null);
    setCurrentLearningPathId(null);
    setPendingLearningPathJob(null);
    setAiJobSnapshot(null);
    setLockedScopeProfile(null);
    setClarification(null);
    setClarificationSending(false);
    pathUpdateQueueRef.current = null;
    removePendingLearningPathJob();
    if (pendingLearningPathPollRef.current) {
      clearTimeout(pendingLearningPathPollRef.current);
      pendingLearningPathPollRef.current = null;
    }
    accountEpoch.current++;
    snapshotRequest.current++;
    setApiKey('');
    setAdminPanelOpen(false);
    quizRequestId.current++;
    setIsLoading(false);
    setCrawlerPanelOpen(false);
    setCrawlerInitialQuery('');
    setMbtiPanelOpen(false);
    setLearningStatsOpen(false);
    setQuizOpen(false);
    setQuizNode(null);
    setQuizQuestions(null);
    summaryRequest.current++;
    setLearningSummary(null);
    setLearningSummaryLoading(false);
    setPetPanelOpen(false);
    setPomodoroOpen(false);
    setPomodoroIsRunning(false);
    setTimerRevision(null);
    setCoins(50);
    setPetStats(getDefaultPetStats());
    setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
    setPetAssets([]);
    setActivePetAssetId(null);
    applyPetBlob(null);
    setSelectedModel('deepseek-v4-flash');
    setCustomApiBaseUrl('');
    setCustomApiModel('');
    setMbtiType(null);
    setDailyGoal(3);
    setDailyCompleted(0);
    setDailyCoinDelta(0);
    setPomodoroCount(0);
    setInputValue('');
    setShowSettings(false);
  };

  const applyAccountAppState = (state) => {
    setSelectedModel(resolveSelectableModelId(state?.selectedModel));
    setCustomApiBaseUrl(state?.customApiBaseUrl || '');
    setCustomApiModel(state?.customApiModel || '');
    setMbtiType(state?.mbtiType || null);
    setDailyGoal(Math.max(1, Math.min(10, Number(state?.dailyGoal) || 3)));
    setCoins(Math.max(0, Number(state?.coins) || 0));
    setCurrentConversationId(state?.currentConversationId || null);
    setCurrentLearningPathId(state?.currentLearningPathId || null);
    setKnowledgePath(state?.activeLearningPath ? normalizeLearningPath(state.activeLearningPath) : null);
    setMessages([...initialMessages]);
  };

  function messagesForConversation(conversation) {
    return conversation?.messages?.length ? conversation.messages : [...initialMessages];
  }

  function mergeConversation(conversation) {
    if (!conversation) return;
    setConversations(prev => {
      const exists = prev.some(item => item.id === conversation.id);
      if (exists) {
        return prev.map(item => item.id === conversation.id ? { ...item, ...conversation } : item);
      }
      return [conversation, ...prev];
    });
  }

  function setPendingLearningPathContext(pending) {
    const nextPending = {
      goal: lastGoalRef.current,
      ...pending,
      createdAt: pending.createdAt || new Date().toISOString()
    };
    setPendingLearningPathJob(nextPending);
    writePendingLearningPathJob(nextPending);
  }

  function clearPendingLearningPathContext() {
    setPendingLearningPathJob(null);
    setAiJobSnapshot(null);
    setClarification(null);
    removePendingLearningPathJob();
    if (pendingLearningPathPollRef.current) {
      clearTimeout(pendingLearningPathPollRef.current);
      pendingLearningPathPollRef.current = null;
    }
  }

  function normalizeAiLearningPath(backendPath, activeMbtiType = mbtiType) {
    if (!backendPath?.nodes?.length) return null;
    return {
      ...backendPath,
      nodes: unlockReadyNodes(backendPath.nodes.map((node, index) => ({
        ...node,
        id: node.id || index + 1,
        order: node.order || index + 1,
        status: 'locked',
        viewedResources: [],
        resources: (node.resources || []).map(resource => ({
          ...resource,
          type: normalizeResourceType(resource.type),
          _isSearch: false,
          platform: getPlatformByUrl(resource.url)?.name || resource.platform,
          mbtiScore: getMbtiMatchLabel(resource, activeMbtiType)
        }))
      })))
    };
  }

  async function saveGeneratedLearningPath({
    sourceJobId,
    path,
    topic,
    conversationId = currentConversationId,
    scopeProfile = null
  }) {
    const safeTopic = topic || path.title || '';
    const nodeCount = path.nodes.length;
    const aiMessage = {
      text: path.goal
        ? `「${path.title}」分为 ${nodeCount} 个任务。可以从任一已解锁的任务开始，提交成果并通过验收后继续。`
        : `「${path.title}」共 ${nodeCount} 个知识点。可以先看资料和例题，或直接验证已掌握的知识。`,
      isUser: false
    };
    const savedPath = await saveLearningPath(sourceJobId);
    const nextLearningPathId = savedPath.id;
    if (conversationId) {
      await updateConversation(conversationId, {
        topic: safeTopic.slice(0, 20) + (safeTopic.length > 20 ? '...' : ''),
        title: safeTopic.slice(0, 60),
        learningPathId: nextLearningPathId
      });
    }
    if (conversationId === activeConversationRef.current) {
      setCurrentLearningPathId(nextLearningPathId);
      setKnowledgePath(savedPath);
      setLockedScopeProfile(savedPath.scopeProfile || scopeProfile);
      setMessages(prev => [
        ...prev.filter(message => !isLearningPathProgressMessage(message)),
        aiMessage
      ]);
    }

    if (conversationId) {
      addConversationMessage(conversationId, aiMessage).catch(() => showToast('AI 消息保存失败，请稍后重试'));
    }

    setConversations(prev => prev.map(conv => {
      if (conv.id === conversationId) {
        return {
          ...conv,
          messages: [
            ...(conv.messages || []).filter(message => !isLearningPathProgressMessage(message)),
            aiMessage
          ],
          learningPathId: nextLearningPathId
        };
      }
      return conv;
    }));

    return savedPath;
  }

  function showLearningPathError(errorText, conversationId = currentConversationId) {
    const aiMessage = { text: errorText, isUser: false };
    setMessages(prev => [
      ...prev.filter(message => !isLearningPathProgressMessage(message)),
      aiMessage
    ]);
    setConversations(prev => prev.map(conv => {
      if (conv.id === conversationId) {
        return {
          ...conv,
          messages: [
            ...(conv.messages || []).filter(message => !isLearningPathProgressMessage(message)),
            aiMessage
          ]
        };
      }
      return conv;
    }));
    if (conversationId) {
      addConversationMessage(conversationId, aiMessage).catch(() => showToast('AI 错误消息保存失败，请稍后重试'));
    }
  }

  function displayPet(state) {
    setPetStats({
      ...state, isDead: state.dead, isSick: state.sick
    });
  }

  function displayDaily(record) {
    setCoins(record.coins);
    setDailyCompleted(record.completedNodes);
    setPomodoroCount(record.pomodoroCount);
    setDailyCoinDelta(record.coinDelta);
    const timer = record.pomodoro;
    timerDeadline.current = Date.now() + timer.remainingSeconds * 1000;
    setTimerRevision(timer.revision);
    setPomodoroIsRunning(timer.running);
    setPomodoroIsBreak(timer.isBreak);
    setPomodoroTimeLeft(timer.remainingSeconds);
    setPomodoroSessions(timer.sessions);
    setPomodoroStudyMin(timer.studyMinutes);
    setPomodoroBreakMin(timer.breakMinutes);
  }

  async function refreshRewards() {
    if (!hasBackendSession()) return;
    const id = ++snapshotRequest.current;
    const [daily, pet] = await Promise.allSettled([loadTodayRecord(), loadActivePetState()]);
    if (id !== snapshotRequest.current || !hasBackendSession()) return;
    if (daily.status === 'fulfilled') displayDaily(daily.value);
    if (pet.status === 'fulfilled') displayPet(pet.value);
    if (daily.status !== 'fulfilled' || pet.status !== 'fulfilled') {
      showToast('状态同步未完成，将在下次刷新时重试');
    }
  }

  const restoreBackendPet = async () => {
    if (!hasBackendSession()) {
      try {
        const [assets, activeAsset] = await Promise.all([
          listLocalPetAssets(),
          loadActiveLocalPetAsset()
        ]);
        const normalizedAssets = assets.map(toLocalPetAssetOption);
        const normalizedActive = activeAsset ? toLocalPetAssetOption(activeAsset) : null;
        setPetAssets(normalizedAssets);
        setActivePetAssetId(normalizedActive?.id || null);
        if (normalizedActive?.blob) {
          applyPetBlob(normalizedActive.blob);
          setPetVisualMode(normalizedActive.visualMode || DEFAULT_PET_VISUAL_MODE);
        } else {
          applyPetBlob(null);
          setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
        }
      } catch {
        setPetAssets([]);
        setActivePetAssetId(null);
        applyPetBlob(null);
        setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
      }
      setPetBackendReady(true);
      return;
    }
    setPetBackendReady(false);
    try {
      const [state, assets] = await Promise.all([
        loadActivePetState(),
        loadPetAssets()
      ]);
      setPetAssets(assets);
      setActivePetAssetId(state.activeAssetId || null);
      displayPet(state);
      if (state.activeAsset?.contentUrl) {
        applyPetBlob(await loadPetAssetBlob(state.activeAsset.contentUrl));
        setPetVisualMode(state.activeAsset.visualMode || DEFAULT_PET_VISUAL_MODE);
      } else {
        applyPetBlob(null);
        setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
      }
    } catch (error) {
      applyPetBlob(null);
      setPetAssets([]);
      setActivePetAssetId(null);
      setPetStats(getDefaultPetStats());
      setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
      showToast(error.message || '后端宠物状态恢复失败，请重新登录后再试');
    } finally {
      setPetBackendReady(true);
    }
  };

  const loadAccountState = async ({ throwOnError = false } = {}) => {
    if (!hasBackendSession()) {
      resetAccountState();
      await restoreBackendPet();
      setAppStateReady(true);
      return;
    }
    appStateHydratedRef.current = false;
    setAppStateReady(false);
    try {
      const epoch = accountEpoch.current;
      const [appState, conversationList, dailyRecord, profile] = await Promise.all([
        loadAppState(),
        listConversations(),
        loadTodayRecord(),
        apiRequest('/users/me'),
        restoreBackendPet()
      ]);
      if (epoch !== accountEpoch.current) return;
      setBackendUser(profile);
      applyAccountAppState(appState);
      setConversations(conversationList);
      displayDaily(dailyRecord);

      let activeConversation = null;
      if (appState?.currentConversationId) {
        activeConversation = await loadConversation(appState.currentConversationId).catch(() => null);
      }
      if (activeConversation) {
        mergeConversation(activeConversation);
        setCurrentConversationId(activeConversation.id);
        setMessages(messagesForConversation(activeConversation));
      }

      const activeLearningPathId = activeConversation?.learningPathId || appState?.currentLearningPathId;
      if (activeLearningPathId) {
        const activePath = await loadLearningPath(activeLearningPathId).catch(() => null);
        if (activePath) {
          setCurrentLearningPathId(activePath.id);
          setKnowledgePath(activePath);
          setLockedScopeProfile(activePath.scopeProfile || null);
        }
      }
      appStateHydratedRef.current = true;
    } catch (error) {
      showToast(error.message || '账号状态加载失败，请重新登录后再试');
      if (throwOnError) {
        throw error;
      }
    } finally {
      setAppStateReady(true);
    }
  };

  useEffect(() => {
    loadAccountState();
    return () => {
      if (appStateSaveTimerRef.current) clearTimeout(appStateSaveTimerRef.current);
    };
  }, []);

  useEffect(() => {
    const handleResize = () => {
      setDesktopPetPosition(prev => clampDesktopPetPosition(prev));
    };
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, []);

  useEffect(() => {
    const media = window.matchMedia?.('(max-width: 700px)')
    if (!media) return undefined
    const handleChange = (event) => setIsMobile(event.matches)
    media.addEventListener('change', handleChange)
    return () => media.removeEventListener('change', handleChange)
  }, []);

  useEffect(() => {
    const media = window.matchMedia?.('(min-width: 820px)')
    if (!media) return undefined
    const handleChange = (event) => setIsDesktop(event.matches)
    media.addEventListener('change', handleChange)
    return () => media.removeEventListener('change', handleChange)
  }, []);

  useEffect(() => {
    const media = window.matchMedia?.('(min-width: 1240px)')
    if (!media) return undefined
    const handleChange = (event) => setIsWideDesktop(event.matches)
    media.addEventListener('change', handleChange)
    return () => media.removeEventListener('change', handleChange)
  }, []);

  useEffect(() => {
    const stored = readStoredPetPosition(backendUser?.id, clampDesktopPetPosition);
    if (stored) {
      setDesktopPetPosition(stored);
    }
  }, [backendUser?.id]);

  useEffect(() => {
    writeLocalUiFlag(LEFT_RAIL_KEY, leftRailCollapsed);
  }, [leftRailCollapsed]);

  useEffect(() => {
    writeLocalUiFlag(RIGHT_RAIL_KEY, rightRailCollapsed);
  }, [rightRailCollapsed]);

  useEffect(() => {
    pathUpdateQueueRef.current = null
    if (!currentLearningPathId) return undefined
    const id = currentLearningPathId
    const queue = createPathUpdateQueue({
      learningPathId: id,
      loadPath: () => loadLearningPath(id),
      onConflict: (freshPath) => {
        if (pathUpdateQueueRef.current !== queue) return
        setKnowledgePath(freshPath)
        showToast('学习进度已在其他窗口更新，已同步最新状态')
      }
    })
    pathUpdateQueueRef.current = queue
    return () => {
      if (pathUpdateQueueRef.current === queue) pathUpdateQueueRef.current = null
    }
  }, [currentLearningPathId]);

  const handleResetDefaultPet = () => {
    applyPetBlob(null);
    setPetVisualMode(DEFAULT_PET_VISUAL_MODE);
    setActivePetAssetId(null);
    if (hasBackendSession()) {
      setActivePetAsset(null)
        .then(() => setActivePetAssetId(null))
        .catch(() => showToast('默认宠物保存失败，请稍后重试'));
    } else {
      clearActiveLocalPetAsset();
    }
    showToast('已切换为官方默认桌宠');
    showPetPopup('happy');
  };

  const handleSelectPetAsset = async (asset) => {
    if (!asset) {
      handleResetDefaultPet();
      return;
    }
    try {
      const localAsset = asset.local ? (asset.blob ? asset : await loadLocalPetAsset(asset.id)) : null;
      const blob = localAsset?.blob || await loadPetAssetBlob(asset.contentUrl);
      applyPetBlob(blob);
      setPetVisualMode(asset.visualMode || DEFAULT_PET_VISUAL_MODE);
      setActivePetAssetId(asset.id);
      if (asset.local) {
        setActiveLocalPetAsset(asset.id);
      } else {
        await setActivePetAsset(asset.id);
      }
      showToast('已切换宠物');
      showPetPopup('happy');
    } catch (error) {
      showToast(error.message || '宠物切换失败，请稍后重试');
      restoreBackendPet();
    }
  };

  const refreshLearningSummary = async () => {
    if (!hasBackendSession()) {
      setLearningSummary(null);
      setLearningSummaryLoading(false);
      return;
    }
    const requestId = ++summaryRequest.current;
    setLearningSummaryLoading(true);
    try {
      const summary = await loadRecordSummary(7);
      if (requestId === summaryRequest.current) setLearningSummary(summary);
    } catch (error) {
      if (requestId === summaryRequest.current) showToast(error.message || '学习统计加载失败，请稍后重试');
    } finally {
      if (requestId === summaryRequest.current) setLearningSummaryLoading(false);
    }
  };

  useEffect(() => {
    if (appStateReady && backendUser) refreshLearningSummary();
  }, [appStateReady, backendUser?.id, dailyCompleted, pomodoroCount, dailyCoinDelta]);

  const handleOpenLearningStats = () => {
    setLearningStatsOpen(true);
    if (!hasBackendSession()) {
      showToast('本机数据服务连接后可查看近 7 天学习统计');
      return;
    }
    refreshLearningSummary();
  };

  const handlePetAssetImport = async (e, mode = 'image') => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    const allowedTypes = mode === 'petdex' ? [...PETDEX_SPRITE_TYPES, 'application/zip'] : PET_IMAGE_TYPES;
    if (!allowedTypes.includes(file.type)) {
      showToast(mode === 'petdex' ? 'PetDex 精灵图请上传 PNG 或 WebP' : '请上传 PNG、JPG、WebP 或 GIF 图片');
      return;
    }

    if (file.size > PET_ASSET_MAX_BYTES) {
      showToast('图片不能超过 8MB');
      return;
    }

    try {
      const imported = mode === 'petdex'
        ? await parsePetAssetFile(file)
        : { blob: file, filename: file.name, contentType: file.type, visualMode: 'image' };
      const uploadFile = new File([imported.blob], imported.filename, { type: imported.contentType });
      let asset;
      if (hasBackendSession()) {
        asset = await uploadPetAsset(uploadFile, imported.visualMode);
        await setActivePetAsset(asset.id);
      } else {
        const id = await saveLocalPetAsset({
          blob: imported.blob,
          filename: imported.filename,
          originalFilename: imported.filename,
          contentType: imported.contentType,
          visualMode: imported.visualMode,
          sizeBytes: imported.blob.size
        });
        asset = toLocalPetAssetOption({ id, ...imported, originalFilename: imported.filename, sizeBytes: imported.blob.size });
      }
      setPetAssets(prev => [asset, ...prev.filter(item => item.id !== asset.id)]);
      setActivePetAssetId(asset.id);
      applyPetBlob(imported.blob);
      setPetVisualMode(imported.visualMode);
      showToast(mode === 'petdex' ? 'PetDex 图集已校验并导入！' : '宠物图片已导入！');
      showPetPopup('excited');
    } catch (error) {
      showToast(error.message || '导入失败，请换一张图片试试');
    }
  };

  useEffect(() => {
    if (!appStateReady || !backendUser) return;
    const sync = () => {
      if (!document.hidden && !timerPending.current && !petPending.current) refreshRewards();
    };
    const interval = setInterval(sync, 45000);
    document.addEventListener('visibilitychange', sync);
    return () => {
      clearInterval(interval);
      document.removeEventListener('visibilitychange', sync);
    };
  }, [appStateReady, backendUser?.id]);

  useEffect(() => {
    if (!appStateHydratedRef.current || !hasBackendSession()) return;
    if (appStateSaveTimerRef.current) clearTimeout(appStateSaveTimerRef.current);
    appStateSaveTimerRef.current = setTimeout(() => {
      saveAppState({
        selectedModel,
        customApiBaseUrl,
        customApiModel,
        mbtiType,
        dailyGoal
      }).catch((error) => {
        if (error instanceof AppStateConflictError) {
          showToast('账号状态已在其他窗口更新，已重新加载');
          loadAccountState().catch(() => {});
          return;
        }
        showToast(error.message || '账号状态保存失败，请稍后重试');
      });
    }, 600);
    return () => {
      if (appStateSaveTimerRef.current) clearTimeout(appStateSaveTimerRef.current);
    };
  }, [selectedModel, customApiBaseUrl, customApiModel, mbtiType, dailyGoal]);

  useEffect(() => {
    if (!appStateReady || !hasBackendSession()) return;
    if (!appStateHydratedRef.current) return;
    updateAppStateNavigation({ currentConversationId, currentLearningPathId })
      .catch((error) => {
        if (error instanceof AppStateConflictError) {
          loadAccountState().catch(() => {});
        } else {
          showToast(error.message || '当前对话位置保存失败，请稍后重试');
        }
      });
  }, [appStateReady, currentConversationId, currentLearningPathId]);

  const handleMbtiComplete = (type) => {
    setMbtiType(type);
    if (type) {
      const styleNames = MBTI_STYLE_MAP[type[0]].style + ' + ' + MBTI_STYLE_MAP[type[1]].style + ' + ' + MBTI_STYLE_MAP[type[2]].style + ' + ' + MBTI_STYLE_MAP[type[3]].style;
      showToast('MBTI测试完成: ' + type + '（' + styleNames + '）');
    }
  };

  const handleMbtiSave = (type) => {
    if (type) {
      setMbtiType(type);
      if (hasBackendSession()) {
        saveMbtiResult(type, 'app', {}).catch(() => {});
      }
      showToast('MBTI ' + type + ' 已保存！系统将为你个性化推荐学习资源');
      setMbtiPanelOpen(false);
    }
  };

  async function handlePomodoro(action, settings = {}) {
    if (timerPending.current || timerRevision === null) return;
    const epoch = accountEpoch.current;
    timerPending.current = true;
    snapshotRequest.current++;
    try {
      const record = await updatePomodoro(action, timerRevision, settings);
      if (epoch !== accountEpoch.current) return;
      displayDaily(record);
      if (action === 'finish') {
        showToast(pomodoroIsBreak ? '休息结束，开始专注' : '🍅 番茄钟完成！+3 金币');
        if (!pomodoroIsBreak) showPetPopup('happy');
      }
    } catch (error) {
      if (epoch !== accountEpoch.current) return;
      showToast(error.message || '番茄钟操作失败');
      await refreshRewards();
    } finally {
      timerPending.current = false;
    }
  }

  // The clock only drives the display. The server decides if the interval has elapsed.
  useEffect(() => {
    if (!pomodoroIsRunning || !backendUser) return;
    let nextRetry = 0;
    const interval = setInterval(() => {
      const left = Math.max(0, Math.ceil((timerDeadline.current - Date.now()) / 1000));
      setPomodoroTimeLeft(left);
      if (left === 0 && Date.now() >= nextRetry) {
        nextRetry = Date.now() + 5000;
        handlePomodoro('finish');
      }
    }, 500);
    return () => clearInterval(interval);
  }, [pomodoroIsRunning, timerRevision, backendUser?.id]);

  const handleQuizPass = (_score, _total, jobId) => completeNode(quizNode.id, null, jobId);

  const handleRequestMoreQuiz = async ({ batchRound }) => {
    const requestId = ++quizRequestId.current;
    const next = await requestQuiz({
      pathId: knowledgePath.id, nodeId: quizNode.id, selectedModel, customApiBaseUrl, customApiModel, batchRound
    });
    if (requestId !== quizRequestId.current) return;
    setQuizBatchRound(batchRound);
    setQuizQuestions(next);
  };

  const showToast = (msg) => {
    setToast({ visible: true, message: msg });
    setTimeout(() => setToast({ visible: false, message: '' }), 2000);
  }

  const handleBackendLogin = async (username, password) => {
    try {
      const user = await login(username, password);
      setBackendUser(user);
      await loadAccountState({ throwOnError: true });
      showToast('后端登录成功');
    } catch (error) {
      showToast(error.message || '后端登录失败');
    }
  }

  const handleBackendRegister = async (username, password, nickname) => {
    try {
      const user = await register(username, password, nickname);
      setBackendUser(user);
      await loadAccountState({ throwOnError: true });
      showToast('后端注册成功');
    } catch (error) {
      showToast(error.message || '后端注册失败');
    }
  }

  const handleBackendLogout = async () => {
    let revoked = false;
    try {
      await logout();
      revoked = true;
    } catch (error) {
      // Even if the backend is offline, clear the local session.
    } finally {
      setBackendUser(null);
      resetAccountState();
      await restoreBackendPet();
      setAppStateReady(true);
      showToast(revoked ? '已退出后端账号' : '仅已退出本地账号，服务端会话注销未确认');
    }
  }

  const handleSaveBackendAiKey = async () => {
    if (!apiKey) {
      showToast('请先填写 API Key');
      return;
    }
    if (!hasBackendSession()) {
      showToast('请先登录后端账号，API Key 会由后端加密保存');
      return;
    }
    try {
      await saveAiCredential(selectedModel, apiKey, customApiBaseUrl);
      setApiKey('');
      showToast('最新 API Key 已加密保存在本机，并替换旧 Key');
    } catch (error) {
      showToast(error.message || '保存 API Key 失败');
    }
  }

  const handleOpenCrawlerWithQuery = (query) => {
    setCrawlerInitialQuery(query);
    setCrawlerPanelOpen(true);
  }

  const showPetPopup = (emotion, message = null) => {
    setPetPopup({ show: true, emotion, message });
    setTimeout(() => setPetPopup({ show: false, emotion: 'normal', message: null }), 3000);
  }

  const showPetDeathReviveNotice = () => {
    showToast(PET_DEATH_REVIVE_MESSAGE);
    showPetPopup('dead', PET_DEATH_REVIVE_MESSAGE);
  }

  const getTodayDateString = () => {
    const now = new Date();
    return now.getFullYear() + '-' + now.getMonth() + '-' + now.getDate();
  }

  useEffect(() => {
    if (!petStats.isDead || !appStateReady || !petBackendReady) return;
    const today = getTodayDateString();
    try {
      if (localStorage.getItem(PET_DEATH_NOTICE_STORAGE_KEY) === today) return;
      localStorage.setItem(PET_DEATH_NOTICE_STORAGE_KEY, today);
    } catch {
      // If localStorage is unavailable, still show the notice for this session.
    }
    showPetDeathReviveNotice();
  }, [petStats.isDead, appStateReady, petBackendReady]);

  const handleOpenPetPanel = () => {
    setPetPanelOpen(true);
    refreshRewards();
    if (petStats.isDead) showPetDeathReviveNotice();
    else if (petStats.isSick) showToast('宠物生病了，需要治疗');
  };

  const handleDesktopPetMove = (nextPosition) => {
    const clamped = clampDesktopPetPosition(nextPosition);
    setDesktopPetPosition(clamped);
    const now = Date.now();
    if (now - petPositionLastPersistRef.current > 80) {
      petPositionLastPersistRef.current = now;
      persistPetPosition(backendUser?.id, clamped);
    }
  };

  const callAIForLearningPath = async (topic, scopeProfile = null, goal = null) => {
    if (!hasBackendSession()) {
      return { success: false, error: '本机数据服务尚未就绪，请确认后端已启动后重试。' };
    }

    try {
      const job = await createLearningPathJob({
        topic,
        goal,
        mbtiType,
        selectedModel,
        customApiBaseUrl,
        customApiModel,
        scopeProfile
      });
      setLockedScopeProfile(job?.scopeProfile || null);
      if (job.status === 'NEEDS_INPUT') {
        return {
          success: false,
          needsInput: true,
          jobId: job.id,
          job,
          scopeProfile: job.scopeProfile || null,
          clarification: job.clarification
        };
      }
      return { success: true, jobId: job.id, job, scopeProfile: job.scopeProfile || null };
    } catch (error) {
      if (isAiJobNeedsInputError(error)) {
        return {
          success: false,
          needsInput: true,
          jobId: error.jobId,
          job: error.job,
          clarification: error.clarification
        };
      }
      if (isAiJobPendingError(error)) {
        return {
          success: false,
          pending: true,
          jobId: error.jobId,
          job: error.job,
          error: error.message || PENDING_LEARNING_PATH_MESSAGE
        };
      }
      return { success: false, error: error.message || '后端 AI 网关暂不可用，请确认后端服务已启动。' };
    }
  };

  useEffect(() => {
    if (!pendingLearningPathJob?.jobId || !appStateReady || !hasBackendSession()) return undefined;
    if (clarification?.jobId === pendingLearningPathJob.jobId) return undefined;

    let cancelled = false;
    setAiJobSnapshot(previous => previous?.id === pendingLearningPathJob.jobId
      ? previous
      : { id: pendingLearningPathJob.jobId, status: 'PENDING', phase: null, progress: 0, safeSummary: '正在恢复任务状态…' });

    const scheduleNextPoll = () => {
      if (cancelled) return;
      pendingLearningPathPollRef.current = setTimeout(pollPendingJob, PENDING_LEARNING_PATH_POLL_MS);
    };

    const finishWithError = (job, message) => {
      setPendingLearningPathJob(null);
      setClarification(null);
      removePendingLearningPathJob();
      if (pendingLearningPathPollRef.current) {
        clearTimeout(pendingLearningPathPollRef.current);
        pendingLearningPathPollRef.current = null;
      }
      setAiJobSnapshot({ ...job, status: 'FAILED', errorMessage: message, retryContext: pendingLearningPathJob });
      setIsLoading(false);
    };

    const pollPendingJob = async () => {
      try {
        const job = await getAiJob(pendingLearningPathJob.jobId);
        if (cancelled) return;
        setAiJobSnapshot(job);
        if (job?.scopeProfile && activeConversationRef.current === pendingLearningPathJob.conversationId) {
          setLockedScopeProfile(job.scopeProfile);
        }

        if (job.status === 'SUCCEEDED') {
          const normalizedPath = normalizeAiLearningPath(job.result, pendingLearningPathJob.mbtiType);
          if (!normalizedPath?.nodes?.length) {
            finishWithError(job, 'AI 任务已完成，但结果缺少学习路径节点。请刷新页面后重试；如果仍出现，请检查后端日志中的 AI job 详情。');
            return;
          }
          try {
            await saveGeneratedLearningPath({
              path: normalizedPath,
              topic: pendingLearningPathJob.topic,
              sourceJobId: job.id,
              conversationId: pendingLearningPathJob.conversationId,
              scopeProfile: job.scopeProfile || pendingLearningPathJob.scopeProfile || null
            });
          } catch (error) {
            if (!cancelled) finishWithError(null, error.message || '学习路径保存失败，请重试。');
            return;
          }
          if (cancelled) return;
          clearPendingLearningPathContext();
          setIsLoading(false);
          showToast('学习路径已生成并保存！');
          return;
        }

        if (job.status === 'NEEDS_INPUT') {
          setClarification({
            jobId: job.id,
            topic: pendingLearningPathJob.topic,
            conversationId: pendingLearningPathJob.conversationId,
            question: job.clarification?.question,
            options: job.clarification?.options,
            field: job.clarification?.field
          });
          return;
        }

        if (job.status === 'CANCELLED') {
          clearPendingLearningPathContext();
          setIsLoading(false);
          return;
        }
        if (job.status === 'FAILED') {
          finishWithError(job, job.errorMessage || 'AI 生成任务失败，请稍后重试。');
          return;
        }

        scheduleNextPoll();
      } catch (error) {
        if (cancelled) return;
        if (error?.status === 404) {
          finishWithError(null, '任务已失效，请重新生成路径。');
          return;
        }
        scheduleNextPoll();
      }
    };

    pollPendingJob();

    return () => {
      cancelled = true;
      if (pendingLearningPathPollRef.current) {
        clearTimeout(pendingLearningPathPollRef.current);
        pendingLearningPathPollRef.current = null;
      }
    };
  }, [
    pendingLearningPathJob?.jobId,
    pendingLearningPathJob?.topic,
    pendingLearningPathJob?.mbtiType,
    pendingLearningPathJob?.conversationId,
    appStateReady,
    clarification?.jobId
  ]);

  const handleClarificationAnswer = async (answer) => {
    if (!clarification?.jobId || clarificationSending) return;
    setClarificationSending(true);
    try {
      const resumed = await answerAiJobClarification(clarification.jobId, answer);
      setAiJobSnapshot(resumed);
      if (resumed?.scopeProfile) {
        setLockedScopeProfile(resumed.scopeProfile);
      }
      setClarification(null);
      if (!pendingLearningPathJob || pendingLearningPathJob.jobId !== clarification.jobId) {
        setPendingLearningPathContext({
          jobId: clarification.jobId,
          topic: clarification.topic || lastSubmittedTopicRef.current,
          mbtiType,
          conversationId: clarification.conversationId || currentConversationId,
          scopeProfile: resumed?.scopeProfile || null,
          createdAt: new Date().toISOString()
        });
      }
      showToast('已提交，继续生成学习路径');
    } catch (error) {
      showToast(error.message || '澄清答案提交失败，请稍后重试');
    } finally {
      setClarificationSending(false);
    }
  };

  const handleClarificationCancel = () => {
    const jobId = clarification?.jobId;
    if (jobId) {
      cancelAiJob(jobId).catch(() => {});
    }
    clearPendingLearningPathContext();
    setIsLoading(false);
    showToast('已取消本次学习路径生成');
  };

  const handleCancelGeneration = () => {
    const jobId = pendingLearningPathJob?.jobId || aiJobSnapshot?.id;
    if (jobId) {
      cancelAiJob(jobId).catch(() => {
        showToast('任务已从当前页面移除；后端取消请求未确认');
      });
    }
    clearPendingLearningPathContext();
    setIsLoading(false);
    showToast('已取消本次学习路径生成');
  };

  const handleRetryGeneration = async () => {
    const context = pendingLearningPathJob || aiJobSnapshot?.retryContext;
    if (!context || context.conversationId !== activeConversationRef.current) return;
    const topic = context.topic;
    if (!topic) {
      showToast('请先输入学习主题');
      return;
    }
    const previousJobId = pendingLearningPathJob?.jobId;
    if (previousJobId) {
      cancelAiJob(previousJobId).catch(() => {});
    }
    clearPendingLearningPathContext();
    setIsLoading(true);
    lastGoalRef.current = context.goal || null;
    const aiResult = await callAIForLearningPath(topic, aiJobSnapshot?.scopeProfile || context.scopeProfile, context.goal);
    setIsLoading(false);
    if (aiResult?.success && aiResult.jobId) {
      setPendingLearningPathContext({
        jobId: aiResult.jobId,
        topic,
        mbtiType,
        conversationId: context.conversationId,
        scopeProfile: aiResult.scopeProfile || null,
        createdAt: new Date().toISOString()
      });
      setAiJobSnapshot(aiResult.job);
    } else if (aiResult?.needsInput) {
      setPendingLearningPathContext({
        jobId: aiResult.jobId,
        topic,
        mbtiType,
        conversationId: context.conversationId,
        scopeProfile: aiResult.scopeProfile || null,
        createdAt: new Date().toISOString()
      });
      setAiJobSnapshot(aiResult.job);
      setClarification({
        jobId: aiResult.jobId,
        topic,
        conversationId: context.conversationId,
        question: aiResult.clarification?.question,
        options: aiResult.clarification?.options,
        field: aiResult.clarification?.field
      });
    } else {
      setAiJobSnapshot({ status: 'FAILED', errorMessage: aiResult?.error || '重新生成失败，请稍后重试', retryContext: context });
    }
  };

  const handleModifyTopic = () => {
    const topic = pendingLearningPathJob?.topic || lastSubmittedTopicRef.current;
    const jobId = pendingLearningPathJob?.jobId || aiJobSnapshot?.id;
    if (jobId) {
      cancelAiJob(jobId).catch(() => {});
    }
    clearPendingLearningPathContext();
    setIsLoading(false);
    setInputValue(topic || '');
    if (lastGoalRef.current) setStudyMode('goal');
    showToast('请修改主题后重新生成');
  };

  const persistLearningPath = async (nextPath) => {
    const queue = pathUpdateQueueRef.current;
    if (!queue) return nextPath;
    try {
      const saved = await queue.push({ path: nextPath });
      if (saved && pathUpdateQueueRef.current === queue && activePathRef.current === nextPath) setKnowledgePath(saved);
      return saved || nextPath;
    } catch (error) {
      showToast(error.message || '学习路径进度保存失败，请稍后重试');
      return null;
    }
  };

  const handleBeforeOpenExternal = (node, resource, index) => {
    rememberPathReturnState({
      conversationId: currentConversationId,
      learningPathId: currentLearningPathId,
      nodeId: node?.id,
      resourceIndex: index
    });
    showToast('已记住学习位置，返回应用后会自动恢复');
  };

  useEffect(() => {
    let restoring = false;
    const tryRestore = async () => {
      if (restoring || !hasBackendSession() || !appStateReady) return;
      const state = loadPathReturnState();
      if (!state) return;
      consumePathReturnState();
      restoring = true;
      try {
        if (state.conversationId && state.conversationId !== currentConversationId) {
          const conversation = await loadConversation(state.conversationId).catch(() => null);
          if (conversation) {
            mergeConversation(conversation);
            setCurrentConversationId(conversation.id);
            setMessages(messagesForConversation(conversation));
          }
        }
        if (state.learningPathId && state.learningPathId !== currentLearningPathId) {
          const path = await loadLearningPath(state.learningPathId).catch(() => null);
          if (path) {
            setCurrentLearningPathId(path.id);
            setKnowledgePath(path);
            setLockedScopeProfile(path.scopeProfile || null);
          }
        }
        setTimeout(() => {
          if (state.nodeId) {
            document.querySelector(`[data-node-id="${state.nodeId}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
          }
        }, 300);
        showToast('已回到原来的学习路径');
      } catch {
        // 恢复失败时保持当前页面状态即可。
      } finally {
        restoring = false;
      }
    };
    const handleVisibility = () => {
      if (document.visibilityState === 'visible') tryRestore();
    };
    window.addEventListener('focus', tryRestore);
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      window.removeEventListener('focus', tryRestore);
      document.removeEventListener('visibilitychange', handleVisibility);
    };
  }, [appStateReady, currentConversationId, currentLearningPathId]);

  const handleViewResource = (nodeId, resourceIndex) => {
    if (!knowledgePath || nodeSaveRef.current) return;
    let changed = false;
    const nextPath = {
      ...knowledgePath,
      nodes: knowledgePath.nodes.map(node => {
        if (node.id === nodeId) {
          const currentViewed = node.viewedResources || [];
          if (!currentViewed.includes(resourceIndex)) {
            changed = true;
            return {
              ...node,
              viewedResources: [...currentViewed, resourceIndex]
            };
          }
        }
        return node;
      })
    };
    if (!changed) return;
    setKnowledgePath(nextPath);
    setConversations(prev => prev.map(conv => {
      if (conv.id !== currentConversationId) return conv;
      return { ...conv, knowledgePath: nextPath };
    }));
    if (currentLearningPathId) {
      persistLearningPath(nextPath);
    }
    showToast('已标记资源为已查看！');
  };

  const handleReplaceNodeResource = (nodeId, resource) => {
    if (nodeSaveRef.current) return;
    const normalizedResource = {
      ...resource,
      type: normalizeResourceType(resource.type || 'video'),
      title: resource.title || '学习资源',
      description: resource.description || resource.recommendationReason || '',
      url: resource.url,
      platform: resource.platform || getPlatformByUrl(resource.url)?.name || '',
      mbtiScore: getMbtiMatchLabel(resource, mbtiType)
    };
    if (!knowledgePath || activePathRef.current?.id !== knowledgePath.id) return;
    const nextPath = {
      ...activePathRef.current,
      nodes: activePathRef.current.nodes.map(node => {
        if (node.id !== nodeId) return node;
        return {
          ...node,
          resources: [normalizedResource],
          resourceWarning: null,
          viewedResources: []
        };
      })
    };
    setKnowledgePath(nextPath);
    setConversations(prev => prev.map(conv => {
      if (conv.id !== currentConversationId) return conv;
      return { ...conv, knowledgePath: nextPath };
    }));
    showToast('已更新本节点的学习资料。');
    if (currentLearningPathId && nextPath) {
      persistLearningPath(nextPath);
    }
  };

  // A coach reply can arrive after another branch has been completed. Merge only
  // into the current saved path, and grant rewards after the write succeeds.
  const saveNodeChange = async (nodeId, patch, completing) => {
    const queue = pathUpdateQueueRef.current;
    while (nodeSaveRef.current) await nodeSaveRef.current.catch(() => {});
    const path = activePathRef.current;
    if (!path || path.id !== knowledgePath?.id || !queue || queue !== pathUpdateQueueRef.current) return;
    const current = path.nodes.find(n => n.id === nodeId);
    if (current?.status !== 'unlocked' || (completing && current.task && !patch?.review?.passed)) return;
    const nodes = path.nodes.map(n => n.id === nodeId ? {
      ...n, status: completing ? 'completed' : n.status, study: patch ? { ...n.study, ...patch } : n.study
    } : n);
    const nextPath = { ...path, nodes: unlockReadyNodes(nodes) };
    const write = queue.push({ path: nextPath, requireCommit: true });
    nodeSaveRef.current = write;
    try {
      const saved = await write;
      if (!saved || queue !== pathUpdateQueueRef.current || activeConversationRef.current !== currentConversationId) return;
      setKnowledgePath(saved);
      return saved;
    } finally {
      if (nodeSaveRef.current === write) nodeSaveRef.current = null;
    }
  };

  const updateStudy = (nodeId, patch) => saveNodeChange(nodeId, patch, false);

  const completeNode = async (nodeId, review = null, quizJobId = null) => {
    const nextPath = await saveNodeChange(nodeId, review ? { review } : { quizJobId }, true);
    if (!nextPath?.nodes.some(n => n.id === nodeId && n.status === 'completed')) {
      if (activePathRef.current?.nodes.some(n => n.id === nodeId && n.status === 'completed')) return;
      throw new Error('未能确认节点已完成，请重试同步');
    }
    await refreshRewards();
    showToast(review ? '成果通过验收，获得 30 金币！' : '测验通过，获得 30 金币！');
    showPetPopup('excited');

    if (currentConversationId) {
      const completedNodes = (nextPath?.nodes || []).filter(node => node.status === 'completed').length;
      setConversations(prev => prev.map(conv => {
        if (conv.id === currentConversationId) {
          return {
            ...conv,
            completedNodes,
            learningPathId: currentLearningPathId || conv.learningPathId || null
          };
        }
        return conv;
      }));
    }

  };

  const handleNodeComplete = async (nodeId, isLocked) => {
    if (isLocked) {
      setShakingNodeId(nodeId);
      setTimeout(() => setShakingNodeId(null), 500);
      showToast('请先完成前置知识点');
      return;
    }

    const currentNode = knowledgePath?.nodes.find(n => n.id === nodeId);
    if (currentNode?.status !== 'unlocked') return;

    const requestId = ++quizRequestId.current;
    setQuizNode(currentNode);
    setQuizQuestions(null);
    setQuizOpen(true);
    setQuizBatchRound(0);

    try {
      const questions = await requestQuiz({
        pathId: knowledgePath.id, nodeId: currentNode.id, selectedModel, customApiBaseUrl, customApiModel, batchRound: 0
      });
      if (requestId === quizRequestId.current) setQuizQuestions(questions);
    } catch (error) {
      if (requestId !== quizRequestId.current) return;
      setQuizOpen(false);
      setQuizNode(null);
      showToast(error.message || 'AI 测验生成失败，请稍后重试。');
    }
  }

  const petAction = async action => {
    if (petPending.current) return;
    if (petStats.isDead) return showPetDeathReviveNotice();
    if (petStats.actionVersion == null) return refreshRewards();
    const epoch = accountEpoch.current;
    petPending.current = true;
    snapshotRequest.current++;
    try {
      const updated = await performPetAction(action, petStats.actionVersion);
      if (epoch !== accountEpoch.current) return;
      displayPet(updated);
      setCoins(updated.coins);
      if (['food', 'water', 'cure'].includes(action)) {
        showPetPopup('happy');
        await refreshRewards();
      }
    } catch (error) {
      if (epoch !== accountEpoch.current) return;
      showToast(error.message || '宠物操作失败');
      await refreshRewards();
    } finally {
      petPending.current = false;
    }
  };
  const handleFeed = item => petAction(item);
  const handleCure = () => petAction('cure');
  const handlePet = fromTouch => petAction(fromTouch ? 'touch' : 'pet');

  const handleNewConversation = async () => {
    if (!hasBackendSession()) {
      showToast('本机数据服务尚未就绪，请稍后重试');
      return;
    }
    try {
      const newConv = await createConversation();
      setConversations(prev => [newConv, ...prev.filter(conv => conv.id !== newConv.id)]);
      setCurrentConversationId(newConv.id);
      setCurrentLearningPathId(null);
      setMessages([...initialMessages]);
      setKnowledgePath(null);
      setLockedScopeProfile(null);
      setInputValue('');
      setSidebarOpen(false);
    } catch (error) {
      showToast(error.message || '新建对话失败，请稍后重试');
    }
  };

  const handleSelectConversation = async (convId) => {
    if (convId === 'settings') {
      setShowSettings(true);
      return;
    }

    setShowSettings(false);
    try {
      const conv = await loadConversation(convId);
      const loadedPath = conv.learningPathId ? await loadLearningPath(conv.learningPathId) : null;
      mergeConversation(conv);
      setCurrentConversationId(conv.id);
      setMessages(messagesForConversation(conv));
      setCurrentLearningPathId(conv.learningPathId || null);
      setKnowledgePath(loadedPath);
      setLockedScopeProfile(loadedPath?.scopeProfile || null);
      setInputValue('');
      setSidebarOpen(false);
    } catch (error) {
      showToast(error.message || '加载对话失败，请稍后重试');
    }
  };

  const handleDeleteConversation = async (convId) => {
    try {
      await removeConversation(convId);
    } catch (error) {
      showToast(error.message || '删除对话失败，请稍后重试');
      return;
    }
    setConversations(prev => prev.filter(c => c.id !== convId));
    if (pendingLearningPathJob?.conversationId === convId) {
      clearPendingLearningPathContext();
    }
    if (currentConversationId === convId) {
      setCurrentConversationId(null);
      setCurrentLearningPathId(null);
      setMessages([...initialMessages]);
      setKnowledgePath(null);
    }
  };

  const handleSend = async (goal = null, revise = false) => {
    const submittedTopic = (goal?.objective || inputValue).trim();
    if (!submittedTopic || isLoading) return;
    if (submittedTopic.length > 160) {
      showToast('请把主题概括在 160 字以内。');
      return;
    }
    if (knowledgePath?.nodes?.length && !revise) {
      showToast('当前对话已有学习内容，请新建对话！');
      return;
    }

    if (!hasBackendSession()) {
      showToast('请先保存 API Key 到本机加密库');
      return;
    }

    if (pendingLearningPathJob?.jobId) {
      showToast('已有学习路径正在生成中，请稍后查看结果');
      return;
    }

    if (selectedModel === 'deepseek-v4-pro' && !goal) {
      const confirmed = window.confirm('DeepSeek V4 Pro 会消耗更多额度。确认继续使用它生成学习内容吗？');
      if (!confirmed) {
        showToast('已取消 Pro 模型生成');
        return;
      }
    }

    if (studyMode === 'goal' && !goal) {
      setWizard({ topic: submittedTopic });
      return;
    }
    let conversationId = revise ? null : currentConversationId;
    if (!conversationId) {
      try {
        const newConv = await createConversation();
        conversationId = newConv.id;
        if (revise) {
          setKnowledgePath(null);
          setCurrentLearningPathId(null);
          setLockedScopeProfile(null);
          setMessages([]);
        }
        setConversations(prev => [newConv, ...prev.filter(conv => conv.id !== newConv.id)]);
        setCurrentConversationId(newConv.id);
      } catch (error) {
        if (goal) throw error;
        showToast(error.message || '新建对话失败，请稍后重试');
        return;
      }
    }

    setWizard(null);
    const userMessage = { text: submittedTopic, isUser: true };
    setMessages(prev => [...prev, userMessage]);
    setConversations(prev => prev.map(conv => {
      if (conv.id === conversationId) {
        return {
          ...conv,
          topic: submittedTopic.slice(0, 20) + (submittedTopic.length > 20 ? '...' : ''),
          messages: [...(conv.messages || []), userMessage]
        };
      }
      return conv;
    }));
    updateConversation(conversationId, {
      topic: submittedTopic.slice(0, 20) + (submittedTopic.length > 20 ? '...' : ''),
      title: submittedTopic.slice(0, 60),
      learningPathId: revise ? null : currentLearningPathId
    }).catch(() => showToast('对话标题保存失败，请稍后重试'));
    addConversationMessage(conversationId, userMessage).catch(() => showToast('用户消息保存失败，请稍后重试'));
    setInputValue('');
    setIsLoading(true);
    lastSubmittedTopicRef.current = submittedTopic;
    lastGoalRef.current = goal;

    // 新主题必须由 AI 重新判断范围，不能继承上一条路径的 scopeProfile。
    // 仅“重试同一任务”和“追加当前节点测验”可以复用已经锁定的范围。
    const aiResult = await callAIForLearningPath(submittedTopic, null, goal);

    setIsLoading(false);

    if (aiResult?.success && aiResult.jobId) {
      setPendingLearningPathContext({
        jobId: aiResult.jobId,
        topic: submittedTopic,
        mbtiType,
        conversationId,
        scopeProfile: aiResult.scopeProfile || null,
        createdAt: new Date().toISOString()
      });
      setAiJobSnapshot(aiResult.job);
      setClarification(null);
    } else if (aiResult?.needsInput) {
      setPendingLearningPathContext({
        jobId: aiResult.jobId,
        topic: submittedTopic,
        mbtiType,
        conversationId,
        scopeProfile: aiResult.scopeProfile || null,
        createdAt: new Date().toISOString()
      });
      setAiJobSnapshot(aiResult.job);
      setClarification({
        jobId: aiResult.jobId,
        topic: submittedTopic,
        conversationId,
        question: aiResult.clarification?.question,
        options: aiResult.clarification?.options,
        field: aiResult.clarification?.field
      });
    } else if (aiResult?.pending) {
      setPendingLearningPathContext({
        jobId: aiResult.jobId,
        topic: submittedTopic,
        mbtiType,
        conversationId,
        scopeProfile: aiResult.scopeProfile || null,
        createdAt: new Date().toISOString()
      });
      setAiJobSnapshot(aiResult.job || null);
    } else {
      const errorText = aiResult ? aiResult.error : 'AI生成失败，请检查后端服务、后端保存的 API Key 和网络连接后重试';
      showLearningPathError(errorText, conversationId);
    }
  }

  if (!backendUser) {
    return (
      <div className="app-container auth-required">
        <section className="auth-gate">
          <div className="auth-gate-panel">
            <h1>AI Learning</h1>
            <p>请登录后开始学习，学习进度、宠物、金币和偏好会保存到后端账号。</p>
            <BackendAuthPanel
              user={backendUser}
              onLogin={handleBackendLogin}
              onRegister={handleBackendRegister}
              onLogout={handleBackendLogout}
            />
            <button type="button" className="guest-resources" onClick={() => setCrawlerPanelOpen(true)}>
              浏览公共资源
            </button>
          </div>
        </section>
        {crawlerPanelOpen && (
          <CrawlerPanel isOpen backendUser={null} onClose={() => setCrawlerPanelOpen(false)} />
        )}
        <Toast message={toast.message} isVisible={toast.visible} />
      </div>
    );
  }

  if (!appStateReady) {
    return (
      <div className="app-container auth-required">
        <section className="auth-gate">
          <div className="auth-gate-panel">
            <h1>AI Learning</h1>
            <p>正在加载账号数据...</p>
          </div>
        </section>
        <Toast message={toast.message} isVisible={toast.visible} />
      </div>
    );
  }

  return (
    <div className={
      'app-container' +
      (isDesktop ? ' desktop-layout' : '') +
      (isDesktop && leftRailCollapsed ? ' rail-left-hidden' : '') +
      (isDesktop && rightRailCollapsed ? ' rail-right-hidden' : '')
    }>
      <TopNav
        onMenuClick={() => {
          if (isDesktop) {
            setLeftRailCollapsed(prev => !prev);
          } else {
            setSidebarOpen(true);
          }
        }}
        onPetClick={handleOpenPetPanel}
        coins={coins}
        onPomodoro={() => setPomodoroOpen(true)}
        onOpenLearningStats={handleOpenLearningStats}
        pomodoroCount={pomodoroCount}
        dailyCompleted={dailyCompleted}
        dailyGoal={dailyGoal}
        mbtiType={mbtiType}
        petImage={petImage}
        petMode={petVisualMode}
        adminMode={adminMode}
        onAdminPanel={() => setAdminPanelOpen(true)}
        pomodoroIsRunning={pomodoroIsRunning}
        pomodoroTimeLeft={pomodoroTimeLeft}
        pomodoroIsBreak={pomodoroIsBreak}
      />
      <Sidebar
        isOpen={sidebarOpen}
        desktop={isDesktop}
        onClose={() => setSidebarOpen(false)}
        conversations={conversations}
        currentConversationId={showSettings ? 'settings' : currentConversationId}
        onSelectConversation={handleSelectConversation}
        onNewConversation={handleNewConversation}
        onDeleteConversation={handleDeleteConversation}
        apiKey={apiKey}
        onApiKeyChange={setApiKey}
        showSettings={showSettings}
        onOpenCrawler={() => setCrawlerPanelOpen(true)}
        onOpenLearningStats={handleOpenLearningStats}
        showToast={showToast}
        onCloseSettings={() => {
          setShowSettings(false);
          setCurrentConversationId(null);
          setCurrentLearningPathId(null);
          setMessages([...initialMessages]);
          setKnowledgePath(null);
        }}
        selectedModel={selectedModel}
        onModelChange={setSelectedModel}
        customApiBaseUrl={customApiBaseUrl}
        onCustomApiBaseUrlChange={setCustomApiBaseUrl}
        customApiModel={customApiModel}
        onCustomApiModelChange={setCustomApiModel}
        mbtiType={mbtiType}
        onOpenMbti={() => setMbtiPanelOpen(true)}
        dailyGoal={dailyGoal}
        onDailyGoalChange={setDailyGoal}
        petImage={petImage}
        petMode={petVisualMode}
        dailyCompleted={dailyCompleted}
        backendUser={backendUser}
        onBackendLogin={handleBackendLogin}
        onBackendRegister={handleBackendRegister}
        onBackendLogout={handleBackendLogout}
        onSaveBackendAiKey={handleSaveBackendAiKey}
      />
      <ChatArea
        messages={messages}
        knowledgePath={knowledgePath}
        onStudyChange={updateStudy}
        onPassed={completeNode}
        onReviseGoal={() => {
          if (pendingLearningPathJob) return showToast('请先等待当前任务完成。');
          setWizard({ topic: knowledgePath.goal.objective, previousGoal: goalForRevision(knowledgePath) });
        }}
        onNodeComplete={handleNodeComplete}
        onViewResource={handleViewResource}
        onReplaceResource={handleReplaceNodeResource}
        shakingNodeId={shakingNodeId}
        onOpenCrawlerWithQuery={handleOpenCrawlerWithQuery}
        mbtiType={mbtiType}
        clarification={clarification?.conversationId === currentConversationId ? clarification : null}
        clarificationSending={clarificationSending}
        onClarificationAnswer={handleClarificationAnswer}
        onClarificationCancel={handleClarificationCancel}
        aiJob={(pendingLearningPathJob || aiJobSnapshot?.retryContext)?.conversationId === currentConversationId ? aiJobSnapshot : null}
        aiJobStartedAt={pendingLearningPathJob?.createdAt}
        scopeProfile={lockedScopeProfile}
        onRetryGeneration={handleRetryGeneration}
        onModifyTopic={handleModifyTopic}
        onCancelGeneration={handleCancelGeneration}
        onBeforeOpenExternal={handleBeforeOpenExternal}
        selectedModel={selectedModel}
        customApiBaseUrl={customApiBaseUrl}
        customApiModel={customApiModel}
      />
      <BottomInput
        inputValue={inputValue}
        onInputChange={(e) => setInputValue(e.target.value)}
        onSend={() => handleSend()}
        mode={studyMode}
        onModeChange={setStudyMode}
        hasPath={Boolean(knowledgePath)}
        onNewConversation={handleNewConversation}
        disabled={false}
        loading={isLoading}
      />
      {wizard && <GoalWizard
        topic={wizard.topic}
        previousGoal={wizard.previousGoal}
        aiOptions={{ provider: selectedModel, model: selectedModel, customApiBaseUrl, customApiModel }}
        onCancel={() => setWizard(null)}
        onStart={goal => handleSend(goal, Boolean(wizard.previousGoal))}
      />}
      {isDesktop && (
        <div className="desktop-right-rail" aria-label="辅助信息栏">
          <div className="desktop-rail-card desktop-pet-card">
            <PetDock
              petStats={petStats}
              petImage={petImage}
              petMode={petVisualMode}
              onOpen={handleOpenPetPanel}
            />
          </div>
          <div className="desktop-rail-card desktop-context-card">
            <div className="desktop-context-row">
              <div className="desktop-context-info">
                <span className="desktop-rail-kicker">番茄钟</span>
                <span className="desktop-context-value">
                  {pomodoroIsRunning
                    ? `${String(Math.floor(pomodoroTimeLeft / 60)).padStart(2, '0')}:${String(pomodoroTimeLeft % 60).padStart(2, '0')} 进行中`
                    : `${pomodoroCount} 个番茄`}
                </span>
              </div>
              <button type="button" className="desktop-rail-btn" onClick={() => setPomodoroOpen(true)}>打开</button>
            </div>
            {mbtiType && (
              <div className="desktop-context-row">
                <div className="desktop-context-info">
                  <span className="desktop-rail-kicker">MBTI 人格</span>
                  <span className="desktop-context-value">{mbtiType}</span>
                </div>
                <button type="button" className="desktop-rail-btn" onClick={() => setMbtiPanelOpen(true)}>重测</button>
              </div>
            )}
          </div>
          <LearningStatsPanel
            desktop
            isOpen={learningStatsOpen}
            onClose={() => setLearningStatsOpen(false)}
            onRefresh={refreshLearningSummary}
            summary={learningSummary}
            loading={learningSummaryLoading}
            dailyCompleted={dailyCompleted}
            dailyGoal={dailyGoal}
            pomodoroCount={pomodoroCount}
            dailyCoinDelta={dailyCoinDelta}
            backendUser={backendUser}
          />
        </div>
      )}
      {isDesktop && leftRailCollapsed && (
        <button
          type="button"
          className="rail-edge-btn rail-edge-left"
          onClick={() => setLeftRailCollapsed(false)}
          aria-label="展开左侧导航"
          title="展开左侧导航"
        >
          ›
        </button>
      )}
      {isDesktop && isWideDesktop && rightRailCollapsed && (
        <button
          type="button"
          className="rail-edge-btn rail-edge-right"
          onClick={() => setRightRailCollapsed(false)}
          aria-label="展开右侧辅助栏"
          title="展开右侧辅助栏"
        >
          ‹
        </button>
      )}
      <Toast message={toast.message} isVisible={toast.visible} />
      {!petPanelOpen && (
        <DesktopPet
          petStats={petStats}
          petImage={petImage}
          petMode={petVisualMode}
          position={desktopPetPosition}
          onPositionChange={handleDesktopPetMove}
          onOpenPanel={handleOpenPetPanel}
          onPet={handlePet}
          onFeed={handleFeed}
          onDeadPetClick={showPetDeathReviveNotice}
          coins={coins}
        />
      )}
      <PetPanel
        isOpen={petPanelOpen}
        onClose={() => setPetPanelOpen(false)}
        coins={coins}
        onFeed={handleFeed}
        petStats={petStats}
        onPet={handlePet}
        onCure={handleCure}
        petImage={petImage}
        petMode={petVisualMode}
        petAssets={petAssets}
        activePetAssetId={activePetAssetId}
        onPetAssetImport={handlePetAssetImport}
        onSelectPetAsset={handleSelectPetAsset}
        onResetDefaultPet={handleResetDefaultPet}
      />
      {petPopup.show && (
        <PetPopup emotion={petPopup.emotion} message={petPopup.message} petImage={petImage} petMode={petVisualMode} />
      )}
      <CrawlerPanel
        backendUser={backendUser}
        isOpen={crawlerPanelOpen}
        onClose={() => {
          setCrawlerPanelOpen(false);
          setCrawlerInitialQuery('');
        }}
        onSelectResource={(resource) => {
          showToast('已选择资源：' + resource.title);
        }}
        initialQuery={crawlerInitialQuery}
        mbtiType={mbtiType}
      />
      <MBTITestPanel
        isOpen={mbtiPanelOpen}
        onClose={() => setMbtiPanelOpen(false)}
        mbtiType={mbtiType}
        onMbtiComplete={handleMbtiComplete}
        onMbtiSave={handleMbtiSave}
      />
      <PomodoroTimer
        isOpen={pomodoroOpen}
        onClose={() => setPomodoroOpen(false)}
        timeLeft={pomodoroTimeLeft}
        isRunning={pomodoroIsRunning}
        isBreak={pomodoroIsBreak}
        sessions={pomodoroSessions}
        studyMin={pomodoroStudyMin}
        breakMin={pomodoroBreakMin}
        onToggle={() => handlePomodoro(pomodoroIsRunning ? 'pause' : 'start')}
        onReset={() => handlePomodoro('reset')}
        onChangeStudy={studyMinutes => handlePomodoro('configure', { studyMinutes })}
        onChangeBreak={breakMinutes => handlePomodoro('configure', { breakMinutes })}
      />
      <LearningStatsPanel
        isOpen={learningStatsOpen}
        onClose={() => setLearningStatsOpen(false)}
        onRefresh={refreshLearningSummary}
        summary={learningSummary}
        loading={learningSummaryLoading}
        dailyCompleted={dailyCompleted}
        dailyGoal={dailyGoal}
        pomodoroCount={pomodoroCount}
        dailyCoinDelta={dailyCoinDelta}
        backendUser={backendUser}
      />
      <QuizModal
        practiceOnly={Boolean(quizNode?.task)}
        isOpen={quizOpen}
        onClose={() => { quizRequestId.current++; setQuizOpen(false); setQuizNode(null); setQuizQuestions(null); setQuizBatchRound(0); }}
        nodeTitle={quizNode?.title || ''}
        nodeDescription={quizNode?.description || ''}
        onQuizPass={handleQuizPass}
        onRequestMore={handleRequestMoreQuiz}
        questions={quizQuestions}
        batchRound={quizBatchRound}
      />
      {adminMode && adminPanelOpen && <AdminPanel onClose={() => setAdminPanelOpen(false)} />}
    </div>
  )
}

export default App
