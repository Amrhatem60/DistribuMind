export const hasAnyRole = (roles, allowed) => allowed.some(role => roles.includes(role))
export const managesDecisions = roles => hasAnyRole(roles, ['MANAGER', 'SUPER_ADMIN'])
export const mayForecast = roles => hasAnyRole(roles, ['MANAGER', 'SUPER_ADMIN', 'PURCHASING', 'WAREHOUSE'])
export const mayUseAssistant = roles => hasAnyRole(roles, ['SUPER_ADMIN', 'ADMIN', 'MANAGER', 'WAREHOUSE', 'PURCHASING', 'FINANCE'])
