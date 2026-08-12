import { defineStore } from 'pinia'
import { ref } from 'vue'
import { authApi, menuApi, userApi } from '@sca/api'
import {
  getToken,
  setToken as persistSetToken,
  clearToken,
  getRefreshToken,
  setRefreshToken as persistSetRefreshToken
} from '@sca/utils'
import type { LoginDTO, LoginVO, RegisterDTO, UserInfoVO, MenuVO, UserVO } from '@sca/types'

const USER_INFO_KEY = 'user_info'

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken())
  const refreshToken = ref<string>(getRefreshToken())
  const userInfo = ref<UserInfoVO | null>(null)
  const roles = ref<string[]>([])
  const menus = ref<MenuVO[]>([])
  const profile = ref<UserVO | null>(null)

  function setToken(val: string | null): void {
    const next = val ?? ''
    if (token.value === next) {
      return
    }
    token.value = next
    if (next) {
      persistSetToken(next)
    } else {
      localStorage.removeItem('access_token')
    }
  }

  function setRefreshToken(val: string | null): void {
    const next = val ?? ''
    if (refreshToken.value === next) {
      return
    }
    refreshToken.value = next
    if (next) {
      persistSetRefreshToken(next)
    } else {
      localStorage.removeItem('refresh_token')
    }
  }

  function setUserInfo(info: UserInfoVO | null): void {
    const serialized = info ? JSON.stringify(info) : ''
    const currentRaw = localStorage.getItem(USER_INFO_KEY) ?? ''
    if (currentRaw === serialized) {
      let skip = false
      if (!currentRaw && !info) {
        skip = true
      } else if (currentRaw && info) {
        try {
          const parsedCurrent = JSON.parse(currentRaw) as UserInfoVO
          if (parsedCurrent.id === info.id) {
            skip = true
          }
        } catch (err) {
          console.warn('setUserInfo 去重判断 JSON.parse 失败:', err)
        }
      }
      if (skip) {
        return
      }
    }
    userInfo.value = info
    if (serialized) {
      localStorage.setItem(USER_INFO_KEY, serialized)
    } else {
      localStorage.removeItem(USER_INFO_KEY)
    }
  }

  function saveLogin(data: LoginVO) {
    const bearer = data.tokenValue.startsWith('Bearer ')
      ? data.tokenValue
      : `Bearer ${data.tokenValue}`
    setToken(bearer)
    setRefreshToken(data.refreshToken ?? null)
    roles.value = data.roles ?? []
    setUserInfo({
      id: data.userId,
      username: data.username,
      nickname: data.nickname,
      avatar: data.avatar
    })
  }

  async function loginByAccount(dto: LoginDTO) {
    saveLogin(await authApi.login(dto))
  }

  async function register(dto: RegisterDTO) {
    saveLogin(await authApi.register(dto))
  }

  async function fetchUserInfo() {
    const res = await authApi.getMe()
    setUserInfo(res)
    roles.value = (res.roles ?? []).map((r) => r.code ?? '').filter(Boolean)
    return res
  }

  async function fetchMenus() {
    menus.value = await menuApi.fetchMyMenus()
    return menus.value
  }

  async function fetchProfile() {
    profile.value = await userApi.getMyProfile()
    return profile.value
  }

  async function logout() {
    try {
      await authApi.logout({ skipErrorHandler: true })
    } finally {
      reset()
    }
  }

  function reset() {
    setToken(null)
    setRefreshToken(null)
    setUserInfo(null)
    roles.value = []
    menus.value = []
    profile.value = null
    clearToken()
  }

  return {
    token,
    refreshToken,
    userInfo,
    roles,
    menus,
    profile,
    setToken,
    setRefreshToken,
    setUserInfo,
    loginByAccount,
    register,
    fetchUserInfo,
    fetchMenus,
    fetchProfile,
    logout,
    reset
  }
})
