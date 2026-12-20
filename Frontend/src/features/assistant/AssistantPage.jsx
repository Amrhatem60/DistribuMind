import { managesDecisions, mayUseAssistant } from '../../services/capabilities'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useOutletContext } from 'react-router-dom'
import { ArrowUp, Bot, Copy, MessageSquare, Pencil, Plus, RotateCcw, Sparkles, Trash2 } from 'lucide-react'
import { apiRequest } from '../../services/api'
import { ResponseSource } from '../../components/WorkspacePrimitives'
import { Trend, qty } from '../intelligence/reportUi'
import { useI18n } from '../../i18n/LocaleProvider'
import { translate } from '../../i18n/locale.js'
import '../intelligence/intelligence.css'
import './assistantAnalysis.css'

const base = '/assistant/conversations'
const suggestions = ['Summarize this month’s dashboard.', 'Which stock positions are below reorder?',
  'Summarize current delivery performance.', 'Explain the transportation demo and its savings.']
const oversightSuggestions = ['What are our best-selling products this month?', 'Which customers have the highest overdue balances?',
  'What is our gross contribution this month?']
const pvExample = 'What is the present value of EGP 100,000 collected after 6 months at a 25% annual effective rate, with cost:90000 today?'

const destinations = {
  '/demand-planning': ['Demand Forecasting', ['MANAGER']],
  '/operations-research': ['Decision Intelligence', ['MANAGER','ADMIN','SUPER_ADMIN']],
  '/what-if': ['What-If', ['MANAGER']],
  '/invoices': ['Invoices', ['MANAGER','SUPER_ADMIN']],
  '/payments': ['Payments', ['MANAGER','SUPER_ADMIN']],
  '/profitability': ['Profitability', ['MANAGER','SUPER_ADMIN']],
  '/sales-orders': ['Sales Orders', ['MANAGER','SUPER_ADMIN']],
  '/purchase-orders': ['Purchase Orders', ['MANAGER','ADMIN','SUPER_ADMIN']],
  '/deliveries': ['Deliveries', ['MANAGER','SUPER_ADMIN']],
}

function AnalyticalAnswer({ analysis, roles }) {
  const {t,locale}=useI18n('operations')
  const destination = destinations[analysis.path]
  const warning = ['LIMITED','UNAVAILABLE','SERVICE_UNAVAILABLE','INFEASIBLE','PARTIAL SCAN'].includes(analysis.status)
  const status = ({
    LIMITED: 'Limited forecast confidence', UNAVAILABLE: 'Insufficient forecast data',
    EVALUATED: 'Evaluated forecast', SERVICE_UNAVAILABLE: 'Forecast service unavailable',
  })[analysis.status] ?? analysis.status.replaceAll('_',' ').toLowerCase()
  return <section className="assistant-analysis" aria-label={t("Analytical details")}>
    <p className={warning ? 'assistant-analysis-warning' : 'assistant-analysis-status'}>{t(status)}</p>
    {!!analysis.notes?.length && <ul>{analysis.notes.map((note, index) => <li key={index} dir="auto">{t(note)}</li>)}</ul>}
    {!!analysis.rows?.length && <div className="table-scroll" tabIndex={0} role="region" aria-label={t("Result details")}>
      <table className="data-table"><thead><tr><th scope="col">{t("Measure")}</th><th scope="col">{t("Result")}</th><th scope="col">{t("Basis")}</th></tr></thead>
        <tbody>{analysis.rows.map((row,index) => <tr key={index}><th scope="row">{translate(locale,"operations",row.name,{},false)}</th>
          <td>{row.value}</td><td>{translate(locale,"operations",row.detail,{},false)}</td></tr>)}</tbody></table>
    </div>}
    {!!analysis.series?.length && <div aria-label={t("Recorded and forecast quantities")}>
      <Trend rows={analysis.series} series={[[ 'history', 'Recorded issues' ], [ 'forecast', 'Forecast' ]]} format={qty} />
    </div>}
    {destination?.[1].some(role => roles.includes(role)) && <Link to={analysis.path}>{t("Open {destination}",{destination:t(destination[0])})}</Link>}
  </section>
}

