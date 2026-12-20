import { Link, useOutletContext } from 'react-router-dom'
import { ArrowUpRight, Boxes, Calculator, ChartNoAxesCombined, ShoppingCart, Truck, ShieldCheck } from 'lucide-react'
import { useI18n } from '../../i18n/LocaleProvider'
import { managesDecisions, mayForecast, hasAnyRole } from '../../services/capabilities'
import './optimization.css'

export function DecisionCenter() {
  const { t } = useI18n('biSuite')
  const roles = useOutletContext()?.roles || []
  const specialist = hasAnyRole(roles, ['MANAGER','ADMIN','SUPER_ADMIN'])
  const manager = managesDecisions(roles)
  const cards = [
    { icon: ShoppingCart, title: 'Smart purchasing recommendation', description: 'Review demand, stock, open commitments and order costs before preparing a purchase.', to: '/demand-planning', action: 'Review purchasing needs', visible: mayForecast(roles), secondary: manager ? ['/operations-research?procurement=eoq','Compare purchase quantities'] : null },
    { icon: Boxes, title: 'Suggested stock redistribution', description: 'Review stock by warehouse and compare feasible transfers using authorized quantities.', to: '/inventory', action: 'Review inventory', visible: hasAnyRole(roles,['ADMIN','MANAGER','SUPER_ADMIN','PURCHASING','WAREHOUSE','FINANCE']), secondary: manager ? ['/operations-research?procurement=rebalance','Compare redistribution options'] : null },
    { icon: Truck, title: 'Delivery load recommendation', description: 'Compare distribution costs, available stock and required quantities before dispatch.', to: '/operations-research?type=TRANSPORTATION', action: 'Compare distribution costs', visible: specialist, secondary: manager ? ['/operations-research?resource=load','Plan delivery loads'] : null },
    { icon: ChartNoAxesCombined, title: 'Product mix and capacity planning', description: 'Evaluate achievable contribution and capacity using explicit resource limits.', to: '/operations-research?resource=capacity', action: 'Plan capacity', visible: manager, secondary: ['/operations-research?type=LINEAR','Compare product mix'] },
    { icon: ShieldCheck, title: 'Risk-aware purchasing', description: 'Compare procurement plans under uncertainty before approving a commitment.', to: '/operations-research?risk=stress', action: 'Assess purchasing risk', visible: manager, secondary: ['/what-if','Compare business scenarios'] },
    { icon: ChartNoAxesCombined, title: 'Review financial performance', description: 'Review recorded revenue, cost and contribution before evaluating proposed changes.', to: '/profitability', action: 'Review profitability', visible: hasAnyRole(roles,['MANAGER','SUPER_ADMIN','FINANCE']) },
  ].filter(card => card.visible)
  return <div className="page-enter or-workspace decision-center">
    <header className="workspace-heading"><div><h1>{t('Decision & Optimization Center')}</h1><p>{t('Choose a business decision to review evidence and compare feasible recommendations.')}</p></div>
      {specialist && <Link className="secondary-button" to="/operations-research"><Calculator size={16}/>{t('Advanced Optimization')}</Link>}
    </header>
    <p className="or-note">{t('Recommendations are advisory. Confirm quantities, costs and approvals in the relevant ERP workflow.')}</p>
    <div className="decision-center-grid">{cards.map(({icon:Icon,title,description,to,action,secondary})=><section className="panel decision-center-card" key={title}>
      <Icon size={24} aria-hidden="true"/><h2>{t(title)}</h2><p>{t(description)}</p>
      <Link className="primary-button" to={to}>{t(action)}<ArrowUpRight size={15} aria-hidden="true"/></Link>
      {secondary&&<Link className="secondary-button" to={secondary[0]}>{t(secondary[1])}</Link>}
    </section>)}</div>
  </div>
}
