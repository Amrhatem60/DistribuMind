import {createContext,useContext,useEffect,useMemo,useState} from 'react'
import {LOCALE_KEY,normalizeLocale,directionFor,translate,pluralMessage,formatNumber,formatMoney,formatPercent,formatDate,roleLabel,statusLabel,unitLabel,localizedError} from './locale.js'
const LocaleContext=createContext(null)
export function LocaleProvider({children}){
  const [locale,setLocale]=useState(()=>{try{return normalizeLocale(localStorage.getItem(LOCALE_KEY))}catch{return 'en'}})
  useEffect(()=>{document.documentElement.lang=locale;document.documentElement.dir=directionFor(locale);try{localStorage.setItem(LOCALE_KEY,locale)}catch{}},[locale])
  const value=useMemo(()=>({locale,setLocale:value=>setLocale(normalizeLocale(value)),direction:directionFor(locale)}),[locale])
  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>
}
export function useI18n(namespace='common'){
  const context=useContext(LocaleContext)
  if(!context)throw new Error('LocaleProvider is required.')
  const {locale}=context
  return {...context,t:(key,params)=>translate(locale,namespace,key,params),plural:(key,count,params)=>pluralMessage(locale,namespace,key,count,params),number:(value,options)=>formatNumber(locale,value,options),money:value=>formatMoney(locale,value),percent:(value,options)=>formatPercent(locale,value,options),date:(value,options)=>formatDate(locale,value,options),role:code=>roleLabel(locale,code),status:code=>statusLabel(locale,code),unit:code=>unitLabel(locale,code),error:message=>localizedError(locale,message)}
}
export function LanguageSwitcher(){
  const {locale,setLocale,t}=useI18n()
  return <div className="language-switcher" role="group" aria-label={t('Language')}><button type="button" lang="en" dir="ltr" aria-pressed={locale==='en'} onClick={()=>setLocale('en')}>English</button><button type="button" lang="ar-EG" dir="rtl" aria-pressed={locale==='ar-EG'} onClick={()=>setLocale('ar-EG')}>{'\u0627\u0644\u0639\u0631\u0628\u064a\u0629'}</button></div>
}
export function LocalizedStatus({label}){const {t}=useI18n();return <p role="status">{t(label)}</p>}
