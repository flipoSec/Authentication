import api from './api.js'

export async function getAdminDashboard() {
  const response = await api.get('/api/admin/dashboard', {
    responseType: 'text',
  })

  return response.data
}

export async function getAdminUsers() {
  const response = await api.get('/api/admin/users')

  return response.data
}

export async function getAdminUser(id) {
  const response = await api.get(`/api/admin/users/${id}`)

  return response.data
}

export async function updateAdminUser(id, user) {
  const response = await api.put(`/api/admin/users/${id}`, user)

  return response.data
}

export async function deleteAdminUser(id) {
  await api.delete(`/api/admin/users/${id}`)
}
