export const ForecastEndpoint = '/inventory/forecast'

export function previousDays(date, days) {
  const result = new Date(`${date}T12:00:00Z`)
  result.setUTCDate(result.getUTCDate() - days)
  return result.toISOString().slice(0, 10)
}

export function forecastInput(form) {
  if (!form.productId || !form.from || !form.to || form.from > form.to ||
      form.from < previousDays(form.to, 729)) {
    throw new Error('Choose a product and an ordered history of up to 730 days.')
  }
  if (Boolean(form.orderingCost) !== Boolean(form.holdingCost)) {
    throw new Error('Enter both EOQ costs or leave both blank.')
  }
  if (form.serviceLevel && !form.leadTimeDays) {
    throw new Error('Enter lead time before setting a service level.')
  }
  const optionalNumber = key => form[key] === '' ? null : Number(form[key])
  return {
    productId: form.productId, warehouseId: form.warehouseId || null, from: form.from, to: form.to,
    frequency: form.frequency, horizon: Number(form.horizon),
    leadTimeDays: optionalNumber('leadTimeDays'), serviceLevel: optionalNumber('serviceLevel'),
    orderingCost: optionalNumber('orderingCost'), holdingCost: optionalNumber('holdingCost'),
  }
}

export function forecastChart(history, future) {
  return [
    ...history.map(point => ({ date: point.date, actual: point.quantity })),
    ...future.map(point => ({ date: point.date, predicted: point.quantity })),
  ]
}

export function coverageMonths(days) {
  const months = new Map()
  for (const day of days) {
    const date = day.date.slice(0, 7)
    if (!months.has(date)) months.set(date, { date, issues: 0, zero: 0, missing: 0, depleted: 0, unverified: 0 })
    const month = months.get(date)
    month[!day.observed ? 'missing' : day.zeroIssues ? 'zero' : 'issues']++
    if (day.depleted) month.depleted++
    if (day.depletionUnverified) month.unverified++
  }
  return [...months.values()]
}

