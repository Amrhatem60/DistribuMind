import {useState} from 'react'
import {useI18n} from '../i18n/LocaleProvider'

/** A native select with a non-submitted search field. Selected options stay available during filtering. */
export function SearchableSelect({label,name,options,value,defaultValue='',onChange,required=false}) {
  const {t}=useI18n('operations')
  const [query,setQuery]=useState('')
  const [localValue,setLocalValue]=useState(defaultValue)
  const selected=value??localValue
  const normalized=query.trim().toLocaleLowerCase()
  return <div className="searchable-select">
    <input type="search" aria-label={t('Search {title}',{title:label})} placeholder={t('Search {title}',{title:label})} value={query} onChange={event=>setQuery(event.target.value)}/>
    <label>{label}<select name={name} required={required} value={selected} onChange={event=>{setLocalValue(event.target.value);onChange?.(event)}}>
      <option value="">{t('Select…')}</option>
      {options.filter(option=>option.value===selected||option.label.toLocaleLowerCase().includes(normalized)).map(option=><option key={option.value} value={option.value}>{option.label}</option>)}
    </select></label>
  </div>
}
