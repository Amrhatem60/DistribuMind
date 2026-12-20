import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect,useRef,useState } from 'react'
import { Link,useLocation,useSearchParams } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { previousDays } from '../modules/forecastPresentation'
import { riskModes,blankRisk,riskReference,scenarioTemplate,termsTemplate,addSupplier,removeSupplier,renameSupplier,stressVariant } from './riskInputs'
import './advancedProcurement.css'
import './riskPlanning.css'

const fmt=new Intl.NumberFormat('en-EG',{maximumFractionDigits:4})
const show=value=>value==null?'—':typeof value==='number'?fmt.format(value):String(value)
const percent=value=>value==null?'—':fmt.format(value*100)+'%'
function Field({label,name,value,change,type='number',required=true,disabled=false}){
  const {t:bt}=useI18n('biSuite')
  return <label>{bt(label)}<input type={type} name={name} step={type==='number'?'any':undefined} value={value??''} disabled={disabled} required={required&&!disabled} onChange={event=>change(event.target.value===''?null:type==='number'?Number(event.target.value):event.target.value)}/></label>
}
function MetricStrip({items}){
  const {t:bt}=useI18n('biSuite')
  return <dl className="ap-kpis">{items.map(([label,value])=><div key={label}><dt>{bt(label)}</dt><dd>{value}</dd></div>)}</dl>}
