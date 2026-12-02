// Small fetch wrapper for the Spring Boot backend.
// In dev, Vite proxies /api to http://localhost:8080 (see vite.config.js).
const BASE = import.meta.env.VITE_API_URL || '/api'
const TOKEN_KEY = 'jb_token'

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

let onUnauthorized = () => {}
export const setUnauthorizedHandler = (fn) => {
  onUnauthorized = fn
}

async function request(method, path, body) {
  const headers = { 'Content-Type': 'application/json' }
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  let res
  try {
    res = await fetch(BASE + path, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new Error('Cannot reach server. Is the backend running on port 8080?')
  }

  if (res.status === 401 && !path.startsWith('/auth')) {
    tokenStore.clear()
    onUnauthorized()
    throw new Error('Session expired. Please log in again.')
  }

  // Vite's dev proxy answers 502/503/504 when the Spring Boot server is down
  if ([502, 503, 504].includes(res.status)) {
    throw new Error('Backend server is not running. Start it with backend/start-backend.cmd (port 8080).')
  }

  const text = await res.text()
  const data = text ? safeJson(text) : null
  if (!res.ok) {
    throw new Error((data && data.message) || `Request failed (${res.status})`)
  }
  return data
}

function safeJson(t) {
  try {
    return JSON.parse(t)
  } catch {
    return { message: t }
  }
}

const qs = (params = {}) => {
  const p = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  return p.length ? '?' + new URLSearchParams(p).toString() : ''
}

export const api = {
  get: (path, params) => request('GET', path + qs(params)),
  post: (path, body) => request('POST', path, body),
  put: (path, body) => request('PUT', path, body),
  patch: (path, body) => request('PATCH', path, body),
  del: (path) => request('DELETE', path),
  qs,
}
