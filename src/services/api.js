const API_BASE=import.meta.env.VITE_API_BASE_URL||'http://localhost:8080/api'
import { getToken, logout } from './auth'
export async function apiRequest(path,options={}) {
 const response=await fetch(`${API_BASE}${path}`,{...options,headers:{'Content-Type':'application/json',...(getToken()?{Authorization:`Bearer ${getToken()}`}:{ }),...(options.headers||{})}})
 if(response.status===401){logout();window.location.href='/login';throw new Error('Session expired')}
 if(!response.ok){const message=await response.text();throw new Error(message||`Request failed (${response.status})`)}
 if(response.status===204)return null
 return response.json()
}
// Example: apiRequest('/products?page=0&size=20')