function RichText({ text }) {
  const {t}=useI18n('operations')
  const localize=part=>part.replace(/^(\s*)(.*?)(\s*)$/,(_,before,value,after)=>before+t(value)+after)
  const lines = text.split('\n')
  const output = []
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index].trim()
    if (!line) continue
    if (line.startsWith('```')) {
      const code = []
      while (++index < lines.length && !lines[index].trim().startsWith('```')) code.push(lines[index])
      output.push(<pre key={index}><code>{code.join('\n')}</code></pre>)
    } else if (line.startsWith('|') && /^\|[ :|-]+\|$/.test(lines[index+1]?.trim() || '')) {
      const cells = row => row.trim().slice(1,-1).split('|').map(value=>value.trim())
      const header=cells(line), rows=[]
      index += 1
      while (lines[index+1]?.trim().startsWith('|')) rows.push(cells(lines[++index]))
      output.push(<div className="table-scroll" key={index}><table className="data-table"><thead><tr>{header.map((value,key)=><th key={key} scope="col">{value}</th>)}</tr></thead><tbody>{rows.map((row,key)=><tr key={key}>{row.map((value,col)=><td key={col}>{value}</td>)}</tr>)}</tbody></table></div>)
    } else if (/^[-*]\s/.test(line)) {
      const items=[line.slice(2)]
      while (/^[-*]\s/.test(lines[index+1]?.trim() || '')) items.push(lines[++index].trim().slice(2))
      output.push(<ul key={index}>{items.map((item,key)=><li key={key}>{localize(item)}</li>)}</ul>)
    } else if (/^#{1,6}\s/.test(line)) output.push(<h3 key={index}>{localize(line.replace(/^#+\s+/,''))}</h3>)
    else output.push(<p key={index}>{line.split(/(\*\*[^*]+\*\*)/).map((part,key)=>part.startsWith('**')&&part.endsWith('**')?<strong key={key}>{localize(part.slice(2,-2))}</strong>:localize(part))}</p>)
  }
  return output
}

