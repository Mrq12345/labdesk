export async function labRequest(path, data, headers = {}, token = null) {
  const method = data === undefined ? 'GET' : 'POST'
  const resp = await fetch('/api' + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: data === undefined ? undefined : JSON.stringify(data),
  })
  const val = await resp.json().catch(() => ({}))
  if (!resp.ok) {
    const err = new Error(val.message || `请求失败（${resp.status}）`)
    err.status = resp.status
    throw err
  }
  return val
}