function Outcomes({title,result}){
  const {t,number,percent:formatPercent}=useI18n('analytics')
  const show=value=>number(value,{maximumFractionDigits:4})
  const percent=value=>formatPercent(value,{maximumFractionDigits:4})
  if(!result)return null
  return <section className="ap-block"><h3>{t(title)}</h3><MetricStrip items={[["Worst modeled shortage",show(result.worstUnmet)],["Worst modeled spend (EGP)",show(result.worstCost)],...(result.exact?[["Expected demand",show(result.exact.expectedDemand)],["Expected unmet demand",show(result.exact.expectedUnmet)],["Shortage probability",percent(result.exact.shortageProbability)],["Budget excess probability",percent(result.exact.budgetProbability)],["Capacity excess probability",percent(result.exact.capacityProbability)],["Expected modeled contribution (EGP)",show(result.exact.expectedContribution)]]:[])]}/>
    <div className="table-scroll" role="region" aria-label={t(title)} tabIndex={0}><table className="data-table"><thead><tr>{['Scenario','Probability','Demand','On-time arrival','Recourse','Unmet demand','Spend (EGP)','Contribution (EGP)','Exposure'].map(key=><th key={key}>{t(key)}</th>)}</tr></thead><tbody>{result.outcomes.map(row=><tr key={row.scenario}><td>{row.scenario}</td><td>{percent(row.probability)}</td><td>{show(row.demand)}</td><td>{show(row.arrived)}</td><td>{show(row.recourse)}</td><td>{show(row.unmet)}</td><td>{show(row.cost)}</td><td>{show(row.contribution)}</td><td>{[row.exceedsBudget&&'Budget',row.exceedsStorage&&'Storage',row.exceedsSupply&&'Supply',row.lateOrder&&'Late arrival',!row.demandCovered&&'Shortage'].filter(Boolean).map(value=>t(value)).join(', ')||t('Within modeled limits')}</td></tr>)}</tbody></table></div>
    <div className="ap-inventory-bars risk-shortage-bars">{result.outcomes.map(row=><div key={row.scenario}><span><bdi>{row.scenario}</bdi> {t('Shortage')}</span><progress aria-label={row.scenario+' '+t('Shortage')} max={Math.max(1,...result.outcomes.map(x=>x.demand))} value={row.unmet}/><b data-shortage={row.unmet>0}>{show(row.unmet)}</b></div>)}</div>
  </section>
}
function Histogram({summary,title,shortage=false}){
  const {t,number}=useI18n('analytics')
  const show=value=>number(value,{maximumFractionDigits:4})
  const max=Math.max(1,...summary.histogram.map(row=>row.count))
  return <section className="ap-block"><h3>{t(title)}</h3><MetricStrip items={[["Expected",show(summary.mean)],["Median",show(summary.median)],["Standard deviation",show(summary.standardDeviation)],["5th percentile",show(summary.p05)],["95th percentile",show(summary.p95)]]}/><div className={`risk-histogram${shortage?' risk-shortage-histogram':''}`} role="img" aria-label={t(title)}>{summary.histogram.map((row,i)=><div key={i} title={`${show(row.lower)} ${t('to')} ${show(row.upper)}: ${number(row.count)} ${t('draws')}`}><span>{number(row.count)}</span><i style={{height:row.count/max*100+'%'}}/><small>{row.lower===row.upper?show(row.lower):`${show(row.lower)}-${show(row.upper)}`}</small></div>)}</div></section>
}
export function RiskResult({response,mode}){
  const {t:bt}=useI18n('biSuite')
  if(!response)return null
  const result=response.optimization??response.simulation??response.stress??response
  const simulation=mode==='simulate'
  const forecast= response.forecast
  const evaluated=forecast?.result.models?.find(model=>model.name===forecast.result.selectedModel)
  return <section className="panel ap-results risk-results"><h2>{bt("Risk assessment")}</h2>
    {response.forecast&&<p className="ap-notice">{bt("Forecast:")+" "}{response.forecast.product.name} | {bt(response.forecast.result.status)} | {bt(response.forecast.result.confidence)} | {bt(response.forecast.result.selectedModel||'Unavailable')} | {show(response.forecast.result.total)} {response.forecast.product.unit}. {response.forecast.limitations.map(note=>bt(note)).join(' ')}</p>}
    {forecast&&<details className="ap-block" open><summary>{bt("Forecast evidence and data quality")}</summary><p>{forecast.target} | {forecast.product.unit} | {forecast.warehouses.map(w=>w.name).join(', ')}{" "+bt("| stock as of")+" "}{forecast.stockAsOf}</p><p>{bt("Fitted history")+" "}{forecast.result.fitFrom||bt("Unavailable")}{" "+bt("to")+" "}{forecast.result.fitThrough||bt("Unavailable")}{" "+bt("| Forecast")+" "}{forecast.result.forecast?.[0]?.date||bt("Unavailable")}{" "+bt("to")+" "}{forecast.result.forecast?.at(-1)?.through||bt("Unavailable")}</p><p>{bt("Observed days")+" "}{show(forecast.quality.observedDays)}{" "+bt("| Missing days")+" "}{show(forecast.quality.missingDays)}{evaluated&&<>{" "+bt("| MAE")+" "}{show(evaluated.mae)}{" "+bt("| RMSE")+" "}{show(evaluated.rmse)}{" "+bt("| WAPE")+" "}{show(evaluated.wape)}%</>}</p></details>}
    {response.eligible===false?<p role="status">{bt("A current evaluated forecast is unavailable. No risk recommendation was calculated.")}</p>:
      simulation?<><p className="ap-status">{bt("Conditional simulation |")+" "}{show(result.count)}{" "+bt("draws | seed")+" "}{result.seed}</p><MetricStrip items={[["Simulated shortage probability",percent(result.shortageProbability)],["Budget excess probability",percent(result.budgetProbability)],["Capacity excess probability",percent(result.capacityProbability)],["Exact shortage probability",percent(result.exact?.shortageProbability)]]}/><Histogram title={bt("Demand distribution")} summary={result.demand}/><Histogram title={bt("Spend distribution (EGP)")} summary={result.cost}/><Histogram title={bt("Unmet demand distribution")} summary={result.unmet} shortage/><Histogram title={bt("Modeled contribution distribution (EGP)")} summary={result.contribution}/></>:
      result.solver?<><p className="ap-status" role="status">{bt(result.solver.status)} | {bt(result.solver.message)}</p>{result.solver.objective!=null&&<><MetricStrip items={[[mode==='robust'?'Worst-case objective (EGP)':'Expected economic cost (EGP)',show(result.solver.objective)],["Base-case cost of protection (EGP)",show(result.baseProtectionCost)]]}/><h3>{bt("Shared purchase recommendation")}</h3><MetricStrip items={Object.entries(result.orders).map(([name,quantity])=>[name,show(quantity)])}/><Outcomes title={bt("Recommended plan under every scenario")} result={result.assessment}/></>}<Outcomes title={bt("Comparable fixed baseline")} result={result.baseline}/></>:<Outcomes title={bt("Fixed plan scenario outcomes")} result={result}/>}
    {response.plan&&<p className="ap-notice">{bt("Revalidated available stock:")+" "}{show(response.plan.openingAvailable)} {response.plan.unit}{bt(". Effective demand covers known unreserved commitments where applicable.")}</p>}
    <ul>{result.assumptions?.map(note=><li key={note}>{bt(note)}</li>)}</ul>
  </section>
}
export function RiskPlanningPage(){
  const {t:bt}=useI18n('biSuite')
  const [params]=useSearchParams();const context=useLocation().state?.riskContext
  const initial=Object.hasOwn(riskModes,params.get('risk'))?params.get('risk'):'stress'
  const [mode,setMode]=useState(initial),[plan,setPlan]=useState(()=>context?.plan||blankRisk()),[source,setSource]=useState(params.get('forecast')==='true'?'FORECAST':params.get('productId')?'ERP':'MANUAL')
  const [product,setProduct]=useState(params.get('productId')||''),[site,setSite]=useState(params.get('warehouseId')||''),[options,setOptions]=useState(null),[evidence,setEvidence]=useState(null)
  const [factors,setFactors]=useState(()=>Array(context?.plan?.scenarios?.length||1).fill(1)),[count,setCount]=useState(10000),[seed,setSeed]=useState(42),[result,setResult]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false),[synthetic,setSynthetic]=useState(false),[advanced,setAdvanced]=useState(false),[raw,setRaw]=useState(''),[forecastNotice,setForecastNotice]=useState('')
  const request=useRef(null)
  useEffect(()=>{const c=new AbortController();apiRequest('/inventory/forecast/options',{signal:c.signal}).then(x=>{if(!c.signal.aborted)setOptions(x)}).catch(()=>{});return()=>{c.abort();request.current?.abort()}},[])
  function clear(){request.current?.abort();setResult(null);setError('');setBusy(false)}
  function update(next){clear();setPlan(next);setRaw(JSON.stringify(next,null,2))}
  function updateScenario(i,key,value){update({...plan,scenarios:plan.scenarios.map((row,j)=>i===j?{...row,[key]:value}:row)})}
  function switchMode(next){
    if(next===mode)return
    const carried=source==='FORECAST'&&!['stress','simulate'].includes(next)&&result?.eligible?result.plan:plan
    clear();setMode(next);setAdvanced(false)
    const current=carried??plan
    setPlan({...current,fixedOrders:['stress','simulate'].includes(next)?(current.fixedOrders??Object.fromEntries(current.suppliers.map(s=>[s.name,null]))):current.fixedOrders})
    if(source==='FORECAST'&&!['stress','simulate'].includes(next)){setSource('ERP');setEvidence(null);if(result?.forecast&&carried)setForecastNotice(`Forecast demand from ${result.forecast.result.selectedModel||'evaluated model'} through ${result.forecast.result.forecast?.at(-1)?.through||'the modeled horizon'} is carried as hypothetical scenario demand. Stock is revalidated; rerun forecast exposure to refresh the forecast.`)}
  }
  async function importStock(){
    clear();setEvidence(null);const c=new AbortController();request.current=c;setBusy(true)
    try{const data=await apiRequest('/optimization/procurement/context/'+product,{signal:c.signal});const row=data.stock.find(x=>x.id===site);if(row?.available==null)throw new Error('Available stock is unknown for this warehouse.');if(c.signal.aborted)return
      setEvidence({...data,selected:row});setSynthetic(false);update({...plan,unit:data.unit,integer:data.integer,openingAvailable:row.available})
    }catch(cause){if(!c.signal.aborted)setError(cause.message)}finally{if(!c.signal.aborted)setBusy(false)}
  }
  async function solve(event){
    event.preventDefault();clear();const c=new AbortController();request.current=c;setBusy(true)
    try{const input=advanced?JSON.parse(raw):plan;let payload=mode==='simulate'?{plan:input,count,seed}:input,path=mode
      if(source==='ERP'){if(!product||!site)throw new Error('Choose product and warehouse.');path='erp-'+mode;payload=mode==='simulate'?{productId:product,warehouseId:site,simulation:payload}:{productId:product,warehouseId:site,plan:input}}
      if(source==='FORECAST'){if(!['stress','simulate'].includes(mode)||!product||!site||!options?.latestHistoryDate)throw new Error('Choose source and a forecast-based exposure mode.');const to=options.latestHistoryDate;const horizon=input.scenarios[0].horizonDays;const f={forecast:{productId:product,warehouseId:site,from:previousDays(to,horizon===90?419:89),to,frequency:'DAILY',horizon},plan:input,demandFactors:factors};path='forecast-'+mode;payload=mode==='simulate'?{input:f,count,seed}:f}
      const answer=await apiRequest('/optimization/risk/'+path,{method:'POST',body:JSON.stringify(payload),signal:c.signal});if(!c.signal.aborted)setResult(answer)
    }catch(cause){if(!c.signal.aborted)setError(cause.message)}finally{if(!c.signal.aborted)setBusy(false)}
  }
  function scenarioAdd(){if(plan.scenarios.length>=8)return;update({...plan,scenarios:[...plan.scenarios,{...scenarioTemplate(),terms:Object.fromEntries(plan.suppliers.map(s=>[s.name,termsTemplate()]))}]});setFactors([...factors,1])}
  function scenarioRemove(i){update({...plan,scenarios:plan.scenarios.filter((_,j)=>i!==j)});setFactors(factors.filter((_,j)=>i!==j))}
  const fixed=['stress','simulate'].includes(mode)||plan.fixedOrders!=null
  const fields=[['demand','Demand'],['budget','Budget (EGP)'],['storage','Remaining lot storage (product units)'],['horizonDays','Horizon days'],['contributionPerServedUnit','Benefit per served unit before purchase cost (EGP)']]
  return <div className="page-enter ap-workspace risk-workspace"><header className="workspace-heading"><div><h1>{bt("Risk-aware business planning")}</h1><p>{bt("Evaluate purchasing and stock decisions under explicitly entered alternatives.")}</p></div><Link className="secondary-button" to="/operations-research">{bt("Decision Intelligence")}</Link></header>
    <nav className="decision-objectives">{Object.entries(riskModes).map(([key,label])=><button key={key} type="button" aria-pressed={mode===key} onClick={()=>switchMode(key)}>{bt(label)}</button>)}</nav>
    <form className="panel ap-form" onSubmit={solve}><div className="ap-block-heading"><h2>{bt(riskModes[mode])}</h2><button type="button" className="secondary-button" onClick={()=>{setSource('MANUAL');setEvidence(null);setForecastNotice('');setSynthetic(true);setFactors([1,1,1]);update(riskReference(mode))}}>{bt("Load synthetic reference")}</button></div>
      <div className="ap-context"><label>{bt("Data source")}<select value={source} onChange={e=>{clear();setSource(e.target.value);setEvidence(null);setForecastNotice('')}}><option value="MANUAL">{bt("Explicit assumptions")}</option><option value="ERP">{bt("Current authorized stock")}</option>{['stress','simulate'].includes(mode)&&<option value="FORECAST">{bt("Fresh evaluated forecast")}</option>}</select></label>
      {source!=='MANUAL'&&<><label>{bt("Product")}<select value={product} onChange={e=>{clear();setEvidence(null);setProduct(e.target.value)}}><option value="">{bt("Choose product")}</option>{options?.products.map(p=><option value={p.id} key={p.id}>{p.sku} | {p.name}</option>)}</select></label><label>{bt("Warehouse")}<select value={site} onChange={e=>{clear();setEvidence(null);setSite(e.target.value)}}><option value="">{bt("Choose warehouse")}</option>{options?.warehouses.map(w=><option key={w.id} value={w.id}>{w.name}</option>)}</select></label><button className="secondary-button" type="button" disabled={!site||!product||busy} onClick={importStock}>{bt("Read authorized stock")}</button></>}</div>
      {forecastNotice&&<p className="ap-notice">{bt(forecastNotice)}</p>}
      {evidence&&<p className="ap-notice">{evidence.sku} | {evidence.selected.name}{" "+bt("| available")+" "}{show(evidence.selected.available)} {evidence.unit}{bt(", confirmed unreserved")+" "}{show(evidence.selected.confirmedUnreserved)}{bt(". Revalidated on calculation.")}</p>}
      <p className="ap-note">{synthetic?bt('Synthetic reference.')+' ':context?bt(context.label||'Carried purchase-plan quantities are hypothetical.')+' ':''}{bt("All scenario probabilities are explicit assumptions. Confidence labels do not supply probabilities. Uncertain conditions are evaluated together in each scenario. Late orders consume modeled cost but do not cover demand.")}</p>
      <button type="button" className="secondary-button" onClick={()=>{clear();setRaw(JSON.stringify(plan,null,2));setAdvanced(!advanced)}}>{advanced?bt("Business input controls"):bt("Advanced Optimization")}</button>
      {advanced?<label>{bt("Validated scenario JSON")}<textarea value={raw} rows={18} onChange={e=>{clear();setRaw(e.target.value)}}/></label>:<>
        <div className="ap-fields"><Field name="unit" label="Product unit" type="text" value={plan.unit} change={v=>update({...plan,unit:v})}/><label className="ap-check"><input type="checkbox" checked={plan.integer} onChange={e=>update({...plan,integer:e.target.checked})}/>{bt("Whole-unit product")}</label><Field name="openingAvailable" label="Opening available stock" value={plan.openingAvailable} change={v=>update({...plan,openingAvailable:v})}/></div>
        <section className="ap-block"><div className="ap-block-heading"><h3>{bt("Supplier assumptions")}</h3><button type="button" className="secondary-button" disabled={plan.suppliers.length>=8} onClick={()=>update(addSupplier(plan))}>{bt("Add supplier")}</button></div>
          {plan.suppliers.map((s,i)=><div className="ap-row" key={i}><div className="ap-fields"><Field name="supplier" type="text" label="Supplier label" value={s.name} change={name=>{try{update(renameSupplier(plan,i,name??''))}catch(cause){clear();setError(cause.message)}}}/><label className="ap-check"><input type="checkbox" checked={s.eligible} onChange={e=>update({...plan,suppliers:plan.suppliers.map((r,j)=>j===i?{...r,eligible:e.target.checked}:r)})}/>{bt("Eligible for this plan")}</label>{[['minimum','Minimum order'],['multiple','Order multiple'],['fixedCost','Fixed ordering cost (EGP)']].map(([key,label])=><Field key={key} name={key} label={label} value={s[key]} change={v=>update({...plan,suppliers:plan.suppliers.map((r,j)=>i===j?{...r,[key]:v}:r)})}/>)}{fixed&&<Field name="fixedOrder" label="Fixed order quantity" value={plan.fixedOrders?.[s.name]} change={v=>update({...plan,fixedOrders:{...plan.fixedOrders,[s.name]:v}})}/>}</div><button type="button" className="secondary-button" onClick={()=>update(removeSupplier(plan,i))}>{bt("Remove supplier")}</button></div>)}
          {!['stress','simulate'].includes(mode)&&<label className="ap-check"><input type="checkbox" checked={plan.fixedOrders!=null} onChange={e=>update({...plan,fixedOrders:e.target.checked?Object.fromEntries(plan.suppliers.map(s=>[s.name,null])):null})}/>{bt("Supply my own baseline order quantities")}</label>}
        </section>
        <section className="ap-block"><div className="ap-block-heading"><h3>{bt("Alternative conditions")}</h3><button type="button" className="secondary-button" disabled={plan.scenarios.length>=8} onClick={scenarioAdd}>{bt("Add scenario")}</button></div>
          {['stress','robust'].includes(mode)&&source!=='FORECAST'&&<div className="risk-stress-actions">{[['demand','Demand +20%'],['price','Supplier +15%'],['lead','Lead +7 days'],['transport','Transport +25%'],['capacity','Capacity -20%'],['combined','Combined adverse']].map(([key,label])=><button type="button" className="secondary-button" key={key} onClick={()=>{try{update(stressVariant(plan,key))}catch(cause){setError(cause.message)}}}>{bt(label)}</button>)}</div>}
          {plan.scenarios.map((row,i)=><div className="ap-row" key={i}><div className="ap-block-heading"><h3>{i===0?bt('Base scenario'):bt('Alternative {index}',{index:i})}</h3>{plan.scenarios.length>1&&<button type="button" className="secondary-button" onClick={()=>scenarioRemove(i)}>{bt("Remove scenario")}</button>}</div><div className="ap-fields"><Field label="Scenario name" name="scenarioName" type="text" value={row.name} change={v=>updateScenario(i,'name',v)}/><Field label="Probability (0 to 1)" name="probability" value={row.probability} required={['simulate','stochastic'].includes(mode)} change={v=>updateScenario(i,'probability',v)}/>{source==='FORECAST'&&<Field name="demandFactor" label="Forecast demand multiplier" value={factors[i]} change={v=>{clear();setFactors(factors.map((x,j)=>i===j?v:x))}}/>}{fields.filter(([key])=>source!=='FORECAST'||key!=='demand').map(([key,label])=><Field key={key} name={key} label={label} value={row[key]} change={v=>updateScenario(i,key,v)}/>)}{mode==='stochastic'&&[['recourseCapacity','Emergency purchase limit'],['recoursePrice','Emergency unit cost (EGP)'],['maximumUnmet','Maximum permitted unmet demand'],['shortagePenalty','Penalty per unmet unit (EGP)']].map(([key,label])=><Field key={key} name={key} label={label} value={row[key]} change={v=>updateScenario(i,key,v)}/>)}</div>
            {plan.suppliers.map(s=><div key={s.name} className="ap-block"><h4>{s.name}{" "+bt("terms")}</h4><div className="ap-fields">{[['price','Unit price (EGP)'],['transportPerUnit','Transport per unit (EGP)'],['capacity','Available supply'],['leadDays','Lead time days']].map(([key,label])=><Field key={key} name={key} label={label} value={row.terms[s.name]?.[key]} change={v=>updateScenario(i,'terms',{...row.terms,[s.name]:{...row.terms[s.name],[key]:v}})}/>)}</div></div>)}
          </div>)}
        </section>
      </>}
      {mode==='simulate'&&<div className="ap-fields"><Field name="count" label="Simulation draws (100 to 20,000)" value={count} change={v=>{clear();setCount(v)}}/><Field name="seed" label="Random seed" value={seed} change={v=>{clear();setSeed(v)}}/></div>}
      <button type="submit" className="primary-button" disabled={busy}>{bt(busy?'Evaluating...':'Calculate risk assessment')}</button>
    </form>{error&&<p role="alert" className="module-error">{bt(error)}</p>}<RiskResult response={result} mode={mode}/></div>
}
