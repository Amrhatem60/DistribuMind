import test from 'node:test'
import assert from 'node:assert/strict'
import {riskReference,stressVariant,addSupplier,renameSupplier,removeSupplier,riskFromPurchase,riskFromWhatIf} from './riskInputs.js'

test('stress assumptions change explicit terms and clear probability weights',()=>{
  const base=riskReference('robust');const result=stressVariant(base,'combined');const adverse=result.scenarios.at(-1)
  assert.equal(adverse.demand,120);assert.equal(adverse.terms['Supplier A'].price,1.15);assert.equal(adverse.terms['Supplier A'].leadDays,12);assert.equal(adverse.storage,400);assert.equal(adverse.terms['Supplier A'].capacity,400)
  assert.ok(result.scenarios.every(row=>row.probability===null));assert.equal(base.scenarios[0].probability,.5)
})
test('supplier row changes preserve matching scenario terms and fixed order keys',()=>{
  const plan=addSupplier(riskReference('stress'));const label=plan.suppliers[0].name;const next=renameSupplier(plan,0,'New supplier');assert.equal(next.scenarios[0].terms['New supplier'].price,null);assert.equal(next.fixedOrders['New supplier'],null);assert.ok(!(label in next.scenarios[0].terms));assert.equal(removeSupplier(next,0).suppliers.length,0)
})
test('purchase handoff preserves solver quantities and unknown assumptions',()=>{
  const form={products:[{unit:'EA',available:10,demand:100,storagePerUnit:2}],offers:[{supplier:'A',eligible:true,minimum:0,multiple:1,fixedOrderCost:0,unitCost:2,transportPerUnit:1,capacity:100,leadDays:null}],storageCapacity:100,budget:null,deadlineDays:null}
  const plan=riskFromPurchase(form,[{supplier:'A',quantity:90}]);assert.equal(plan.fixedOrders.A,90);assert.equal(plan.scenarios[0].storage,50);assert.equal(plan.scenarios[0].budget,null);assert.equal(plan.scenarios[0].terms.A.leadDays,null);assert.equal(plan.scenarios[0].contributionPerServedUnit,null)
})

test('What-If demand handoff preserves baseline stock and requires horizon confirmation',()=>{
  const result={unit:'EA',alternatives:[{name:'Adverse',metrics:[{name:'Available stock',baselineValue:100,proposedValue:120},{name:'Demand quantity',baselineValue:100,proposedValue:140}]}]}
  const plan=riskFromWhatIf(result);assert.equal(plan.openingAvailable,100);assert.equal(plan.scenarios[0].demand,100);assert.equal(plan.scenarios[1].demand,140);assert.equal(plan.scenarios[1].horizonDays,null);assert.equal(plan.scenarios[1].probability,null)
})
