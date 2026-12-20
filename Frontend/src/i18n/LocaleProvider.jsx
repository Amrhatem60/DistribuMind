import {createContext,useContext,useEffect,useMemo,useState} from 'react'
import {LOCALE_KEY,normalizeLocale,directionFor,translate,pluralMessage,formatNumber,formatMoney,formatPercent,formatDate,roleLabel,statusLabel,unitLabel,localizedError,metadataLabel,arabicValidationMessage} from './locale.js'
const LocaleContext=createContext(null)
export function LocaleProvider({children}){
  const [locale,setLocale]=useState(()=>{try{return normalizeLocale(localStorage.getItem(LOCALE_KEY))}catch{return 'en'}})
  useEffect(()=>{document.documentElement.lang=locale;document.documentElement.dir=directionFor(locale);try{localStorage.setItem(LOCALE_KEY,locale)}catch{}},[locale])
  useEffect(()=>{
    if(locale!=='ar-EG')return
    const translated=new Set()
    const clear=event=>{
      if(translated.delete(event.target))event.target.setCustomValidity('')
    }
    const invalid=event=>{
      const field=event.target
      if(typeof field.setCustomValidity!=='function')return
      if(translated.delete(field))field.setCustomValidity('')
      const message=arabicValidationMessage(field)
      if(message){field.setCustomValidity(message);translated.add(field)}
    }
    const clearPriorValidation=()=>{
      for(const field of translated)field.setCustomValidity('')
      translated.clear()
    }
    const beforeKeyboardSubmit=event=>{if(event.key==='Enter')clearPriorValidation()}
    document.addEventListener('click',clearPriorValidation,true)
    document.addEventListener('keydown',beforeKeyboardSubmit,true)
    document.addEventListener('invalid',invalid,true)
    document.addEventListener('input',clear,true)
    document.addEventListener('change',clear,true)
    return ()=>{
      document.removeEventListener('click',clearPriorValidation,true)
      document.removeEventListener('keydown',beforeKeyboardSubmit,true)
      document.removeEventListener('invalid',invalid,true)
      document.removeEventListener('input',clear,true)
      document.removeEventListener('change',clear,true)
      clearPriorValidation()
    }
  },[locale])
  const value=useMemo(()=>({locale,setLocale:value=>setLocale(normalizeLocale(value)),direction:directionFor(locale)}),[locale])
  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>
}
export function useI18n(namespace='common'){
  const context=useContext(LocaleContext)
  if(!context)throw new Error('LocaleProvider is required.')
  const {locale}=context
  return {...context,t:(key,params)=>translate(locale,namespace,key,params),plural:(key,count,params)=>pluralMessage(locale,namespace,key,count,params),number:(value,options)=>formatNumber(locale,value,options),money:value=>formatMoney(locale,value),percent:(value,options)=>formatPercent(locale,value,options),date:(value,options)=>formatDate(locale,value,options),role:code=>roleLabel(locale,code),status:code=>statusLabel(locale,code),field:key=>metadataLabel(locale,key),unit:code=>unitLabel(locale,code),error:message=>localizedError(locale,message)}
}
export function LanguageSwitcher(){
  const {locale,setLocale,t}=useI18n()
  return <div className="language-switcher" role="group" aria-label={t('Language')}><button type="button" lang="en" dir="ltr" aria-pressed={locale==='en'} onClick={()=>setLocale('en')}>English</button><button type="button" lang="ar-EG" dir="rtl" aria-pressed={locale==='ar-EG'} onClick={()=>setLocale('ar-EG')}>{'\u0627\u0644\u0639\u0631\u0628\u064a\u0629'}</button></div>
}
export function LocalizedStatus({label}){const {t}=useI18n();return <p role="status">{t(label)}</p>}
