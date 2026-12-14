import { useState } from 'react';
import { getApiBaseUrl, setApiBaseUrlOverride } from '../services/apiClient';

export default function BackendAuthBar({ user, onLogin, onRegister, onLogout }) {
  const [mode, setMode] = useState('login');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [nickname, setNickname] = useState('');
  const [baseUrl, setBaseUrl] = useState(getApiBaseUrl);
  const [addressStatus, setAddressStatus] = useState('');
  const [busy, setBusy] = useState(false);
  const isRegistering = mode === 'register';

  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    try {
      if (isRegistering) {
        await onRegister(username, password, nickname || username);
      } else {
        await onLogin(username, password);
      }
      setPassword('');
    } finally {
      setBusy(false);
    }
  };

  if (user) {
    return (
      <div className="backend-auth-bar signed-in">
        <span>后端已登录：{user.nickname || user.username}</span>
        <button type="button" onClick={onLogout}>退出</button>
      </div>
    );
  }

  return (
    <form className="backend-auth-bar" onSubmit={submit}>
      <span className="backend-auth-title">账号密码登录</span>
      <input
        value={username}
        onChange={(event) => setUsername(event.target.value)}
        placeholder="用户名"
        autoComplete="username"
      />
      {isRegistering && (
        <input
          value={nickname}
          onChange={(event) => setNickname(event.target.value)}
          placeholder="昵称"
          autoComplete="nickname"
        />
      )}
      <input
        value={password}
        onChange={(event) => setPassword(event.target.value)}
        placeholder="密码"
        type="password"
        autoComplete={isRegistering ? 'new-password' : 'current-password'}
      />
      <button type="submit" disabled={busy || !username || !password}>
        {isRegistering ? '注册' : '登录'}
      </button>
      <button type="button" onClick={() => setMode(isRegistering ? 'login' : 'register')}>
        {isRegistering ? '去登录' : '去注册'}
      </button>
      <details>
        <summary>后端服务地址 · {getApiBaseUrl()}</summary>
        <input type="text" aria-label="后端服务地址" placeholder="/api 或 https://你的域名/api"
          value={baseUrl} disabled={busy} onChange={event => setBaseUrl(event.target.value)} />
        <button type="button" disabled={busy} onClick={() => {
          try {
            setBaseUrl(setApiBaseUrlOverride(baseUrl));
            setPassword('');
            setAddressStatus('服务地址已保存');
          } catch (error) {
            setAddressStatus(error.message);
          }
        }}>保存地址</button>
        {addressStatus && <p role="status">{addressStatus}</p>}
      </details>
    </form>
  );
}
