const KEY='distribumind-added-records'
export function addRecord(moduleKey,record){const all=JSON.parse(localStorage.getItem(KEY)||'{}');all[moduleKey]=[record,...(all[moduleKey]||[])];localStorage.setItem(KEY,JSON.stringify(all))}
