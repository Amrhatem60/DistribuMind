import { arabicMessages } from './messages.js'
export const LOCALE_KEY='distribumind_locale'
export const normalizeLocale=value=>value==='ar-EG'?'ar-EG':'en'
export const directionFor=locale=>normalizeLocale(locale)==='ar-EG'?'rtl':'ltr'
const missing=new Set()
export function missingTranslations(){return [...missing]}
export function translate(locale,namespace,key,params={},detect=true){
  if(typeof key!=='string')return key
  let message=key
  if(normalizeLocale(locale)==='ar-EG'){
    const found=arabicMessages[namespace]?.[key]??arabicMessages.common[key]??arabicMessages.shell[key]??arabicMessages.operations[key]??arabicMessages.invoice[key]??arabicMessages.analytics[key]??arabicMessages.biSuite[key]
    if(found==null&&detect)missing.add(`${namespace}:${key}`)
    message=typeof found==='string'?found:key
  }
  return message.replace(/\{(\w+)\}/g,(part,name)=>params[name]==null?part:String(params[name]))
}
export function pluralMessage(locale,namespace,key,count,params={}){
  const form=new Intl.PluralRules(normalizeLocale(locale)).select(count)
  const translated=arabicMessages[namespace]?.[key]?.[form]??arabicMessages[namespace]?.[key]?.other
  if(normalizeLocale(locale)==='ar-EG'&&translated)return translated.replace(/\{count\}/g,formatNumber(locale,count))
  return translate(locale,namespace,form==='one'?params.one??key:params.other??key,{...params,count:formatNumber(locale,count)})
}
export function formatNumber(locale,value,options={}){return value==null?translate(locale,'common','Unavailable'):new Intl.NumberFormat(normalizeLocale(locale),{maximumFractionDigits:6,...options}).format(value)}
export function formatMoney(locale,value){return formatNumber(locale,value,{style:'currency',currency:'EGP'})}
export function formatPercent(locale,fraction,options={}){return formatNumber(locale,fraction,{style:'percent',maximumFractionDigits:2,...options})}
export function formatDate(locale,value,options={dateStyle:'medium'}){
  if(value==null||value==='')return translate(locale,'common','Unavailable')
  const date=new Date(/^\d{4}-\d{2}-\d{2}$/.test(value)?value+'T12:00:00Z':value)
  return Number.isNaN(date.getTime())?translate(locale,'common','Unavailable'):new Intl.DateTimeFormat(normalizeLocale(locale),{...options,timeZone:'Africa/Cairo'}).format(date)
}
export function roleLabel(locale,code){return normalizeLocale(locale)==='ar-EG'&&arabicMessages.roles[code]?arabicMessages.roles[code]:String(code||'USER').replaceAll('_',' ').toLowerCase().replace(/\b\w/g,c=>c.toUpperCase())}
export function statusLabel(locale,code){const upper=String(code||'UNKNOWN').toUpperCase();return normalizeLocale(locale)==='ar-EG'&&arabicMessages.status[upper]?arabicMessages.status[upper]:upper.replaceAll('_',' ').toLowerCase()}
const standardUnits={EA:'قطعة',EACH:'قطعة',PCS:'قطعة',PIECE:'قطعة',KG:'كجم',KILOGRAM:'كجم',G:'جم',GRAM:'جم',L:'لتر',LITER:'لتر',LITRE:'لتر',ML:'مل',BOX:'علبة',CARTON:'كرتونة',CASE:'عبوة',M:'متر',M3:'م³', 'M³':'م³'}
export function unitLabel(locale,value){return normalizeLocale(locale)==='ar-EG'?(standardUnits[String(value??'').trim().toUpperCase()]??value):value}
export function localizedError(locale,message){return translate(locale,'common',message,{},false)===message?translate(locale,'auth',message,{},false):translate(locale,'common',message,{},false)}
