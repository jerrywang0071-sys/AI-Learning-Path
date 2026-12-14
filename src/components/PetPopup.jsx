import PetSprite from './PetSprite'

export default function PetPopup({ emotion, message, petImage, petMode }) {
  const emotionText = {
    happy: '开心！',
    excited: '太高兴了！',
    love: '喜欢你！',
    sick: '不舒服...',
    dead: '我走了...',
    normal: ''
  };

  return (
    <div className={'pet-popup ' + emotion}>
      <div className="pet-emoji">
        <PetSprite src={petImage} mode={petMode} action={emotion} alt="Pet" className="popup-pet-image" />
      </div>
      {(message || emotionText[emotion]) && (
        <div className="pet-emotion-text">{message || emotionText[emotion]}</div>
      )}
    </div>
  );
}
