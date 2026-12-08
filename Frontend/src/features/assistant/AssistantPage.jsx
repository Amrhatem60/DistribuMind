import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { ArrowUp, Bot, Copy, MessageSquare, Pencil, Plus, RotateCcw, Sparkles, Trash2 } from 'lucide-react'
import { apiRequest } from '../../services/api'
import { ResponseSource } from '../../components/WorkspacePrimitives'

const base = '/assistant/conversations'
const suggestions = ['Summarize this month’s invoiced sales.', 'How many stock positions are at their reorder level?',
  'What are our current outstanding receivables?', 'Summarize current delivery performance.']
const time = new Intl.DateTimeFormat(undefined,{hour:'numeric',minute:'2-digit',timeZone:'Africa/Cairo'})
const number = new Intl.NumberFormat(undefined,{maximumFractionDigits:2})

function RichText({ text }) {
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
      output.push(<ul key={index}>{items.map((item,key)=><li key={key}>{item}</li>)}</ul>)
    } else if (/^#{1,6}\s/.test(line)) output.push(<h3 key={index}>{line.replace(/^#+\s+/,'')}</h3>)
    else output.push(<p key={index}>{line.split(/(\*\*[^*]+\*\*)/).map((part,key)=>part.startsWith('**')&&part.endsWith('**')?<strong key={key}>{part.slice(2,-2)}</strong>:part)}</p>)
  }
  return output
}

export default function AssistantPage() {
  const roles = useOutletContext()?.roles ?? []
  const manager = roles.includes('MANAGER')
  const allowed = manager || roles.includes('ADMIN')
  const prompts = manager ? [...suggestions, 'Summarize demand planning.', 'Explain my latest What-If scenario.'] : suggestions
  const [list,setList]=useState([]), [history,setHistory]=useState(null), [text,setText]=useState('')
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
  if(!allowed)return <p className="workspace-error" role="alert">Your role does not have access to the assistant.</p>
  return <section className="assistant-page">
    <header className="workspace-heading"><div><h1>DistribuMIND Ai Assistant</h1><p>Ask about verified invoiced sales, purchasing, inventory, receivables or delivery.</p></div></header>
    <div className="assistant-shell panel">
      <aside className="assistant-history" aria-label="Conversations"><button className="primary-button" disabled={busy} onClick={()=>{setHistory(null);setText('');setError('');setUnconfirmed(null);setEditing('')}}><Plus size={17}/> New chat</button>
        <h2>Conversation history</h2>{loading?<p role="status">Loading history…</p>:!list.length&&<p>No conversations yet.</p>}
        {list.map(item=><button type="button" className={item.id===id?'selected':''} aria-current={item.id===id?'true':undefined} disabled={busy} onClick={()=>open(item)} key={item.id}><MessageSquare size={15}/><span>{item.title}</span></button>)}</aside>
      <div className="assistant-main">
        <header className="assistant-toolbar"><strong>{history?.conversation.title||'New chat'}</strong>{id&&<div>
          <button className="icon-button" aria-label="Rename conversation" disabled={busy} onClick={()=>setEditing('rename')}><Pencil size={17}/></button>
          <button className="icon-button" aria-label="Delete conversation" disabled={busy} onClick={()=>setEditing('delete')}><Trash2 size={17}/></button></div>}</header>
        {editing==='rename'&&<form className="assistant-inline" onSubmit={rename}><label>Conversation title <input name="title" maxLength={100} defaultValue={history.conversation.title} required autoFocus/></label><button className="primary-button" disabled={busy}>Save</button><button type="button" className="secondary-button" onClick={()=>setEditing('')}>Cancel</button></form>}
        {editing==='delete'&&<div className="assistant-inline" role="group" aria-label="Confirm deletion"><span>Delete this conversation and its messages?</span><button className="primary-button" onClick={remove} disabled={busy}>Delete conversation</button><button className="secondary-button" onClick={()=>setEditing('')}>Cancel</button></div>}
        <div className="assistant-conversation" role="log" aria-label="Chat messages">
          {!history?.messages.length&&<div className="assistant-welcome"><div className="assistant-avatar"><Sparkles size={24}/></div><h2>What would you like to understand?</h2><p>Get an explanation of verified ERP metrics.</p><div>{prompts.map(question=><button className="secondary-button" disabled={busy} key={question} onClick={()=>send(question)}>{question}</button>)}</div></div>}
          {history?.messages.map(message=><article className={`chat-message chat-${message.speaker}`} key={message.id}>
            {message.speaker==='assistant'&&<div className="assistant-avatar"><Bot size={18}/></div>}
            <div className="chat-bubble"><header><strong>{message.speaker==='user'?'You':'Assistant'}</strong><time dateTime={message.createdAt}>{time.format(new Date(message.createdAt))}</time>{message.speaker==='assistant'&&<ResponseSource source={message.responseSource} simulated={message.simulated}/>}</header>
              {message.speaker==='user'?<p className="chat-plain" dir="auto">{message.body}</p>:<div dir="auto"><RichText text={message.body}/></div>}
              {message.speaker==='user'&&message.requestState==='FAILED'&&<div className="assistant-retry"><span>Response unavailable</span><button className="secondary-button" disabled={busy} onClick={()=>retryMessage(message.requestId)}><RotateCcw size={15}/> Retry message</button></div>}
              {message.speaker==='user'&&['PROCESSING','RETRYING'].includes(message.requestState)&&<small role="status">{message.requestState==='RETRYING'?'Retrying…':'Processing…'}</small>}
              {!!message.metrics?.length&&<dl className="chat-metrics" aria-label="Verified ERP data">{message.metrics.map(metric=><div key={metric.name}><dt>{metric.name}</dt><dd>{metric.value==null?'Unavailable':`${number.format(metric.value)}${metric.unit==='percent'?'%':metric.unit==='count'?'':` ${metric.unit}`}`}</dd></div>)}</dl>}
              {message.speaker==='assistant'&&<button className="icon-button" aria-label="Copy response" onClick={()=>copy(message)}><Copy size={16}/>{copied===message.id&&<span className="visually-hidden" role="status">Copied</span>}</button>}
            </div></article>)}
          {sendStage&&<p className="assistant-thinking" role="status">{sendStage}…</p>}<div ref={end}/>
        </div>
        {error&&<div className="workspace-error" role="alert">{error}{unconfirmed&&<button className="secondary-button" disabled={busy} onClick={()=>send(unconfirmed.question,unconfirmed.requestId)}><RotateCcw size={15}/> Check or resend message</button>}</div>}
        <form className="assistant-composer" onSubmit={event=>{event.preventDefault();send(text)}}><label className="visually-hidden" htmlFor="assistant-question">Message</label>
          <textarea id="assistant-question" value={text} onChange={event=>setText(event.target.value)} placeholder="Ask about your workspace…" rows={2} maxLength={1000} onKeyDown={event=>{if(event.key==='Enter'&&!event.shiftKey&&!event.nativeEvent.isComposing){event.preventDefault();send(text)}}}/>
          <button className="primary-button" aria-label="Send message" disabled={busy||!text.trim()}><ArrowUp size={20}/></button><small>Enter to send · Shift + Enter for a new line</small></form>
      </div>
    </div>
  </section>
}
