import { useI18n } from '../../i18n/LocaleProvider'
import ReceiptIntegrityDialog from './ReceiptIntegrityDialog'
import WarehouseAssignmentsDialog from './WarehouseAssignmentsDialog'
import ReceivingPlanDialog from './ReceivingPlanDialog'
import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react'
import { Plus, Search, X, Check, RefreshCw, Pencil, UserCheck, UserX } from 'lucide-react'
import { Link, useOutletContext, useSearchParams } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { ResponseSource, StatStrip, WorkspaceToast } from '../../components/WorkspacePrimitives'
import { ProcurementDialog, procurementActions } from './ProcurementDialog'
import { MasterRecordDetails } from './MasterRecordDetails'
const DemandForecasting = lazy(() => import('./DemandForecastingDevelopment'))

const DemandComparison = lazy(() => import('../dashboard/AnalyticsCharts')
  .then(module => ({ default: module.DemandComparison })))

const descriptions={
 products:'Manage the product catalogue, units, categories and selling information.',units:'Define the base units used to count or measure stock.',categories:'Organize products into clear categories.',suppliers:'Keep supplier information and purchasing relationships organized.',customers:'Manage business customers and credit information.',warehouses:'Track warehouse locations and operational details.',
 'purchase-orders':'Create and monitor purchase orders sent to suppliers.','goods-receipts':'Record goods received against purchase orders.',inventory:'Review stock balances recorded by the inventory ledger.','price-lists':'Maintain wholesale pricing for your customers.','sales-orders':'Create customer orders and monitor their progress.',fulfilment:'Review order picking, packing and fulfilment status.',invoices:'Track issued invoices, due dates and balances.',payments:'Record incoming payments and allocate them to invoices.',deliveries:'Coordinate delivery plans, stops and delivery status.',vehicles:'Manage vehicles assigned to distribution operations.',returns:'Review return requests, inspections and dispositions.','demand-planning':'Review historical demand signals and suggested replenishment.',profitability:'Understand revenue, cost and gross margin performance.','what-if':'Compare business scenarios using documented assumptions.',users:'Manage application users and their account status.',roles:'Review role definitions and access levels.','audit-log':'Review important actions recorded across the system.'
}

