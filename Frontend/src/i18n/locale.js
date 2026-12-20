import { coverageArabic } from './coverageArabic.js'
import { arabicMessages } from './messages.js'
export const LOCALE_KEY='distribumind_locale'
export const normalizeLocale=value=>value==='ar-EG'?'ar-EG':'en'
export const directionFor=locale=>normalizeLocale(locale)==='ar-EG'?'rtl':'ltr'
const missing=new Set()
const labelIndex=new Map()
for (const section of [...Object.values(arabicMessages),coverageArabic]) {
  for (const [key,value] of Object.entries(section)) {
    if(typeof value==='string'&&!labelIndex.has(key.toLowerCase()))labelIndex.set(key.toLowerCase(),value)
  }
}
// Use for system-defined field names and enum codes, never for business record names.
export function metadataLabel(locale,key){
  if(key==null)return translate(locale,'common','Unavailable')
  const text=String(key)
  const words=text.replaceAll('_',' ').replace(/([a-z0-9])([A-Z])/g,'$1 $2')
  if(normalizeLocale(locale)!=='ar-EG')return words.replace(/^./,c=>c.toUpperCase())
  return labelIndex.get(text.toLowerCase())??labelIndex.get(words.toLowerCase())??words
}
const messagePatterns=[
  [/^Requires at least (\d+) periods in every fitting prefix\.$/,m=>`يتطلب ${m[1]} فترة على الأقل في كل مجموعة تدريب.`],
  [/^Current · (\d{4}-\d{2}-\d{2}) Cairo · (.+)$/,m=>`حالي · ${m[1]} القاهرة · ${m[2]==='authorized scope'?'النطاق المصرح به':m[2]}`],
  [/^Issued invoices less posted credits\. Growth compares (\d{4}-\d{2}-\d{2}) through (\d{4}-\d{2}-\d{2}), a period of the same length\.$/,m=>`الفواتير الصادرة مطروحًا منها الإشعارات الدائنة المرحلة. يقارن النمو بالفترة المماثلة من ${m[1]} إلى ${m[2]}.`],
  [/^Activity · (\d{4}-\d{2}-\d{2}) to (\d{4}-\d{2}-\d{2})$/,m=>`النشاط · ${m[1]} إلى ${m[2]}`],
  [/^Current position · (.+)$/,m=>`الوضع الحالي · ${m[1]}`],
  [/^vs (\d{4}-\d{2}-\d{2}) to (\d{4}-\d{2}-\d{2})$/,m=>`مقارنة بالفترة ${m[1]} إلى ${m[2]}`],
  [/^([\d,.]+) entries lack cost evidence$/,m=>`${m[1]} بندًا دون إثبات تكلفة`],
  [/^Margin (.+)$/,m=>`هامش المساهمة ${m[1]}`],
  [/^(.+) overdue$/,m=>`${m[1]} متأخر السداد`],
  [/^Partial · ([\d,.]+) balances lack valuation$/,m=>`جزئي · ${m[1]} رصيدًا دون تقييم`],
  [/^Net sales in the previous equal-length period · (.+)$/,m=>`صافي المبيعات في الفترة السابقة المماثلة · ${m[1]}`],
  [/^Current aging as of (.+) · Cairo$/,m=>`أعمار الذمم حتى ${m[1]} · القاهرة`],
  [/^(.+) must be nonnegative\.$/,m=>`يجب ألا تكون قيمة ${metadataLabel('ar-EG',m[1])} سالبة.`],
  [/^(.+) must be a whole number\.$/,m=>`يجب أن تكون قيمة ${metadataLabel('ar-EG',m[1])} عددًا صحيحًا.`],
  [/^(.+) must be greater than zero\.$/,m=>`يجب أن تكون قيمة ${metadataLabel('ar-EG',m[1])} أكبر من صفر.`],
  [/^(.+) must be a number within ±1 billion with up to six decimal places\.$/,m=>`يجب أن تكون قيمة ${metadataLabel('ar-EG',m[1])} رقمًا ضمن ±1 مليار وبحد أقصى 6 منازل عشرية.`],
  [/^Resource (.+)$/,m=>`المورد ${m[1]}`],
  [/^Supply · (.+)$/,m=>`التوريد · ${m[1]}`],
  [/^Demand · (.+)$/,m=>`الطلب · ${m[1]}`],
]
function patternedMessage(key){for(const [pattern,render] of messagePatterns){const match=key.match(pattern);if(match)return render(match)}return undefined}

