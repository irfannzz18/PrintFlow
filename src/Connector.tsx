import{useEffect,useState}from'react';
import{QRCodeSVG}from'qrcode.react';
import{io}from'socket.io-client';
import{Printer,RefreshCw,CheckCircle2,FileText,Unplug}from'lucide-react';
const API=import.meta.env.VITE_API_URL||'https://printflow-6gzw.onrender.com';
type Job={id:string;token:string;fileName:string;fileUrl:string;price:number;status:string;paper:string;color:string;sides:string;copies:number};
const socket=io(API,{autoConnect:true});
export default function Connector(){
 const[shopId,setShopId]=useState(localStorage.getItem('pf-connector-shop')||'');
 const[printerName,setPrinterName]=useState(localStorage.getItem('pf-connector-printer')||'');
 const[busy,setBusy]=useState(false);
 const[connected,setConnected]=useState(false);
 const[device,setDevice]=useState<any>(null);
 const[note,setNote]=useState('Connect a printer to create this shop’s unique customer QR code.');
 const[jobs,setJobs]=useState<Job[]>([]);
 async function load(id:string){try{const r=await fetch(API+'/api/shops/'+encodeURIComponent(id)+'/jobs');if(r.ok)setJobs(await r.json())}catch{setNote('Could not sync jobs. Check internet connection.')}}
 useEffect(()=>{if(!shopId)return;socket.emit('shop:join',shopId);void load(shopId);const incoming=(j:Job)=>setJobs(old=>[j,...old.filter(x=>x.id!==j.id)]);socket.on('job:new',incoming);socket.on('job:status',()=>void load(shopId));return()=>{socket.off('job:new',incoming);socket.off('job:status')}},[shopId]);
 async function connect(){setNote('Printer pairing is handled by the native PrintFlow Connector APK. Open that app to discover and connect your Bluetooth printer. This page keeps your shop QR and incoming print queue visible.');}
 function disconnect(){try{device?.gatt?.disconnect()}catch{}setConnected(false);setNote('Printer disconnected. Your shop QR and job history are still available.')}
 async function print(j:Job){try{const w=window.open(j.fileUrl.startsWith('http')?j.fileUrl:API+j.fileUrl,'_blank');if(!w){setNote('Allow pop-ups to open the print document.');return}w.addEventListener('load',()=>w.print())}catch{setNote('Could not open the print job.')}}
 return <main className="pf-connector"><header><div className="pf-connector-brand"><img src="/printflow-logo.svg" alt=""/><div><b>PrintFlow Connector</b><small>SHOP PRINTER LINK</small></div></div><span className="pf-connector-live"><i/> ONLINE</span></header><section className="pf-connector-hero"><span className="pf-connector-kicker">PRINTER CONNECTOR</span><h1>Connect once.<br/>Receive print jobs.</h1><p>Connect the shop printer, display its unique QR code, and receive customer files through the internet.</p><button disabled={busy} onClick={()=>void connect()}><Printer size={20}/>{busy?'Connecting…':'Connect printer'}</button><small>{note}</small></section>{shopId&&<><section className="pf-connector-card pf-connector-qr"><div><span className="pf-connector-kicker">CUSTOMER SHOP QR</span><h2>{shopId}</h2><p>Customers scan this QR in PrintFlow to send a print job to this shop.</p></div><div className="pf-connector-qrbox"><QRCodeSVG value={'https://printflow-6gzw.onrender.com/?shop='+shopId} size={190} level="H" includeMargin/></div><div className="pf-connector-state"><CheckCircle2/> {printerName||'Printer'} · {connected?'Connected':'Disconnected'}{connected&&<button className="pf-connector-disconnect" onClick={disconnect}><Unplug size={15}/> Disconnect</button>}</div></section><section className="pf-connector-card"><div className="pf-connector-jobs-head"><div><span className="pf-connector-kicker">LIVE QUEUE</span><h2>Incoming print jobs</h2></div><button onClick={()=>void load(shopId)}><RefreshCw size={16}/> Refresh</button></div>{jobs.filter(j=>j.status!=='completed').length?jobs.filter(j=>j.status!=='completed').map(j=><article className="pf-connector-job" key={j.id}><FileText/><div><b>{j.fileName}</b><small>{j.token} · {j.paper} · {j.copies} copies · {j.color}</small><small>Payment status: {j.status}</small></div><button onClick={()=>void print(j)}>Open print</button></article>):<p className="pf-connector-empty">No print jobs yet. Keep this page open while customers scan the QR.</p>}</section></>}</main>
}