const makeField=(name,label,type='text',required=false,options=null,multiple=false)=>({name,label,type,required,options,multiple})
const resources={
 products:{path:'/products',paged:true,searchable:true,columns:[['name','Product'],['sku','SKU'],['categoryName','Category'],['unitName','Unit'],['description','Description'],['status','Status']],create:{fields:[makeField('name','Product name','text',true),makeField('sku','SKU','text',true),makeField('description','Description','textarea'),makeField('categoryId','Category','select',true,'categories'),makeField('unitId','Unit','select',true,'units'),makeField('weight','Weight per base unit (kg)','number'),makeField('volume','Volume per base unit (m³)','number'),makeField('dispatchDimensionsVerified','I verified both measurements in these units','checkbox')]}},
 units:{path:'/units',columns:[['code','Code'],['name','Unit'],['allowsDecimal','Decimal quantities']],create:{fields:[makeField('code','Code','text',true),makeField('name','Name','text',true),makeField('allowsDecimal','Allow fractional quantities','checkbox')]}},
 categories:{path:'/categories',columns:[['name','Category'],['description','Description'],['active','Status']],create:{fields:[makeField('name','Category name','text',true),makeField('description','Description'),makeField('parentId','Parent category','select',false,'categories')]}},
 suppliers:{path:'/suppliers',paged:true,searchable:true,columns:[['name','Supplier'],['contactPerson','Contact'],['email','Email'],['phone','Phone'],['active','Status']],create:{fields:[makeField('name','Supplier name','text',true),makeField('contactPerson','Contact person'),makeField('email','Email','email'),makeField('phone','Phone'),makeField('address','Address'),makeField('taxNumber','Tax number')]}},
 customers:{path:'/customers',paged:true,searchable:true,columns:[['code','Code'],['name','Customer'],['contactName','Contact'],['email','Email'],['creditLimit','Credit limit'],['active','Status']],create:{fields:[makeField('code','Customer code','text',true),makeField('name','Customer name','text',true),makeField('contactName','Contact'),makeField('phone','Phone'),makeField('email','Email','email'),makeField('address','Address'),makeField('creditLimit','Credit limit','number',true),makeField('paymentTermsDays','Payment terms (days)','number',true)]}},
 warehouses:{path:'/warehouses',columns:[['code','Code'],['name','Warehouse'],['address','Address'],['city','City'],['active','Status']],create:{fields:[makeField('code','Warehouse code','text',true),makeField('name','Warehouse name','text',true),makeField('address','Address','text',true),makeField('city','City'),makeField('description','Description')]}},
 'purchase-orders':{path:'/purchase-orders',paged:true,columns:[['poNumber','PO number'],['supplierName','Supplier'],['orderDate','Order date'],['subtotal','Subtotal'],['status','Status']]},
 'goods-receipts':{path:'/goods-receipts',paged:true,columns:[['receiptNumber','Receipt number'],['poNumber','Purchase order'],['receivedDate','Received date'],['status','Status']]},
 vehicles:{path:'/vehicles',columns:[['registrationNumber','Registration'],['capacity','Weight capacity'],['capacityUnit','Weight unit'],['volumeCapacityM3','Volume capacity (m³)'],['active','Status']],create:{fields:[makeField('registrationNumber','Registration number','text',true),makeField('capacity','Weight capacity','number',true),makeField('capacityUnit','Weight unit (kg for dispatch)','text',true),makeField('volumeCapacityM3','Verified volume capacity (m³)','number')]}},
 users:{path:'/users',paged:true,columns:[['fullName','Name'],['email','Email'],['roles','Roles'],['active','Status']],create:{fields:[makeField('fullName','Full name','text',true),makeField('email','Email','email',true),makeField('roles','Roles','select',true,'roles',true)]},edit:{fields:[makeField('fullName','Full name','text',true),makeField('email','Email','email',true),makeField('roles','Roles','select',true,'roles',true)]}},
 roles:{path:'/roles',columns:[['name','Role']]},
 'audit-log':{path:'/audit-events',paged:true,columns:[['createdAt','Date'],['action','Action'],['entityType','Module'],['entityId','Record'],['summary','Summary']]},
 'demand-planning':{path:'/inventory/demand-plan',demand:true,columns:[['productName','Product'],['warehouseName','Warehouse'],['totalDemand','Issue-out units'],['actualInvoicedUnits','Invoiced units'],['averageDailyDemand','Average daily issues'],['onHand','On hand'],['suggestedReplenishment','Suggested replenishment']]}
}

const masterActions={
 products:{roles:['ADMIN','MANAGER','SUPER_ADMIN'],status:'product'},
 units:{roles:['ADMIN','MANAGER','SUPER_ADMIN'],createOnly:true},
 categories:{roles:['ADMIN','MANAGER','SUPER_ADMIN'],status:'category'},
 suppliers:{roles:['PURCHASING','SUPER_ADMIN'],method:'PUT'},
 customers:{roles:['MANAGER','SALES_REP','SUPER_ADMIN'],statusRoles:['MANAGER','SUPER_ADMIN'],status:'query',method:'PUT',fixedCode:true},
 warehouses:{roles:['ADMIN','SUPER_ADMIN'],status:'query',method:'PUT',fixedCode:true},
 vehicles:{roles:['DELIVERY_COORDINATOR','SUPER_ADMIN'],status:'vehicle'},
 users:{roles:['ADMIN','SUPER_ADMIN']},
}

function statusClass(value){if(value===true)return 'success';if(value===false)return 'neutral';const text=String(value).toLowerCase();return /overdue|blocked|cancelled|inactive/.test(text)?'danger':/pending|processing|draft|review|awaiting|submitted|run|partially/.test(text)?'warning':/active|paid|received|delivered|completed|approved|confirmed|posted/.test(text)?'success':'neutral'}
function formatValue(value){if(value==null)return '—';if(Array.isArray(value))return value.join(', ');if(typeof value==='boolean')return value?'Active':'Inactive';return String(value)}

