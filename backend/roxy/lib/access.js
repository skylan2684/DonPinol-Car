const {createHash}=require('node:crypto');
function hash(value){return createHash('sha256').update(value).digest('hex')}
async function rpc(name,params){
 const response=await fetch(process.env.ROXY_DB_URL+'/rest/v1/rpc/'+name,{method:'POST',headers:{apikey:process.env.ROXY_DB_PUBLIC,'Content-Type':'application/json'},body:JSON.stringify({...params,secret:process.env.ROXY_DB_SECRET}),signal:AbortSignal.timeout(5000)});
 if(!response.ok) throw Error('database unavailable');
 const status=await response.json();
 if(![200,400,401,404,410,429].includes(status)) throw Error('database unavailable');
 return status;
}
module.exports={hash,rpc};