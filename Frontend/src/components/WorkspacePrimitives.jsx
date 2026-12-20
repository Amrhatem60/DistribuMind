import { useI18n } from '../i18n/LocaleProvider'
import { Activity, CheckCircle2, CircleDashed, MapPin, Truck, X } from 'lucide-react'

export function StatStrip({ items }) {
  const {t,number}=useI18n()
  return <div className="stat-strip">{items.map(([label,value,description])=><div className="panel" key={label}>
    <span>{t(label)}</span><strong>{typeof value==='number'?number(value):value ?? '—'}</strong>{description&&<small>{description}</small>}</div>)}</div>
}

export function WorkflowBadge({ value }) {
  const {status}=useI18n()
  const normalized = String(value || '').toUpperCase()
  const tone = ['ACTIVE','PAID','POSTED','COMPLETE','COMPLETED','DELIVERED','FULFILLED','APPROVED','RECEIVED'].includes(normalized)
    ? 'success' : ['FAILED','VOID','CANCELLED','REJECTED','INACTIVE','OVERDUE'].includes(normalized) ? 'danger' : 'warning'
  return <span className={`badge ${tone}`}>{status(normalized)}</span>
}

export function RouteOverview({ plan, canUpdate, onUpdate }) {
  const {t,number}=useI18n()
  const done=plan.stops.filter(stop=>stop.status!=='PENDING').length
  const capacityKnown=plan.capacityUnit?.toLowerCase()==='kg'&&plan.capacity>0&&plan.stops.length>0&&plan.stops.every(stop=>stop.loadKg!=null)
  const load=capacityKnown?plan.stops.reduce((total,stop)=>total+Number(stop.loadKg),0):null
  return <section className="route-overview">
    <header><div className="route-mark"><Truck size={20}/></div><div><h3>{t('Route stops')}</h3><p>{t('Schematic route · ordered stops and saved delivery addresses')}</p></div><WorkflowBadge value={plan.status}/></header>
    <StatStrip items={[[ 'Driver',plan.driverName ],[ 'Vehicle',plan.registration ],[ 'Planned load',capacityKnown?`${number(load)} / ${number(plan.capacity)} kg`:t('Unavailable') ]]}/>
    <label className="route-progress">{t('Stops processed')}<strong>{t('{done} of {total}',{done:number(done),total:number(plan.stops.length)})}</strong><progress max={plan.stops.length||1} value={done}/></label>
    <ol className="route-stops">{plan.stops.map(stop=><li key={stop.id}>
      <span className="route-number">{number(stop.sequence)}</span><div><strong><MapPin size={15}/>{stop.address||t('Address unavailable')}</strong><small>{stop.loadKg == null?t('Load unknown'):`${stop.loadKg} kg`}{stop.proofReference&&` · ${stop.proofReference}`}</small>
        {canUpdate&&plan.status==='DISPATCHED'&&stop.status==='PENDING'&&<button type="button" className="secondary-button small-button" onClick={()=>onUpdate(stop)}>{t('Update stop')}</button>}</div><WorkflowBadge value={stop.status}/>
    </li>)}</ol>
    {!plan.stops.length&&<p>{t('No stops have been assigned.')}</p>}
  </section>
}

export function MetricComparison({ items }) {
  const {t,number,unit}=useI18n()
  if (!items?.length) return null
  return <div className="metric-comparison">
    {items.map(item=>{
      const baseline=Number(item.baselineValue), proposed=Number(item.proposedValue)
      const max=Math.max(Math.abs(baseline),Math.abs(proposed),1)
      return <section className="panel" key={item.name}><header><Activity size={17}/><h3>{t(item.name)}</h3></header>
        {[['Baseline',item.baselineValue],['Proposed',item.proposedValue]].map(([label,value])=><div key={label} className="compare-row"><span>{t(label)}</span><strong>{value==null?t('Unavailable'):`${number(value)} ${unit(item.unit)}`}</strong><div aria-hidden="true"><i style={{width:`${Math.abs(Number(value))/max*100}%`}}/></div></div>)}
      </section>
    })}
  </div>
}

export function ProgressLabel({ value, total }) {
  const {number}=useI18n()
  const Icon = total>0 && value===total ? CheckCircle2 : CircleDashed
  return <span className="inline-progress"><Icon size={15}/>{number(value)} / {number(total)}</span>
}
export function ResponseSource({ source, simulated }) {
  const {t}=useI18n()
  const label = { simulated: 'Simulated AI', claude: 'Claude', local: 'Local ERP response' }[source]
    ?? (simulated ? 'Simulated AI' : 'Source unavailable')
  return <span className="chat-mode">{t(label)}</span>
}

export function WorkspaceToast({ message, onDismiss }) {
  const {t,error}=useI18n()
  if (!message) return null
  return <aside className="workspace-toast">
    <CheckCircle2 size={18} aria-hidden="true"/>
    <p role="status">{error(message)}</p>
    <button type="button" className="icon-button" aria-label={t('Dismiss notification')} onClick={onDismiss}><X size={16}/></button>
  </aside>
}

