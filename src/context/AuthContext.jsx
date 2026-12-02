import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { api, setUnauthorizedHandler, tokenStore } from '../lib/api'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [profile, setProfile] = useState(null)
  const [settings, setSettings] = useState(null)
  const [profileComplete, setProfileComplete] = useState(false)
  const [loading, setLoading] = useState(Boolean(tokenStore.get()))

  const logout = useCallback(() => {
    tokenStore.clear()
    setUser(null)
    setProfile(null)
    setSettings(null)
  }, [])

  const loadShop = useCallback(async () => {
    const [p, s] = await Promise.all([api.get('/profile'), api.get('/settings')])
    setProfile(p)
    setSettings(s)
    setProfileComplete(Boolean(p?.shopName && p?.addressLine1))
    return { p, s }
  }, [])

  const handleAuth = useCallback(
    async (res) => {
      tokenStore.set(res.token)
      setUser(res.user)
      setProfileComplete(res.profileComplete)
      await loadShop()
      return res
    },
    [loadShop],
  )

  useEffect(() => {
    setUnauthorizedHandler(logout)
    if (!tokenStore.get()) return
    api
      .get('/me')
      .then((res) => {
        setUser(res.user)
        return loadShop()
      })
      .catch(() => logout())
      .finally(() => setLoading(false))
  }, [loadShop, logout])

  const value = useMemo(
    () => ({
      user,
      profile,
      settings,
      profileComplete,
      loading,
      setUser,
      setProfile: (p) => {
        setProfile(p)
        setProfileComplete(Boolean(p?.shopName && p?.addressLine1))
      },
      setSettings,
      refreshShop: loadShop,
      login: async (identifier, password) => handleAuth(await api.post('/auth/login', { identifier, password })),
      signup: async (data) => handleAuth(await api.post('/auth/signup', data)),
      logout,
    }),
    [user, profile, settings, profileComplete, loading, loadShop, handleAuth, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export const useAuth = () => useContext(AuthContext)