export function missingTranslations(){return [...missing]}
export function translate(locale,namespace,key,params={},detect=true){
  if(typeof key!=='string')return key
  let message=key
  if(normalizeLocale(locale)==='ar-EG'){
    const found=arabicMessages[namespace]?.[key]??arabicMessages.common[key]??arabicMessages.shell[key]??arabicMessages.operations[key]??arabicMessages.invoice[key]??arabicMessages.analytics[key]??arabicMessages.biSuite[key]??coverageArabic[key]??patternedMessage(key)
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
export function formatNumber(locale,value,options={}){return value==null?translate(locale,'common','Unavailable'):new Intl.NumberFormat(normalizeLocale(locale),{maximumFractionDigits:6,...options,numberingSystem:'latn'}).format(value)}
export function formatMoney(locale,value){return formatNumber(locale,value,{style:'currency',currency:'EGP'})}
export function formatPercent(locale,fraction,options={}){return formatNumber(locale,fraction,{style:'percent',maximumFractionDigits:2,...options})}
export function formatDate(locale,value,options={dateStyle:'medium'}){
  if(value==null||value==='')return translate(locale,'common','Unavailable')
  const date=new Date(/^\d{4}-\d{2}-\d{2}$/.test(value)?value+'T12:00:00Z':value)
  return Number.isNaN(date.getTime())?translate(locale,'common','Unavailable'):new Intl.DateTimeFormat(normalizeLocale(locale),{...options,numberingSystem:'latn',timeZone:'Africa/Cairo'}).format(date)
}
export function roleLabel(locale,code){return normalizeLocale(locale)==='ar-EG'&&arabicMessages.roles[code]?arabicMessages.roles[code]:String(code||'USER').replaceAll('_',' ').toLowerCase().replace(/\b\w/g,c=>c.toUpperCase())}
export function statusLabel(locale,code){const upper=String(code||'UNKNOWN').toUpperCase();return normalizeLocale(locale)==='ar-EG'?(arabicMessages.status[upper]??labelIndex.get(upper.toLowerCase())??upper.replaceAll('_',' ').toLowerCase()):upper.replaceAll('_',' ').toLowerCase()}
const standardUnits={EA:'قطعة',EACH:'قطعة',PCS:'قطعة',PIECE:'قطعة',KG:'كجم',KILOGRAM:'كجم',G:'جم',GRAM:'جم',L:'لتر',LITER:'لتر',LITRE:'لتر',ML:'مل',BOX:'علبة',CARTON:'كرتونة',CASE:'عبوة',M:'متر',M3:'م³', 'M³':'م³'}
export function unitLabel(locale,value){return normalizeLocale(locale)==='ar-EG'?(standardUnits[String(value??'').trim().toUpperCase()]??value):value}
export function localizedError(locale,message){return translate(locale,'common',message,{},false)===message?translate(locale,'auth',message,{},false):translate(locale,'common',message,{},false)}

// Native browser validation preserves the original constraints and supplies Arabic messages.
export function arabicValidationMessage(element){
  const v=element.validity
  if(!v||v.valid||v.customError)return ''
  const t=(key,params)=>translate('ar-EG','common',key,params)
  if(v.valueMissing)return t('This field is required.')
  if(v.typeMismatch&&element.type==='email')return t('Enter a valid email address.')
  if(v.badInput)return t('Enter a valid number.')
  if(v.rangeUnderflow)return t('The minimum permitted value is {min}.',{min:element.min})
  if(v.rangeOverflow)return t('The maximum permitted value is {max}.',{max:element.max})
  if(v.tooShort)return t('Enter at least {min} characters.',{min:element.minLength})
  if(v.tooLong)return t('Enter no more than {max} characters.',{max:element.maxLength})
  if(v.stepMismatch)return t('Enter a value in the permitted increment.')
  if(v.patternMismatch)return t('Enter a value in the required format.')
  return t('Enter a valid value.')
}
