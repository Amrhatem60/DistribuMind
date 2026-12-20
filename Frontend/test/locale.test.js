import test from 'node:test'
import assert from 'node:assert/strict'
import {normalizeLocale,directionFor,translate,missingTranslations,pluralMessage,formatNumber,formatMoney,formatPercent,formatDate,roleLabel,statusLabel,unitLabel,metadataLabel,arabicValidationMessage} from '../src/i18n/locale.js'

test('locale fallback, direction, namespace and interpolation',()=>{
  assert.equal(normalizeLocale('unknown'),'en')
  assert.equal(directionFor('ar-EG'),'rtl')
  assert.equal(directionFor('en'),'ltr')
  assert.equal(translate('ar-EG','shell','Products'),'المنتجات')
  assert.equal(translate('ar-EG','common','Page {page} of {total}',{page:1,total:2}),'صفحة 1 من 2')
  assert.equal(translate('ar-EG','common','Missing fixture'),'Missing fixture')
  assert.ok(missingTranslations().includes('common:Missing fixture'))
})
test('Arabic plural categories and English fallback',()=>{
  const forms=[0,1,2,3,11,100].map(count=>pluralMessage('ar-EG','notifications','notificationDelivered',count))
  assert.equal(new Set(forms).size,6)
  assert.equal(pluralMessage('en','notifications','notificationDelivered',2,{one:'{count} recipient',other:'{count} recipients'}),'2 recipients')
})
test('business formatting preserves values and uses Cairo dates',()=>{
  assert.equal(formatNumber('ar-EG',1234),'1,234')
  assert.match(formatMoney('en',3100),/3,100\.00/)
  assert.match(formatMoney('ar-EG',3100),/3,100\.00/)
  assert.match(formatPercent('ar-EG',0.3),/30/)
  assert.match(formatDate('ar-EG','2026-12-14',{dateStyle:'short'}),/14/)
  assert.doesNotMatch(formatDate('ar-EG','2026-12-14',{dateStyle:'short'}),/[\u0660-\u0669\u06f0-\u06f9]/)
  assert.equal(formatDate('en','2026-12-14T23:30:00Z',{dateStyle:'short'}),'12/15/26')
  assert.equal(roleLabel('ar-EG','MANAGER'),'المدير')
  assert.equal(statusLabel('ar-EG','OVERDUE'),'متأخرة السداد')
})

test('operational language uses centralized business vocabulary and preserves unfamiliar unit codes',()=>{
  assert.equal(translate('ar-EG','operations','Allocate receiving quantities'),'توزيع كميات الاستلام')
  assert.equal(statusLabel('ar-EG','PACKED'),'تمت التعبئة')
  assert.equal(unitLabel('ar-EG','KG'),'كجم')
  assert.equal(unitLabel('ar-EG','CUSTOM-12'),'CUSTOM-12')
  assert.equal(unitLabel('en','EA'),'EA')
})
test('BI suite vocabulary preserves English and raw business names',()=>{
  for(const phrase of ['Generate forecast','Compare scenarios','Solve scenario','Objective value','Expected Contribution','Inventory Carrying Value']){
    assert.equal(translate('en','biSuite',phrase),phrase)
    assert.match(translate('ar-EG','biSuite',phrase),/\p{Script=Arabic}/u)
  }
  assert.equal(translate('ar-EG','biSuite','Owner-entered scenario XYZ'), 'Owner-entered scenario XYZ')
  assert.match(translate('ar-EG','biSuite','Quantity ({unit})',{unit:'KG'}),/KG/)
})

test('planning metadata and Arabic native validation retain literal bounds and codes',()=>{
  assert.match(metadataLabel('ar-EG','purchasePerOrder'),/\p{Script=Arabic}/u)
  assert.match(metadataLabel('ar-EG','ALL_UNITS'),/\p{Script=Arabic}/u)
  assert.equal(metadataLabel('en','purchasePerOrder'),'Purchase Per Order')
  assert.match(arabicValidationMessage({validity:{rangeUnderflow:true},min:'0'}),/0/)
  assert.equal(arabicValidationMessage({validity:{valid:true}}),'')
  assert.equal(arabicValidationMessage({validity:{customError:true}}),'')
})