export default function AssistantPage() {
  const {t,locale,number,date,unit,error:localError}=useI18n('operations')
  const draft = useLocation().state?.question
  const roles = useOutletContext()?.roles ?? []
  const manager = managesDecisions(roles)
  const allowed = mayUseAssistant(roles)
  const oversight = manager || roles.includes('SUPER_ADMIN')
  const groups = [
    ['Operations', [...suggestions, ...(locale==='ar-EG'?['ايه المنتجات اللي خلصت من المخازن ومحتاج أتصرف فيها؟']:[]), 'Explain the EOQ demo.']],
    ...(oversight ? [['Sales and finance', [...oversightSuggestions, 'قارنلي أداء المبيعات الشهر ده بالشهر اللي فات.', pvExample]]] : [['Finance calculators', [pvExample]]]),
    ...(manager ? [['Forecasting and scenarios', ['Forecast Mineral Water in Cairo over the next 30 days.',
      'Minimize total inventory cost annual:10000 ordering:100 holding:2 price:5 minimum:0 multiple:1',
      'Which suppliers should we use to meet this month’s requirements product:DM-0008?',
      'What is the optimal purchase quantity for product:DM-0008 warehouse:CAI ordering:100 holding:2?',
      'What is the cheapest way to distribute units:500 product:DM-0008 costs:CAI=5,GZA=7?',
      'متوقع نحتاج كام وحدة من المياه المعدنية في القاهرة خلال الشهر الجاي؟', 'Explain my latest What-If scenario.']]] : []),
  ]
  const [list,setList]=useState([]), [history,setHistory]=useState(null), [text,setText]=useState(() =>
    typeof draft === 'string' ? draft.slice(0,1000) : '')
  const [loading,setLoading]=useState(true), [busy,setBusy]=useState(false), [error,setError]=useState('')
  const [unconfirmed,setUnconfirmed]=useState(null), [editing,setEditing]=useState(''), [copied,setCopied]=useState(null)
  const [sendStage,setSendStage]=useState('')
  const end=useRef(null), request=useRef(null)
  const id=history?.conversation.id
  const processing=history?.messages.some(message=>['PROCESSING','RETRYING'].includes(message.requestState))
  useEffect(()=>{
    if(!allowed)return
    const controller=new AbortController()
    apiRequest(base,{signal:controller.signal}).then(rows=>{if(!controller.signal.aborted)setList(rows)})
      .catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
      .finally(()=>{if(!controller.signal.aborted)setLoading(false)})
    return()=>controller.abort()
  },[allowed])
  useEffect(()=>{if(history?.messages.length)end.current?.scrollIntoView({block:'nearest'})},[history])
  useEffect(()=>()=>request.current?.abort(),[])
  useEffect(()=>{
    if(!id||!processing||busy)return
    const controller=new AbortController()
    const timer=setTimeout(()=>{
      apiRequest(`${base}/${id}`,{signal:controller.signal})
        .then(result=>{if(!controller.signal.aborted)setHistory(result)})
        .catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
    },3000)
    return()=>{clearTimeout(timer);controller.abort()}
  },[id,processing,busy,history])
  function remember(conversation){setList(items=>[conversation,...items.filter(item=>item.id!==conversation.id)])}
  async function run(task){
    if(request.current)return
    const controller=new AbortController()
    request.current=controller
    setBusy(true);setError('')
    try{await task(controller.signal)}
    catch(cause){if(!controller.signal.aborted)setError(cause.message)}
    finally{request.current=null;if(!controller.signal.aborted)setBusy(false)}
  }
  function open(conversation){
    run(async signal=>{setHistory(await apiRequest(`${base}/${conversation.id}`,{signal}));setEditing('');setUnconfirmed(null);setText('')})
  }
  function handleSendResult(response){
    setHistory(response.history)
    remember(response.history.conversation)
    if(response.error)setError(response.error)
  }
  function send(value, existingId){
    const question=value.trim()
    if(!question||request.current)return
    const requestId=existingId ?? crypto.randomUUID()
    setUnconfirmed({question,requestId})
    setSendStage('Pending')
    run(async signal=>{
      let conversation=history?.conversation
      if(!conversation){
        conversation=await apiRequest(base,{method:'POST',signal})
        setHistory({conversation,messages:[]});remember(conversation)
      }
      setSendStage('Processing')
      const response=await apiRequest(`${base}/${conversation.id}/messages`,{method:'POST',body:JSON.stringify({text:question,requestId}),signal})
      handleSendResult(response)
      setUnconfirmed(null)
      setText('')
    }).finally(()=>setSendStage(''))
  }
  function retryMessage(requestId){
    if(request.current)return
    setSendStage('Retrying')
    run(async signal=>{
      handleSendResult(await apiRequest(`${base}/${id}/messages/${requestId}/retry`,{method:'POST',signal}))
    }).finally(()=>setSendStage(''))
  }
  function rename(event){
    event.preventDefault()
    const title=new FormData(event.currentTarget).get('title').trim()
    if(!title)return
    run(async signal=>{
      const conversation=await apiRequest(`${base}/${id}`,{method:'PATCH',body:JSON.stringify({title}),signal})
      setHistory({...history,conversation});remember(conversation);setEditing('')
    })
  }
  function remove(){
    run(async signal=>{await apiRequest(`${base}/${id}`,{method:'DELETE',signal});setList(items=>items.filter(item=>item.id!==id));setHistory(null);setEditing('');setUnconfirmed(null)})
  }
  async function copy(message){
    try{await navigator.clipboard.writeText(message.body);setCopied(message.id)}
    catch{setError('Clipboard access is unavailable.')}
  }
  if(!allowed)return <p className="workspace-error" role="alert">{t("Your role does not have access to the assistant.")}</p>
  return <section className="assistant-page">
    <header className="workspace-heading"><div><h1>{t("DistribuMIND Ai Assistant")}</h1><p>{t("Ask about authorized ERP data or run an advisory financial calculation in English or Arabic.")}</p></div></header>
    <div className="assistant-shell panel">
      <aside className="assistant-history" aria-label={t("Conversations")}><button className="primary-button" disabled={busy} onClick={()=>{setHistory(null);setText('');setError('');setUnconfirmed(null);setEditing('')}}><Plus size={17}/> {t("New chat")}</button>
        <h2>{t("Conversation history")}</h2>{loading?<p role="status">{t("Loading history…")}</p>:!list.length&&<p>{t("No conversations yet.")}</p>}
        {list.map(item=><button type="button" className={item.id===id?'selected':''} aria-current={item.id===id?'true':undefined} disabled={busy} onClick={()=>open(item)} key={item.id}><MessageSquare size={15}/><span>{item.title}</span></button>)}</aside>
      <div className="assistant-main">
        <header className="assistant-toolbar"><strong>{history?.conversation.title||t('New chat')}</strong>{id&&<div>
          <button className="icon-button" aria-label={t("Rename conversation")} disabled={busy} onClick={()=>setEditing('rename')}><Pencil size={17}/></button>
          <button className="icon-button" aria-label={t("Delete conversation")} disabled={busy} onClick={()=>setEditing('delete')}><Trash2 size={17}/></button></div>}</header>
        {editing==='rename'&&<form className="assistant-inline" onSubmit={rename}><label>{t("Conversation title")} <input name="title" maxLength={100} defaultValue={history.conversation.title} required autoFocus/></label><button className="primary-button" disabled={busy}>{t("Save")}</button><button type="button" className="secondary-button" onClick={()=>setEditing('')}>{t("Cancel")}</button></form>}
        {editing==='delete'&&<div className="assistant-inline" role="group" aria-label={t("Confirm deletion")}><span>{t("Delete this conversation and its messages?")}</span><button className="primary-button" onClick={remove} disabled={busy}>{t("Delete conversation")}</button><button className="secondary-button" onClick={()=>setEditing('')}>{t("Cancel")}</button></div>}
        <div className="assistant-conversation" role="log" aria-label={t("Chat messages")}>
          {!history?.messages.length&&<div className="assistant-welcome"><div className="assistant-avatar"><Sparkles size={24}/></div><h2>{t("What would you like to understand?")}</h2>
            <div className="assistant-prompt-groups">{groups.map(([title,prompts])=><section key={title} aria-label={t(title)}>
              <h3>{t(title)}</h3>{prompts.map(question=><button className="secondary-button" dir="auto" disabled={busy} key={question} onClick={()=>send(t(question))}>{t(question)}</button>)}
            </section>)}</div></div>}
          {history?.messages.map(message=><article className={`chat-message chat-${message.speaker}`} key={message.id}>
            {message.speaker==='assistant'&&<div className="assistant-avatar"><Bot size={18}/></div>}
            <div className="chat-bubble"><header><strong>{t(message.speaker==='user'?'You':'Assistant')}</strong><time dateTime={message.createdAt}>{date(message.createdAt,{hour:'numeric',minute:'2-digit'})}</time>{message.speaker==='assistant'&&(message.simulated?<span className="chat-mode">{t("Mock AI")}</span>:<ResponseSource source={message.responseSource}/>)}</header>
              {message.speaker==='user'?<p className="chat-plain" dir="auto">{message.body}</p>:<div dir="auto"><RichText text={message.body}/></div>}
              {message.speaker==='user'&&message.requestState==='FAILED'&&<div className="assistant-retry"><span>{t("Response unavailable")}</span><button className="secondary-button" disabled={busy} onClick={()=>retryMessage(message.requestId)}><RotateCcw size={15}/> {t("Retry message")}</button></div>}
              {message.speaker==='user'&&['PROCESSING','RETRYING'].includes(message.requestState)&&<small role="status">{t(message.requestState==='RETRYING'?'Retrying…':'Processing…')}</small>}
              {!!message.metrics?.length&&<dl className="chat-metrics" aria-label={t('Verified ERP data')}>{message.metrics.map(metric=><div key={metric.name}><dt><bdi>{translate(locale,'operations',metric.name,{},false)}</bdi></dt><dd>{metric.value==null?t('Unavailable'):`${number(metric.value,{maximumFractionDigits:2})}${metric.unit==='percent'?'%':metric.unit==='count'?'':` ${unit(metric.unit)}`}`}</dd></div>)}</dl>}
              {message.metrics?.some(metric=>metric.name==='OUT OF STOCK')&&allowed&&<Link className="secondary-button small-button" to="/inventory/stock-health?attentionOnly=true">{t('Open stock health')}</Link>}
              {message.analysis && <AnalyticalAnswer analysis={message.analysis} roles={roles} />}
              {message.speaker==='assistant'&&<button className="icon-button" aria-label={t("Copy response")} onClick={()=>copy(message)}><Copy size={16}/>{copied===message.id&&<span className="visually-hidden" role="status">{t("Copied")}</span>}</button>}
            </div></article>)}
          {sendStage&&<p className="assistant-thinking" role="status">{t(sendStage)}…</p>}<div ref={end}/>
        </div>
        {error&&<div className="workspace-error" role="alert">{localError(error)}{unconfirmed&&<button className="secondary-button" disabled={busy} onClick={()=>send(unconfirmed.question,unconfirmed.requestId)}><RotateCcw size={15}/> {t("Check or resend message")}</button>}</div>}
        <form className="assistant-composer" onSubmit={event=>{event.preventDefault();send(text)}}><label className="visually-hidden" htmlFor="assistant-question">{t("Message")}</label>
          <textarea id="assistant-question" dir="auto" value={text} onChange={event=>setText(event.target.value)} placeholder={t('Ask about your workspace…')} rows={2} maxLength={1000} onKeyDown={event=>{if(event.key==='Enter'&&!event.shiftKey&&!event.nativeEvent.isComposing){event.preventDefault();send(text)}}}/>
          <button className="primary-button" aria-label={t("Send message")} disabled={busy||!text.trim()}><ArrowUp size={20}/></button><small>{t("Ask in English or Arabic. Use product:SKU, warehouse:CODE, or an exact record number to narrow the scope.")}</small></form>
      </div>
    </div>
  </section>
}
