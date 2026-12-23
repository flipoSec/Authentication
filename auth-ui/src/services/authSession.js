const STORAGE_KEY = 'auth.tokens'
const STORAGE_LOCATIONS = ['local', 'session']

let authTokens = null
let activeStorageLocation = null
let isRestoring = true
const listeners = new Set()
let sessionSnapshot = { tokens: authTokens, isRestoring }

function getStorage(location) {
  if (typeof window === 'undefined') {
    return null
  }

  try {
    return location === 'local' ? window.localStorage : window.sessionStorage
  } catch (error) {
    console.error(`Unable to access ${location} storage.`, error)
    return null
  }
}

function notifyListeners() {
  sessionSnapshot = { tokens: authTokens, isRestoring }
  listeners.forEach((listener) => listener())
}

function removeStoredTokens(location) {
  const storage = getStorage(location)

  if (!storage) {
    return
  }

  try {
    storage.removeItem(STORAGE_KEY)
  } catch (error) {
    console.error(`Unable to clear authentication tokens from ${location} storage.`, error)
  }
}

function clearStoredTokens() {
  STORAGE_LOCATIONS.forEach(removeStoredTokens)
}

function readStoredTokens(location) {
  const storage = getStorage(location)

  if (!storage) {
    return null
  }

  let serializedTokens

  try {
    serializedTokens = storage.getItem(STORAGE_KEY)
  } catch (error) {
    console.error(`Unable to read authentication tokens from ${location} storage.`, error)
    return null
  }

  if (serializedTokens === null) {
    return null
  }

  try {
    const storedTokens = JSON.parse(serializedTokens)

    if (
      typeof storedTokens.token === 'string' &&
      storedTokens.token &&
      typeof storedTokens.refreshToken === 'string' &&
      storedTokens.refreshToken
    ) {
      return {
        token: storedTokens.token,
        refreshToken: storedTokens.refreshToken,
      }
    }
  } catch {
    removeStoredTokens(location)
    return null
  }

  removeStoredTokens(location)
  return null
}

function validateTokens(tokens) {
  if (
    typeof tokens?.token !== 'string' ||
    !tokens.token ||
    typeof tokens.refreshToken !== 'string' ||
    !tokens.refreshToken
  ) {
    throw new Error('The server returned an invalid authentication response.')
  }

  return {
    token: tokens.token,
    refreshToken: tokens.refreshToken,
  }
}

function writeStoredTokens(location, tokens) {
  const storage = getStorage(location)

  if (!storage) {
    throw new Error(`Browser ${location} storage is unavailable.`)
  }

  try {
    storage.setItem(STORAGE_KEY, JSON.stringify(tokens))
  } catch (error) {
    throw new Error(`Unable to save authentication tokens in ${location} storage.`, {
      cause: error,
    })
  }
}

export function getAuthTokens() {
  return authTokens
}

export function getAccessToken() {
  return authTokens?.token ?? null
}

export function subscribeToAuthSession(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function getAuthSessionSnapshot() {
  return sessionSnapshot
}

export function restoreAuthTokens() {
  const localTokens = readStoredTokens('local')
  const sessionTokens = readStoredTokens('session')
  const restoredTokens = localTokens || sessionTokens

  activeStorageLocation = localTokens ? 'local' : sessionTokens ? 'session' : null

  if (activeStorageLocation) {
    const otherLocation = activeStorageLocation === 'local' ? 'session' : 'local'
    removeStoredTokens(otherLocation)
  }

  authTokens = restoredTokens
  isRestoring = false
  notifyListeners()
  return authTokens
}

export function saveAuthTokens(tokens, rememberMe) {
  const validatedTokens = validateTokens(tokens)
  const storageLocation = rememberMe ? 'local' : 'session'

  authTokens = null
  activeStorageLocation = null
  notifyListeners()
  clearStoredTokens()

  writeStoredTokens(storageLocation, validatedTokens)

  authTokens = validatedTokens
  activeStorageLocation = storageLocation
  notifyListeners()
}

export function replaceAuthTokens(tokens) {
  const validatedTokens = validateTokens(tokens)

  if (!activeStorageLocation) {
    throw new Error('There is no stored authentication session to update.')
  }

  const otherLocation = activeStorageLocation === 'local' ? 'session' : 'local'
  removeStoredTokens(otherLocation)
  writeStoredTokens(activeStorageLocation, validatedTokens)

  authTokens = validatedTokens
  notifyListeners()
  return authTokens
}

export function clearAuthTokens() {
  authTokens = null
  activeStorageLocation = null
  clearStoredTokens()
  notifyListeners()
}
