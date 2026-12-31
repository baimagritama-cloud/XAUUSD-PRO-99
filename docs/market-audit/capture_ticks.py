import asyncio, json, time, datetime, urllib.request, urllib.parse, os
import websockets
END=time.time()+int(os.environ.get("CAPTURE_SECONDS","360"))
def now():return time.time_ns()//1_000_000
async def capture():
 req=urllib.request.Request('https://biquote.io/hubs/tick/negotiate?negotiateVersion=1',data=b'',method='POST')
 with urllib.request.urlopen(req,timeout=12) as r: detail=json.load(r)
 token=detail.get('connectionToken') or detail.get('connectionId')
 if not token: raise RuntimeError('No negotiation token')
 uri='wss://biquote.io/hubs/tick?id='+urllib.parse.quote(token,safe='')
 async with websockets.connect(uri,open_timeout=12,ping_interval=15) as ws:
  await ws.send('{"protocol":"json","version":1}\x1e')
  reply=await asyncio.wait_for(ws.recv(),10)
  assert '{}' in reply
  await ws.send(json.dumps({'type':1,'target':'Subscribe','arguments':[['XAUUSD']]})+'\x1e')
  print('SignalR subscribed',flush=True)
  count=0
  with open(os.environ.get('TICKS_FILE','live_ticks.tsv'),'w',buffering=1) as out:
   while time.time()<END:
    try: msg=await asyncio.wait_for(ws.recv(),timeout=12)
    except asyncio.TimeoutError:
     print('STREAM_GAP',now(),flush=True);break
    received=now()
    for s in msg.split('\x1e'):
     if not s:continue
     try:m=json.loads(s)
     except Exception:continue
     if m.get('type')!=1 or m.get('target','').lower()!='receivetick':continue
     p=m['arguments'][0]
     try:
      if p.get('symbol','').upper()!='XAUUSD' or p.get('stale')==True:continue
      bid,ask,mid=float(p['bid']),float(p['ask']),float(p['mid'])
      t=int(datetime.datetime.fromisoformat(p['timestamp'].replace('Z','+00:00')).timestamp()*1000)
      age=float(p.get('quoteAgeSeconds',max(0,(received-t)/1000)))
      if not (0<bid<=mid<=ask and 0<=age<=15 and -2000<=received-t<=15000):continue
      # Reject source time ahead of receipt: exact evidence only, no fabricated timestamps.
      if t>received:continue
     except Exception:continue
     out.write(f'{t}\t{received}\t{mid}\n');count+=1
     if count==1: print('provider keys',sorted(p.keys()),'timestamp sample',p['timestamp'],flush=True)
     if count==1 or count%25==0: print('valid ticks',count,datetime.datetime.fromtimestamp(t/1000,datetime.timezone.utc),flush=True)
  print('capture completed',count,flush=True)
asyncio.run(capture())
