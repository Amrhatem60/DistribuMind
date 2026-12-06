import { Navigate, Route, Routes } from 'react-router-dom'
import Login from '../features/auth/Login'
import Dashboard from '../features/dashboard/Dashboard'
import { Shell } from './Shell'
import { ModulePage } from '../features/modules/ModulePage'
import { isLoggedIn } from '../services/auth'

const modules = [
  ['products','Products'],['categories','Categories'],['suppliers','Suppliers'],['customers','Customers'],
  ['warehouses','Warehouses'],['purchase-orders','Purchase Orders'],['goods-receipts','Goods Receipts'],
  ['inventory','Inventory'],['price-lists','Price Lists'],['sales-orders','Sales Orders'],
  ['fulfilment','Fulfilment'],['invoices','Invoices'],['payments','Payments'],
  ['deliveries','Delivery Plans'],['vehicles','Vehicles'],['returns','Returns'],
  ['demand-planning','Demand Planning'],['profitability','Profitability'],['what-if','What-If Scenarios'],
  ['users','Users'],['roles','Roles'],['audit-log','Audit Log']
]
function Guard({ children }) { return isLoggedIn() ? children : <Navigate to="/login" replace /> }
export default function App() {
  return <Routes>
    <Route path="/login" element={<Login />} />
    <Route path="/" element={<Guard><Shell /></Guard>}>
      <Route index element={<Dashboard />} />
      {modules.map(([path,title]) => <Route key={path} path={path} element={<ModulePage moduleKey={path} title={title} />} />)}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Route>
  </Routes>
}