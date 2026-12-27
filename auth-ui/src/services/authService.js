import api from './api.js'

export async function register(name, email, password) {
  const response = await api.post('/api/auth/register', {
    name,
    email,
    password,
  })

  return response.data
}

export async function login(email, password) {
  const response = await api.post('/api/auth/login', {
    email,
    password,
  })

  return response.data
}

export async function getProfile() {
  const response = await api.get('/api/auth/profile')

  return response.data
}

export async function forgotPassword(email) {
  const response = await api.post('/api/auth/forgot-password', {
    email,
  })

  return response.data
}

export async function resetPassword(token, newPassword, confirmPassword) {
  const response = await api.post('/api/auth/reset-password', {
    token,
    newPassword,
    confirmPassword,
  })

  return response.data
}

export async function logout(refreshToken) {
  await api.post('/api/auth/logout', { refreshToken })
}