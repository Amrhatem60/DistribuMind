const TOKEN='distribumind_demo_token'
export function login(email,password){if(email==='admin@distribumind.com'&&password==='demo123'){localStorage.setItem(TOKEN,'demo-session');return true}return false}
export function logout(){localStorage.removeItem(TOKEN)}
export function isLoggedIn(){return Boolean(localStorage.getItem(TOKEN))}
export function getToken(){return localStorage.getItem(TOKEN)}
