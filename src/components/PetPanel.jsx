import { useState, useRef, useEffect } from 'react'
import { PetVisual, CoinIcon, FoodIcon, WaterIcon, HeartIcon, SkullIcon, MedicineIcon } from './icons'

const PETDEX_URL = 'https://petdex-hazel.vercel.app/'

export default function PetPanel({
  isOpen,
  onClose,
  coins,
  onFeed,
  petStats,
  onPet,
  onCure,
  petImage,
  petMode,
  petAssets = [],
  activePetAssetId,
  onPetAssetImport,
  onSelectPetAsset,
  onResetDefaultPet
}) {
  const [touchCount, setTouchCount] = useState(0);
  const [diyOpen, setDiyOpen] = useState(false);
  const [petLibraryOpen, setPetLibraryOpen] = useState(false);
  const getBaseMood = () => {
    if (petStats.isDead) return 'dead';
    if (petStats.isSick) return 'sick';
    if (petStats.hp < 25 || petStats.hunger < 20 || petStats.thirst < 20 || petStats.mood < 25) return 'low';
    return 'idle';
  };
  const [currentMood, setCurrentMood] = useState(getBaseMood);
  const [shopOpen, setShopOpen] = useState(false);
  const reactionTimerRef = useRef(null);

  useEffect(() => {
    if (!reactionTimerRef.current) {
      setCurrentMood(getBaseMood());
    }
  }, [petStats.hp, petStats.hunger, petStats.thirst, petStats.mood, petStats.isSick, petStats.isDead]);

  useEffect(() => {
    return () => {
      if (reactionTimerRef.current) clearTimeout(reactionTimerRef.current);
    };
  }, []);

  const playReaction = (mood, duration = 1600) => {
    if (reactionTimerRef.current) clearTimeout(reactionTimerRef.current);
    setCurrentMood(mood);
    reactionTimerRef.current = setTimeout(() => {
      reactionTimerRef.current = null;
      setCurrentMood(getBaseMood());
    }, duration);
  };

  const handleTouch = () => {
    if (petStats.isDead) return;
    setTouchCount(prev => {
      const next = prev + 1;
      if (next >= 3) {
        playReaction('love', 2000);
        return 0;
      }
      playReaction('happy', 1500);
      return next;
    });
    onPet(true);
  };

  const handlePlay = (event) => {
    event.stopPropagation();
    if (petStats.isDead) return;
    playReaction('excited', 1800);
    onPet(false);
  };

  const handleRest = (event) => {
    event.stopPropagation();
    if (petStats.isDead) return;
    playReaction('sleepy', 2200);
  };

  const handleTogglePetLibrary = (event) => {
    event.stopPropagation();
    setPetLibraryOpen(prev => !prev);
  };

  const formatAssetDate = (value) => {
    if (!value) return '刚刚';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return '已保存';
    return `${date.getMonth() + 1}/${date.getDate()} ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
  };

  const getMoodEmoji = () => {
    if (petStats.isDead) return <SkullIcon />;
    if (petStats.isSick) return <span className="sick-icon">🤒</span>;
    if (currentMood === 'love') return <><HeartIcon /><HeartIcon /><HeartIcon /></>;
    if (currentMood === 'happy') return <HeartIcon />;
    return null;
  };

  return (
    <>
      <div className={'pet-panel-overlay ' + (isOpen ? 'active' : '')} onClick={onClose}></div>
      <div className={'pet-panel ' + (isOpen ? 'open' : '')}>
        <div className="pet-panel-header">
          <h2>{petStats.isDead ? '宠物已死亡' : '我的宠物'}</h2>
          <div className="pet-panel-actions">
            {!petStats.isDead && (
              <button className="shop-toggle-btn" onClick={() => setShopOpen(!shopOpen)}>
                <CoinIcon />
                <span>商店</span>
              </button>
            )}
            <button className="close-btn" onClick={onClose}>×</button>
          </div>
        </div>

        <div className="pet-display" onClick={handleTouch}>
          <div className={'pet-image-container ' + currentMood + ' ' + (petStats.isSick ? 'sick' : '') + ' ' + (petStats.isDead ? 'dead' : '')}>
            <div className="pet-motion-shadow"></div>
            <PetVisual src={petImage} mode={petMode} state={currentMood} className="pet-large-image" alt="Pet" />
            <div className="mood-indicator">
              {getMoodEmoji()}
            </div>
          </div>
          <p className="pet-hint">
            {petStats.isDead ? '我已经死亡了。连续3天完成每日学习目标就能让我复活。' : '点击抚摸宠物'}
          </p>
          {!petStats.isDead && (
            <div className="pet-action-row" onClick={(event) => event.stopPropagation()}>
              <button type="button" onClick={handleTouch}>抚摸</button>
              <button type="button" onClick={handlePlay}>互动</button>
              <button type="button" onClick={handleRest}>休息</button>
              <button type="button" onClick={handleTogglePetLibrary}>宠物库</button>
            </div>
          )}
          {petLibraryOpen && (
            <div className="pet-library" onClick={(event) => event.stopPropagation()}>
              <button
                type="button"
                className={'pet-library-item ' + (!activePetAssetId ? 'active' : '')}
                onClick={() => onSelectPetAsset?.(null)}
              >
                <span className="pet-library-avatar">默认</span>
                <span className="pet-library-info">
                  <strong>官方默认宠物</strong>
                  <small>{!activePetAssetId ? '当前使用' : '内置宠物'}</small>
                </span>
              </button>
              {petAssets.length === 0 ? (
                <p className="pet-library-empty">还没有导入过宠物，导入后会自动保存在这里。</p>
              ) : (
                petAssets.map(asset => (
                  <button
                    key={asset.id}
                    type="button"
                    className={'pet-library-item ' + (activePetAssetId === asset.id ? 'active' : '')}
                    onClick={() => onSelectPetAsset?.(asset)}
                  >
                    <span className="pet-library-avatar">{asset.visualMode === 'petdex' ? '图集' : '图片'}</span>
                    <span className="pet-library-info">
                      <strong>{asset.originalFilename || '自定义宠物'}</strong>
                      <small>{activePetAssetId === asset.id ? '当前使用' : formatAssetDate(asset.createdAt)}</small>
                    </span>
                  </button>
                ))
              )}
            </div>
          )}
          <div className="pet-diy-card" onClick={(event) => event.stopPropagation()}>
            <div className="pet-diy-head">
              <button type="button" className="pet-default-btn" onClick={onResetDefaultPet}>官方默认</button>
              <a className="petdex-link" href={PETDEX_URL} target="_blank" rel="noreferrer">打开 PetDex</a>
            </div>
            <button type="button" className="pet-diy-toggle" onClick={() => setDiyOpen(prev => !prev)}>
              DIY 使用说明
              <span>{diyOpen ? '收起' : '展开'}</span>
            </button>

            {diyOpen && (
              <div className="pet-diy-settings">
                <div className="pet-diy-guide">
                  <span>在网页中导入宠物</span>
                  <p>支持包含 pet.json 和精灵图的 PetDex ZIP 包，也可以直接导入 PNG 或 WebP 精灵图。</p>
                </div>
                <ol className="petdex-guide-list">
                  <li>打开 PetDex，挑选一个宠物。</li>
                  <li>下载宠物 ZIP 包或精灵图。</li>
                  <li>回到这里，点击“导入 PetDex 精灵图”，选择刚下载的文件。</li>
                </ol>
                <p className="pet-diy-safe">推荐导入 PetDex 标准 8列 x 9行精灵图；普通图片也能导入，但只会用呼吸、跳跃等基础动画。</p>
              </div>
            )}

            <div className="pet-import-row">
              <label className="pet-upload-btn" title="导入 PetDex 精灵图">
                导入 PetDex 精灵图
                <input
                  type="file"
                  accept="image/png,image/webp,application/zip,.zip"
                  onChange={(event) => onPetAssetImport(event, 'petdex')}
                  style={{display:'none'}}
                />
              </label>
              <label className="pet-upload-btn secondary" title="导入普通图片">
                导入普通图片
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif"
                  onChange={(event) => onPetAssetImport(event, 'image')}
                  style={{display:'none'}}
                />
              </label>
            </div>
          </div>
        </div>

        <div className="pet-status">
          <div className="status-item">
            <span className="status-label">
              <span className="stat-icon hp">❤️</span> 生命
            </span>
            <div className="status-bar hp-bar">
              <div
                className="status-fill"
                style={{ width: petStats.hp + '%', background: petStats.hp <= 20 ? '#ef4444' : petStats.hp <= 50 ? '#f59e0b' : '#22c55e' }}
              ></div>
            </div>
            <span className="status-value" style={{color: petStats.hp <= 20 ? '#ef4444' : 'var(--neutral-500)'}}>{petStats.hp.toFixed(0)}</span>
          </div>

          <div className="status-item">
            <span className="status-label">
              <span className="stat-icon hunger">🍖</span> 饥饿
            </span>
            <div className="status-bar hunger-bar">
              <div
                className="status-fill hunger-fill"
                style={{ width: petStats.hunger + '%', background: petStats.hunger <= 20 ? '#ef4444' : petStats.hunger <= 50 ? '#f59e0b' : '#eab308' }}
              ></div>
            </div>
            <span className="status-value" style={{color: petStats.hunger <= 20 ? '#ef4444' : 'var(--neutral-500)'}}>{petStats.hunger.toFixed(0)}%</span>
          </div>

          <div className="status-item">
            <span className="status-label">
              <span className="stat-icon thirst">💧</span> 口渴
            </span>
            <div className="status-bar thirst-bar">
              <div
                className="status-fill thirst-fill"
                style={{ width: petStats.thirst + '%', background: petStats.thirst <= 20 ? '#ef4444' : petStats.thirst <= 50 ? '#f59e0b' : '#3b82f6' }}
              ></div>
            </div>
            <span className="status-value" style={{color: petStats.thirst <= 20 ? '#ef4444' : 'var(--neutral-500)'}}>{petStats.thirst.toFixed(0)}%</span>
          </div>

          <div className="status-item">
            <span className="status-label">
              <span className="stat-icon mood">😊</span> 心情
            </span>
            <div className="status-bar mood-bar">
              <div
                className="status-fill mood-fill"
                style={{ width: petStats.mood + '%', background: petStats.mood <= 20 ? '#ef4444' : petStats.mood <= 50 ? '#f59e0b' : '#8b5cf6' }}
              ></div>
            </div>
            <span className="status-value" style={{color: petStats.mood <= 20 ? '#ef4444' : 'var(--neutral-500)'}}>{petStats.mood.toFixed(0)}%</span>
          </div>

          <div className="pet-xp-card">
            <span>等级 {Math.floor((petStats.experience || 0) / 100) + 1}</span>
            <div className="pet-xp-track">
              <div className="pet-xp-fill" style={{ width: ((petStats.experience || 0) % 100) + '%' }}></div>
            </div>
            <span>{(petStats.experience || 0) % 100}/100 XP</span>
          </div>

          {petStats.isSick && (
            <div className="sick-warning">
              <span>⚠️ 宠物生病了！需要治疗！</span>
              <button className="cure-btn" onClick={onCure} disabled={coins < 30}>
                <MedicineIcon />
                <span>治疗 (30金币)</span>
              </button>
            </div>
          )}
        </div>

        {shopOpen && !petStats.isDead && (
          <div className="pet-shop">
            <h3>商店</h3>
            <div className="shop-items">
              <button
                className="shop-item"
                onClick={() => onFeed('food')}
                disabled={coins < 10}
              >
                <FoodIcon />
                <div className="item-info">
                  <span className="item-name">食物</span>
                  <span className="item-price">10 金币</span>
                </div>
              </button>
              <button
                className="shop-item"
                onClick={() => onFeed('water')}
                disabled={coins < 5}
              >
                <WaterIcon />
                <div className="item-info">
                  <span className="item-name">水</span>
                  <span className="item-price">5 金币</span>
                </div>
              </button>
            </div>
            <div className="coins-info">
              <CoinIcon />
              <span>当前金币: {coins}</span>
            </div>
          </div>
        )}
      </div>
    </>
  );
}
