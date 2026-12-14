import api from './api.js'

export async function login(email, password) {
  const response = await api.post('/api/auth/login', {
    email,
    password,
  })

  return response.data
}