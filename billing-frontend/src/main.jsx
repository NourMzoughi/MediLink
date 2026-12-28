import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.jsx'
import { keycloak, api } from './api.js'

const root = createRoot(document.getElementById('root'));
async function start() {
  try {
    await keycloak.init({onLoad:'login-required',pkceMethod:'S256',checkLoginIframe:false});
    const profile = await api('/api/users/me').then(r => r.ok ? r.json() : null);
    if (!profile || profile.role !== 'ADMIN' || profile.status !== 'ACTIVE' || profile.keycloakId !== keycloak.tokenParsed?.sub) {
      root.render(<p>Accès administrateur requis.</p>); return;
    }
    root.render(
  <StrictMode>
    <App />
  </StrictMode>,
)
  } catch { root.render(<p>Session indisponible.</p>); }
}
start();
