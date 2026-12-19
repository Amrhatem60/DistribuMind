export function observeDashboardRequest(request, publish) {
  const controller = new AbortController()
  publish({ status: 'loading' })
  request(controller.signal).then(
    data => {
      if (!controller.signal.aborted) publish({ status: data == null ? 'empty' : 'ready', data })
    },
    error => {
      if (!controller.signal.aborted) publish({ status: 'failed', error: error.message })
    }
  )
  return () => controller.abort()
}

export function fillReportingDates(rows, keys, from, to) {
  if (!rows?.length) return []
  const byDate = new Map(rows.map(row => [row.date,row]))
  const result = []
  const day = new Date(`${from}T00:00:00Z`)
  const end = Date.parse(`${to}T00:00:00Z`)
  while (day.getTime() <= end) {
    const date = day.toISOString().slice(0,10)
    const observed = byDate.get(date)
    result.push(Object.fromEntries([['date',date],...keys.map(key => [key,observed ? observed[key] ?? null : 0])]))
    day.setUTCDate(day.getUTCDate() + 1)
  }
  return result
}