export function ModulePage({moduleKey,title}){
 const {t,number,money,date,unit,status,role,error:localError}=useI18n('operations')
 const resource=resources[moduleKey]
 const actor=useOutletContext()
 const roles=actor?.roles||[]
 const [filters,setFilters]=useSearchParams()
 const activeOnly=(moduleKey==='products'||moduleKey==='customers')&&filters.get('activeOnly')==='true'
 const openOnly=moduleKey==='purchase-orders'&&filters.get('openOnly')==='true'
 const elevated=roles.includes('SUPER_ADMIN')
 const canManageRow=row=>moduleKey!=='users'||(actor?.id!==row.id&&(elevated||!row.roles.some(role=>['ADMIN','SUPER_ADMIN'].includes(role))))
 const procurement=moduleKey==='purchase-orders'||moduleKey==='goods-receipts'
 const canCreateProcurement=procurement&&(elevated||roles.includes(moduleKey==='purchase-orders'?'PURCHASING':'WAREHOUSE'))
 const createProcurementLabel=moduleKey==='purchase-orders'?'New purchase order':'New goods receipt'
 const [procurementDialog,setProcurementDialog]=useState(null),[success,setSuccess]=useState('')
 const [assignmentSite,setAssignmentSite]=useState(null)
 const master=masterActions[moduleKey]
 const canCreate=master?.roles.some(role=>roles.includes(role))
 const canEdit=canCreate&&!master.createOnly
 const canSetStatus=!master?.createOnly&&(master?.statusRoles||master?.roles)?.some(role=>roles.includes(role))
 const canViewCredit=moduleKey==='customers'&&roles.some(role=>['MANAGER','FINANCE','SALES_REP','SUPER_ADMIN'].includes(role))
 const canViewDetails=['categories','suppliers','customers','warehouses','users','units'].includes(moduleKey)
 const [detailsRow,setDetailsRow]=useState(null)
 const hasActions=procurement||canEdit||canSetStatus||canViewCredit||canViewDetails
 const [creditCustomer,setCreditCustomer]=useState(null)
 const [rows,setRows]=useState([]),[total,setTotal]=useState(0),[page,setPage]=useState(0),[pages,setPages]=useState(0)
 const [search,setSearch]=useState(''),[loading,setLoading]=useState(Boolean(resource)),[error,setError]=useState(''),[modal,setModal]=useState(false),[saving,setSaving]=useState(false),[editing,setEditing]=useState(null)
 const [options,setOptions]=useState({})
 const [insight,setInsight]=useState(null),[insightLoading,setInsightLoading]=useState(false)
 const loadSequence=useRef(0)
 const loadRequest=useRef(null), insightRequest=useRef(null)
 const [serverSearch,setServerSearch]=useState('')
 const [demandRange,setDemandRange]=useState(()=>{const localDate=date=>`${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`;const to=new Date(),from=new Date();from.setDate(to.getDate()-29);return {from:localDate(from),to:localDate(to),coverageDays:30}})

 async function load(){
  if(!resource || moduleKey==='demand-planning')return
  loadRequest.current?.abort()
  const controller=new AbortController()
  loadRequest.current=controller
  const sequence=++loadSequence.current
  setLoading(true);setError('')
  try{
   const params=new URLSearchParams()
   if(resource.paged){params.set('page',String(page));params.set('size','20')}
   if(resource.searchable&&serverSearch)params.set('q',serverSearch)
   if(activeOnly)params.set('activeOnly','true')
   if(openOnly)params.set('openOnly','true')
   if(resource.demand){params.set('from',demandRange.from);params.set('to',demandRange.to);params.set('coverageDays',String(demandRange.coverageDays))}
   const result=await apiRequest(`${resource.path}${params.size?`?${params}`:''}`,{signal:controller.signal})
   if(sequence!==loadSequence.current||controller.signal.aborted)return
   const values=resource.paged?(result?.content||[]):(Array.isArray(result)?result.map(value=>typeof value==='string'?{name:value}:value):[])
   setRows(values);setTotal(resource.paged?(result?.totalElements??values.length):values.length);setPages(result?.totalPages??1)
  }catch(cause){if(sequence===loadSequence.current&&!controller.signal.aborted){setRows([]);setTotal(0);setPages(0);setError(cause instanceof Error?cause.message:'Unable to load records.')}}
  finally{if(sequence===loadSequence.current&&!controller.signal.aborted)setLoading(false)}
 }
 useEffect(()=>{
  if(!resource?.searchable)return
  const timer=setTimeout(()=>{setPage(0);setServerSearch(search.trim())},250)
  return()=>clearTimeout(timer)
 },[resource,search])
 useEffect(()=>{load();return()=>loadRequest.current?.abort()},[moduleKey,page,serverSearch,activeOnly,openOnly,demandRange.from,demandRange.to,demandRange.coverageDays])
 useEffect(()=>()=>insightRequest.current?.abort(),[])
 useEffect(()=>{if(!modal)return;const onKeyDown=event=>{if(event.key==='Escape'){setModal(false);setError('')}};window.addEventListener('keydown',onKeyDown);return()=>window.removeEventListener('keydown',onKeyDown)},[modal])
 const fields=(editing?resource?.edit?.fields||resource?.create?.fields:resource?.create?.fields)||[]
 const formReady=fields.every(field=>!field.options||field.options in options)
 const dialogRef=useRef(null), dialogTrigger=useRef(null)
 useEffect(()=>{
  if(!modal)return
  const previous=dialogTrigger.current
  const element=dialogRef.current
  element?.querySelector('button')?.focus()
  return()=>{if(previous instanceof HTMLElement&&previous.isConnected)previous.focus()}
 },[modal])
 function dialogKeys(event){
  if(event.key==='Escape'&&!saving){event.preventDefault();setModal(false);setEditing(null);return}
  if(event.key!=='Tab')return
  const controls=[...event.currentTarget.querySelectorAll('button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), a[href]')]
  if(!controls.length)return
  const first=controls[0],last=controls.at(-1)
  if(event.shiftKey&&document.activeElement===first){event.preventDefault();last.focus()}
  else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first.focus()}
 }
 useEffect(()=>{
  if(!modal)return
  const needed=[...new Set(fields.map(field=>field.options).filter(Boolean))]
  if(!needed.length)return
  let active=true
  Promise.all(needed.map(async key=>[key,await apiRequest(`/${key}`)]))
   .then(entries=>{if(active)setOptions(Object.fromEntries(entries))})
   .catch(cause=>{if(active)setError(cause.message)})
  return()=>{active=false}
 },[modal,moduleKey,editing])

 const filtered=useMemo(()=>resource?.searchable?rows:rows.filter(row=>resource?.columns.some(([key])=>formatValue(row[key]).toLowerCase().includes(search.trim().toLowerCase()))),[rows,search,resource])
 async function createRecord(event){
  event.preventDefault();setSaving(true);setError('')
  const form=new FormData(event.currentTarget),body={}
  for(const field of fields){
   if(editing&&master.fixedCode&&field.name==='code')continue
   if(field.type==='checkbox'){body[field.name]=form.has(field.name);continue}
   const value=String(form.get(field.name)??'')
   const raw=field.type==='password'?value:value.trim()
   if(field.multiple){body[field.name]=form.getAll(field.name);continue}
   body[field.name]=raw?(field.type==='number'?Number(raw):raw):null
  }
  if(editing&&moduleKey==='customers'){
   body.code=editing.code
   body.salesRepId=editing.salesRepId
  }
  try{await apiRequest(editing?`${resource.path}/${editing.id}`:resource.path,{method:editing?master.method||'PATCH':'POST',body:JSON.stringify(body)});setModal(false);setEditing(null);await load();setSuccess('Record saved.')}
  catch(cause){setError(cause instanceof Error?cause.message:'Unable to save this record.')}
  finally{setSaving(false)}
 }

 const isActive=row=>master?.status==='product'?row.status==='ACTIVE':row.active
 async function toggleStatus(row){
  setSaving(true);setError('');setSuccess('')
  const active=!isActive(row)
  const recordPath=`${resource.path}/${row.id}`
  let path=`${recordPath}/status`
  let body={active}
  if(master.status==='product')body={status:active?'ACTIVE':'INACTIVE'}
  if(master.status==='category'||master.status==='query'){path+=`?active=${active}`;body=undefined}
  if(master.status==='vehicle'){path=recordPath;body={registrationNumber:row.registrationNumber,capacity:row.capacity,capacityUnit:row.capacityUnit,volumeCapacityM3:row.volumeCapacityM3,active}}
  try{await apiRequest(path,{method:'PATCH',body:body&&JSON.stringify(body)});await load();setSuccess(active?'Record activated.':'Record deactivated.')}
  catch(cause){setError(cause instanceof Error?cause.message:'Unable to update record status.')}
  finally{setSaving(false)}
 }

 async function explainDemand(){
  insightRequest.current?.abort()
  const controller=new AbortController()
  insightRequest.current=controller
  setInsightLoading(true);setInsight(null)
  const params=new URLSearchParams({from:demandRange.from,to:demandRange.to,coverageDays:String(demandRange.coverageDays)})
  try{const result=await apiRequest(`/inventory/demand-plan/insights?${params}`,{signal:controller.signal});if(!controller.signal.aborted)setInsight(result)}
  catch(cause){if(!controller.signal.aborted)setError(cause instanceof Error?cause.message:'Demand insights are temporarily unavailable.')}
  finally{if(!controller.signal.aborted)setInsightLoading(false)}
 }

 function updateDemandRange(field,value){
  insightRequest.current?.abort()
  setInsight(null)
  setInsightLoading(false)
  setDemandRange(old=>({...old,[field]:value}))
 }

 function openProcurement(action,record=null){
  setSuccess('')
  setProcurementDialog({action,record})
 }

 if(moduleKey==='demand-planning') return <Suspense fallback={<p role="status">{t("Loading demand forecasting…")}</p>}><DemandForecasting /></Suspense>

 return <div className="page-enter"><div className="page-heading"><div><div className="eyebrow">{t('Workspace')} / {t(title).toUpperCase()}</div><h1>{t(title)}</h1><p>{t(descriptions[moduleKey])}</p></div><div className="heading-actions">{moduleKey==='purchase-orders'&&roles.some(role=>['FINANCE','SUPER_ADMIN'].includes(role))&&<button className="secondary-button" onClick={()=>openProcurement({key:'correctionQueue',label:'Procurement reviews'})}>{t("Procurement reviews")}</button>}{moduleKey==='products'&&<Link className="secondary-button" to="/products/units">{t('Units')}</Link>}{moduleKey==='units'&&<Link className="secondary-button" to="/products">{t('Products')}</Link>}{resource?.create&&canCreate&&<button className="primary-button" onClick={event=>{dialogTrigger.current=event.currentTarget;setEditing(null);setOptions({});setError('');setSuccess('');setModal(true)}}><Plus size={17}/> {t('Add record')}</button>}{canCreateProcurement&&<button className="primary-button" onClick={()=>openProcurement({key:'create',label:createProcurementLabel})}><Plus size={17}/> {t(createProcurementLabel)}</button>}</div></div>
 {roles.includes('MANAGER')&&['suppliers','purchase-orders'].includes(moduleKey)&&<div className="toolbar-actions">
  <Link className="secondary-button" to="/operations-research?procurement=supplier">{t("Compare suppliers and purchasing budget")}</Link>
  <Link className="secondary-button" to="/operations-research?resource=capacity">{t("Capacity planning")}</Link>
  <Link className="secondary-button" to="/operations-research?risk=stress">{t("Supplier and purchasing exposure")}</Link>
 </div>}
 {roles.includes('MANAGER')&&moduleKey==='vehicles'&&<Link className="secondary-button" to="/operations-research?resource=load">{t("Delivery load recommendation")}</Link>}
 {!resource?<section className="panel module-unavailable"><h2>{t("Backend feature not available")}</h2><p>{t("This screen does not have a connected backend endpoint yet. Demo rows and local-only edits have been removed so this page cannot be mistaken for live business data.")}</p></section>:<>
 {!loading&&!error&&<StatStrip items={moduleKey==='vehicles'?[['Registered vehicles',total],['Active',rows.filter(row=>row.active).length],['Inactive',rows.filter(row=>!row.active).length]]:[['Matching records',number(total)],['Records shown',filtered.length],...(resource.paged&&pages>0?[['Page',t('Page {page} of {total}',{page:number(page+1),total:number(pages)})]]:[])]}/>}
 {resource.demand&&!loading&&!error&&<Suspense fallback={<p role="status">{t("Loading demand chart…")}</p>}><DemandComparison rows={filtered}/></Suspense>}
 {moduleKey==='audit-log'&&!loading&&!error&&filtered.length>0&&<section className="panel audit-summary" aria-label={t("Recent activity")}><h2>{t("Recent activity")}</h2><ol>{filtered.slice(0,4).map(row=><li key={row.id}><span>{row.action?.replaceAll('_',' ')}</span><small>{formatValue(row.summary)}</small></li>)}</ol></section>}
 {(activeOnly||openOnly)&&<div className="table-toolbar panel"><span>{activeOnly?t("Active records only"):t("Open orders only")}</span>
  <button type="button" className="secondary-button small-button" onClick={()=>{setPage(0);setFilters({})}}>{t('Clear filter')}</button></div>}
 {resource.demand&&<div className="panel demand-filters"><label>{t("From")}<input type="date" value={demandRange.from} onChange={event=>updateDemandRange('from',event.target.value)}/></label><label>{t("To")}<input type="date" value={demandRange.to} onChange={event=>updateDemandRange('to',event.target.value)}/></label><label>{t("Coverage days")}<input type="number" min="1" max="365" value={demandRange.coverageDays} onChange={event=>updateDemandRange('coverageDays',event.target.value)}/></label><button className="secondary-button" onClick={explainDemand} disabled={insightLoading||loading}>{insightLoading?t("Preparing explanation…"):t("Explain demand plan")}</button><p>{t("Demand shows issue-out movements as a fulfilment proxy and invoiced units separately.")}</p>{insight&&<div className="ai-explanation" aria-live="polite"><b>{t("Demand explanation")}</b> <ResponseSource source={insight.source}/><p>{insight.explanation}</p>{insight.truncated&&<small>{t("The explanation uses the first 40 product and warehouse combinations. The report includes the full selection.")}</small>}</div>}</div>}
 <section className="panel module-panel"><div className="table-toolbar"><div className="search-box"><Search size={17}/><input aria-label={t('Search {title}',{title:t(title)})} placeholder={t('Search {title}',{title:t(title)})} value={search} onChange={event=>setSearch(event.target.value)}/></div><div className="toolbar-actions"><button className="secondary-button small-button" onClick={load} disabled={loading}><RefreshCw size={15}/> {t('Refresh')}</button></div></div>
 {error&&<div className="module-error" role="alert">{localError(error)}</div>}
 <WorkspaceToast message={success} onDismiss={()=>setSuccess('')}/>
 <div className="table-scroll" role="region" tabIndex={0} aria-label={t(title)}><table className="data-table"><thead><tr>{resource.columns.map(([key,label])=><th key={key} scope="col">{t(label).toUpperCase()}</th>)}{hasActions&&<th scope="col">{t('ACTIONS')}</th>}</tr></thead><tbody>{loading?<tr><td colSpan={resource.columns.length+(hasActions?1:0)} className="empty-cell">{t('Loading records…')}</td></tr>:filtered.length?filtered.map((row,index)=><tr key={row.id||`${page}-${index}`}>{resource.columns.map(([key])=>{const value=row[key];return <td key={key} className={key==='description'?'phase-e-description-cell':undefined} title={key==='description'?value:undefined}>
 {moduleKey==='products'&&key==='name'?<Link className="ref" to={'/products/'+row.id}>{value}</Link>
 :moduleKey==='users'&&key==='email'&&value.endsWith('@phone.phase-e.invalid')?row.phone
 :moduleKey==='users'&&key==='active'&&row.activationPending?<span className="badge warning">{t('Pending activation')}</span>
 :key==='status'||key==='active'?<span className={`badge ${statusClass(value)}`}>{status(typeof value==='boolean'?(value?'ACTIVE':'INACTIVE'):value)}</span>:key==='allowsDecimal'?t(value?'Yes':'No'):key==='roles'&&Array.isArray(value)?value.map(role).join(', '):moduleKey==='roles'&&key==='name'?role(value):key==='unitName'?unit(value):['subtotal','creditLimit'].includes(key)?money(value):['createdAt','orderDate','receivedDate'].includes(key)?date(value):typeof value==='number'?number(value):<bdi>{formatValue(value)}</bdi>}</td>})}{procurement&&<td><div className="toolbar-actions">{procurementActions(moduleKey,row,roles).map(action=><button type="button" className="secondary-button small-button" key={action.key} onClick={()=>openProcurement(action,row)}>{t(action.label)}</button>)}</div></td>}{!procurement&&hasActions&&<td><div className="toolbar-actions">{canViewDetails&&<button type="button" className="secondary-button small-button" onClick={()=>setDetailsRow(row)}>{t('View details')}</button>}{moduleKey==="warehouses"&&roles.some(role=>["ADMIN","SUPER_ADMIN"].includes(role))&&<button className="secondary-button small-button" onClick={()=>setAssignmentSite(row)}>{t('Assignments')}</button>}{canViewCredit&&<button className="secondary-button small-button" onClick={()=>setCreditCustomer(row)}>{t('Credit status')}</button>}{canEdit&&canManageRow(row)&&<button className="icon-button" aria-label={`Edit ${row.name||row.fullName||row.registrationNumber}`} title={t("Edit record")} disabled={saving} onClick={event=>{dialogTrigger.current=event.currentTarget;setEditing(row);setOptions({});setError('');setSuccess('');setModal(true)}}><Pencil size={15}/></button>}{moduleKey==='users'&&canEdit&&canManageRow(row)&&row.active&&
  <button className="secondary-button small-button" disabled={saving} onClick={async ()=>{
   setSaving(true);setError('');setSuccess('')
   try{await apiRequest('/users/'+row.id+'/revoke-sessions',{method:'POST'});setSuccess('Account sessions revoked.')}
   catch(cause){setError(cause.message)}
   finally{setSaving(false)}
  }}>{t('Revoke sessions')}</button>}
 {canSetStatus&&canManageRow(row)&&<button className="icon-button" aria-label={`${isActive(row)?'Deactivate':'Activate'} ${row.name||row.fullName||row.registrationNumber}`} title={isActive(row)?t("Deactivate record"):t("Activate record")} disabled={saving} onClick={()=>toggleStatus(row)}>{isActive(row)?<UserX size={15}/>:<UserCheck size={15}/>}</button>}</div></td>}</tr>):<tr><td colSpan={resource.columns.length+(hasActions?1:0)} className="empty-cell">{t(error?'Records could not be loaded. Check the server and try again.':'No records found.')}</td></tr>}</tbody></table></div>
 <div className="table-footer"><span>{t('Showing {shown} loaded records · {total} total',{shown:number(filtered.length),total:number(total)})}</span><div><button onClick={()=>setPage(value=>Math.max(0,value-1))} disabled={!resource.paged||page<=0||loading}>{t('Previous')}</button><button className="current-page" aria-current="page">{number(page+1)}</button><button onClick={()=>setPage(value=>Math.min(pages-1,value+1))} disabled={!resource.paged||page+1>=pages||loading}>{t('Next')}</button></div></div></section>
 </>}
 {detailsRow&&<MasterRecordDetails moduleKey={moduleKey} record={detailsRow} onClose={()=>setDetailsRow(null)}/>}
 {assignmentSite&&<WarehouseAssignmentsDialog warehouse={assignmentSite} onClose={()=>setAssignmentSite(null)} onChanged={load}/>}
 {procurementDialog&&['allocate','reconcile','reviewPlan','approve'].includes(procurementDialog.action.key)&&<ReceivingPlanDialog {...procurementDialog} onClose={()=>setProcurementDialog(null)} onSaved={message=>{setProcurementDialog(null);setSuccess(message);load()}}/>}
 {procurementDialog&&['corrections','correctionQueue','replacement'].includes(procurementDialog.action.key)&&<ReceiptIntegrityDialog {...procurementDialog} onClose={()=>{setProcurementDialog(null);load()}} onSaved={message=>{setProcurementDialog(null);setSuccess(message);load()}}/>}
 {procurementDialog&&!['allocate','reconcile','reviewPlan','approve','corrections','correctionQueue','replacement'].includes(procurementDialog.action.key)&&<ProcurementDialog moduleKey={moduleKey} {...procurementDialog}
  onClose={()=>setProcurementDialog(null)}
  onSaved={message=>{setProcurementDialog(null);setSuccess(message);load()}}/>}
 {creditCustomer&&<CreditDialog customer={creditCustomer} onClose={()=>setCreditCustomer(null)}
  canEditLimit={roles.some(role=>['MANAGER','FINANCE','SUPER_ADMIN'].includes(role))} onSaved={load}/>}
 {modal&&resource?.create&&<div className="modal-backdrop" onMouseDown={event=>{if(event.target===event.currentTarget){setModal(false);setEditing(null)}}}><form ref={dialogRef} onKeyDown={dialogKeys} className="modal" role="dialog" aria-modal="true" aria-labelledby="module-dialog-title" onSubmit={createRecord}><div className="modal-head"><div><h2 id="module-dialog-title">{t(editing?'Edit {title}':'Add {title}',{title:t(title)})}</h2><p>{t(editing?'Update the selected record.':'Enter the details required by the server.')}</p></div><button type="button" className="icon-button" onClick={()=>{setModal(false);setEditing(null)}} aria-label={t('Close dialog')}><X/></button></div><div className="modal-fields">{formReady&&fields.map(field=><label key={field.name}>{t(field.label)}{field.type==='select'?<select name={field.name} required={field.required} multiple={field.multiple} defaultValue={field.multiple?(editing?.[field.name]||[]):(editing?.[field.name]??'')}>{!field.multiple&&<option value="">{t('Select…')}</option>}{(options[field.options]||[]).filter(option=>(field.name!=='parentId'||option.id!==editing?.id)&&(field.options!=='roles'||elevated||!['ADMIN','SUPER_ADMIN'].includes(option.name))).map(option=><option key={option.id||option.name} value={field.options==='roles'?option.name:option.id||option.name}>{field.options==='roles'?role(option.name):option.name||option.code}</option>)}</select>:field.type==='textarea'?<textarea name={field.name} rows={4} maxLength={1000} defaultValue={editing?.[field.name]??''}/>:<input autoFocus={field===fields[0]} name={field.name} type={field.type} readOnly={Boolean(editing&&master.fixedCode&&field.name==='code')} defaultValue={editing?.[field.name]??''} required={field.required} min={field.type==='number'?'0':undefined} step={field.type==='number'?'any':undefined}/>}</label>)}</div>{error&&<div className="error-text" role="alert">{localError(error)}</div>}<div className="modal-actions"><button type="button" className="secondary-button" onClick={()=>{setModal(false);setEditing(null)}}>{t('Cancel')}</button><button className="primary-button" disabled={saving||!formReady}><Check size={16}/>{t(saving?'Saving…':editing?'Save changes':'Save record')}</button></div></form></div>}
 </div>
}

