export const mockData = {
 products:[
  {'Product name':'Premium Basmati Rice 5kg','SKU':'PRD-001','Category':'Grains','Unit':'Bag','Price':'$18.50','Stock':'420'},
  {'Product name':'Sunflower Oil 1L','SKU':'PRD-002','Category':'Cooking Oil','Unit':'Bottle','Price':'$3.20','Stock':'12'},
  {'Product name':'Tomato Paste 400g','SKU':'PRD-003','Category':'Canned Food','Unit':'Can','Price':'$1.80','Stock':'860'},
  {'Product name':'All-purpose Flour 1kg','SKU':'PRD-004','Category':'Grains','Unit':'Bag','Price':'$2.10','Stock':'540'}
 ],
 categories:[{'Category name':'Grains','Products':'18','Status':'Active'},{'Category name':'Cooking Oil','Products':'12','Status':'Active'},{'Category name':'Canned Food','Products':'24','Status':'Active'}],
 suppliers:[
  {'Supplier name':'Global Foods Co.','Contact':'Omar Hassan','Email':'sales@globalfoods.test','Phone':'+20 100 555 0182','Status':'Active'},
  {'Supplier name':'Fresh Harvest Ltd.','Contact':'Mona Adel','Email':'orders@freshharvest.test','Phone':'+20 100 555 0183','Status':'Active'},
  {'Supplier name':'United Packaging','Contact':'Ali Samir','Email':'hello@unitedpack.test','Phone':'+20 100 555 0184','Status':'Pending'}
 ],
 customers:[
  {'Customer name':'Al Noor Markets','Contact':'Sara Khaled','Email':'sara@alnoor.test','Credit limit':'$20,000','Balance':'$4,250','Status':'Active'},
  {'Customer name':'Delta Supplies','Contact':'Mahmoud Tarek','Email':'m.tarek@delta.test','Credit limit':'$15,000','Balance':'$8,100','Status':'Active'},
  {'Customer name':'City Wholesale','Contact':'Nour Ali','Email':'nour@city.test','Credit limit':'$12,000','Balance':'$1,760','Status':'Active'}
 ],
 warehouses:[{'Warehouse name':'Main Warehouse','Location':'6th of October','Manager':'Ahmed Fathy','Capacity':'85%','Status':'Active'},{'Warehouse name':'Alexandria Hub','Location':'Alexandria','Manager':'Mariam Adel','Capacity':'62%','Status':'Active'}],
 'purchase-orders':[{'PO number':'PO-2026-0821','Supplier':'Global Foods Co.','Order date':'04 Dec 2026','Total':'$8,120','Status':'Awaiting receipt'},{'PO number':'PO-2026-0820','Supplier':'Fresh Harvest Ltd.','Order date':'03 Dec 2026','Total':'$5,460','Status':'Approved'}],
 'goods-receipts':[{'Receipt ID':'GR-2026-0412','Purchase order':'PO-2026-0820','Warehouse':'Main Warehouse','Received date':'05 Dec 2026','Status':'Received'}],
 inventory:[{'Product':'Premium Basmati Rice 5kg','SKU':'PRD-001','Warehouse':'Main Warehouse','On hand':'420','Reserved':'35','Available':'385'},{'Product':'Sunflower Oil 1L','SKU':'PRD-002','Warehouse':'Main Warehouse','On hand':'12','Reserved':'4','Available':'8'},{'Product':'Tomato Paste 400g','SKU':'PRD-003','Warehouse':'Alexandria Hub','On hand':'860','Reserved':'80','Available':'780'}],
 'price-lists':[{'Price list':'Standard Wholesale','Customer group':'All customers','Currency':'USD','Products':'54','Status':'Active'}],
 'sales-orders':[{'Order number':'SO-2026-1048','Customer':'Al Noor Markets','Order date':'05 Dec 2026','Total':'$4,850','Status':'Confirmed'},{'Order number':'SO-2026-1047','Customer':'Delta Supplies','Order date':'05 Dec 2026','Total':'$2,340','Status':'Processing'},{'Order number':'SO-2026-1046','Customer':'City Wholesale','Order date':'04 Dec 2026','Total':'$1,760','Status':'Delivered'}],
 fulfilment:[{'Order number':'SO-2026-1047','Warehouse':'Main Warehouse','Items':'8','Assigned to':'Hany Mostafa','Status':'Processing'}],
 invoices:[{'Invoice number':'INV-2081','Customer':'Delta Supplies','Issue date':'01 Dec 2026','Due date':'02 Dec 2026','Amount':'$3,200','Status':'Overdue'},{'Invoice number':'INV-2080','Customer':'Al Noor Markets','Issue date':'03 Dec 2026','Due date':'17 Dec 2026','Amount':'$4,850','Status':'Pending'}],
 payments:[{'Payment ID':'PAY-1102','Customer':'City Wholesale','Date':'05 Dec 2026','Method':'Bank transfer','Amount':'$1,760','Status':'Paid'}],
 deliveries:[{'Plan ID':'DP-2026-091','Delivery date':'06 Dec 2026','Vehicle':'TRK-014','Stops':'6','Status':'Planned'}],
 vehicles:[{'Vehicle':'Delivery Truck 14','Plate number':'ABC-1234','Driver':'Hany Mostafa','Capacity':'3.5 tons','Status':'Active'}],
 returns:[{'Return ID':'RET-2026-031','Customer':'Al Noor Markets','Order':'SO-2026-1039','Request date':'04 Dec 2026','Status':'Pending review'}],
 'demand-planning':[{'Product':'Sunflower Oil 1L','Warehouse':'Main Warehouse','Forecast demand':'180','Suggested reorder':'220','Confidence':'High'}],
 profitability:[{'Product / Customer':'Premium Basmati Rice','Revenue':'$12,400','Cost':'$8,060','Gross profit':'$4,340','Margin':'35%'}],
 'what-if':[{'Scenario':'Increase wholesale price by 3%','Created by':'Rahma Yasser','Last updated':'04 Dec 2026','Status':'Draft'}],
 users:[{'Name':'Rahma Yasser','Email':'rahma@distribumind.test','Role':'Administrator','Last active':'Just now','Status':'Active'},{'Name':'Warehouse Officer','Email':'warehouse@distribumind.test','Role':'Warehouse','Last active':'Today','Status':'Active'}],
 roles:[{'Role':'Administrator','Description':'Full system access','Users':'1','Access level':'Full'},{'Role':'Sales Representative','Description':'Customer and sales operations','Users':'4','Access level':'Limited'}],
 'audit-log':[{'Date & time':'05 Dec 2026, 10:42','User':'Rahma Yasser','Action':'Updated product','Module':'Catalog','Record':'PRD-002'}]
}