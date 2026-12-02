const {randomBytes}=require('node:crypto');
const {hash,rpc}=require('../lib/access');
module.exports=async function pair(req,res){
 res.setHeader('Cache-Control','no-store');
 if(req.method!=='POST') return res.status(405).json({error:'metodo'});
 const code=typeof req.body?.code==='string'?req.body.code.replace(/[\s-]/g,'').toUpperCase():'';
 if(!/^[A-HJ-NP-Z2-9]{8}$/.test(code)) return res.status(400).json({error:'codigo'});
 const token=randomBytes(32).toString('hex');
 try {
 const status=await rpc('roxy_car_access',{op:'pair',credential:hash(code),device_hash:hash(token),ip_hash:hash(String(req.headers['x-vercel-forwarded-for']||'unknown').split(',')[0].trim())});
 return res.status(status).json(status===200?{token}:{error:'emparejamiento'});
 }catch{return res.status(503).json({error:'servidor_no_disponible'})}
};