function CreditDialog({ customer, onClose, canEditLimit, onSaved }) {
  const {t:tr,error:localError,money}=useI18n('operations')
 const dialog=useRef(null)
 const [result,setResult]=useState(null)
 const [error,setError]=useState('')
 const [saving,setSaving]=useState(false)
 const [notice,setNotice]=useState('')
 useEffect(()=>{
  const element=dialog.current
  const controller=new AbortController()
  element.showModal()
  apiRequest(`/customers/${customer.id}/credit-status`,{signal:controller.signal})
   .then(value=>{if(!controller.signal.aborted)setResult(value)})
   .catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
  return()=>{
   controller.abort()
   if(element.open)element.close()
  }
 },[customer.id])
 const fields=[['creditLimit','Credit limit'],['unpaidInvoices','Unpaid invoices'],
  ['uninvoicedCommitments','Uninvoiced commitments'],['exposure','Total exposure'],['remainingCredit','Remaining credit']]
 async function saveLimit(event){
  event.preventDefault()
  const creditLimit=new FormData(event.currentTarget).get('creditLimit')
  setSaving(true);setError('');setNotice('')
  try{
   await apiRequest(`/customers/${customer.id}/credit-limit`,{method:'PATCH',body:JSON.stringify({creditLimit})})
   setResult(await apiRequest(`/customers/${customer.id}/credit-status`))
   setNotice('Credit limit saved.')
   onSaved()
  }catch(cause){setError(cause.message)}
  finally{setSaving(false)}
 }
 return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="credit-title"
  onCancel={event=>{event.preventDefault();if(!saving)onClose()}}>
  <div className="modal-head"><h2 id="credit-title">{tr("Credit status ·")+" "}{customer.name}</h2></div>
  {error&&<p role="alert" className="error-text">{localError(error)}</p>}
  {result?<dl className="procurement-items">
   {fields.map(([key,label])=><div className="credit-metric" key={key}><dt>{tr(label)}</dt><dd>{money(result[key])}</dd></div>)}
  </dl>:!error&&<p role="status" className="procurement-note">{tr("Loading credit status…")}</p>}
  {canEditLimit&&result&&<form className="modal-fields" onSubmit={saveLimit}>
   <label>{tr("New credit limit")}<input name="creditLimit" type="number" min="0" step="0.01" defaultValue={result.creditLimit} required/></label>
   <button className="primary-button" disabled={saving}>{saving?tr("Saving…"):tr("Save credit limit")}</button>
  </form>}
  {notice&&<p role="status" className="procurement-note">{localError(notice)}</p>}
  <div className="modal-actions"><button className="secondary-button" disabled={saving} onClick={onClose}>{tr("Close")}</button></div>
 </dialog>
}


