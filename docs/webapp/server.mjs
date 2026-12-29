#!/usr/bin/env node
/**
 * 朝夕 Zhaoxi · 跨端主机（Windows / macOS / Linux 通用，零依赖 Node 18+）
 *
 * 作用：
 *  1. 在 http://本机IP:8765/ 提供网页版朝夕（手机 / 电脑 / 平板浏览器打开即用）；
 *  2. 充当「一起专注」局域网房主，接口与 Android 版 WorldService 完全兼容：
 *     /state、/api/join、/api/heartbeat 的 JSON 字段一致，Android 同学可直接填 IP:端口 加入；
 *     同时本服务新增 /api/host 给网页端房主同步倒计时，Android 同学和网页同学看到的是同一个房间。
 *
 * 用法：node server.mjs [--port 8765] [--open]
 */
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { spawn } from 'node:child_process';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const World = require('./world.js');
import { handleAiApi } from './ai_proxy.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const args = process.argv.slice(2);
const portArg = args.indexOf('--port');
const START_PORT = portArg >= 0 ? parseInt(args[portArg + 1], 10) || 8765 : (parseInt(process.env.PORT || '', 10) || 8765);
const AUTO_OPEN = args.includes('--open');
const PEER_TIMEOUT = 25000;
const HOST_STALE = 12000;

const MIME = {'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.mjs':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.json':'application/json; charset=utf-8','.png':'image/png','.jpg':'image/jpeg','.svg':'image/svg+xml','.webmanifest':'application/manifest+json; charset=utf-8','.ico':'image/x-icon','.txt':'text/plain; charset=utf-8','.md':'text/markdown; charset=utf-8'};

const peers = new Map(); // name -> {name, level, minutes, task, focusing, source, seen}
const avatars = new Map(); // id -> {id,name,x,y,dir,moving,action,color,focus,source,level,minutes,seen}
const AVATAR_TTL = 18000;
function normScene(v){ const s=String(v||'TOWN').toUpperCase().replace(/[^A-Z_]/g,''); return s||'TOWN'; }
function avatarList(){
  const now=Date.now();
  for(const [k,v] of avatars){ if(now-v.seen>AVATAR_TTL) avatars.delete(k); }
  return [...avatars.values()].sort((a,b)=>String(a.id).localeCompare(String(b.id))).slice(0,80).map(v=>({id:v.id,name:v.name,level:v.level||1,minutes:v.minutes||0,x:v.x,y:v.y,dir:v.dir||1,moving:!!v.moving,action:v.action||'',color:v.color||'#2F8F83',focusing:!!v.focus,focus:v.focus?1:0,task:v.task||'',source:v.source||'web',scene:v.scene||'TOWN'}));
}
let host = { name:'朝夕主机', level:1, minutes:0, focusing:false, paused:false, remainSec:0, totalSec:0, enforced:false, taskTitle:'', ts:0, x:300, y:186, scene:'TOWN', sceneZh:'朝夕镇' };
function buildHostScene(){
  return {
    scene: host.scene||'TOWN', sceneZh: host.sceneZh||'朝夕镇',
    skin: (world && world.town && world.town.skin) || 'meadow',
    x: host.x, y: host.y, hostId: 'node_host',
    focus: { running:!!(hostAlive()&&host.focusing), paused:!!(hostAlive()&&host.paused), remainSec:host.remainSec||0, totalSec:host.totalSec||0, taskTitle:host.taskTitle||'', enforced:!!host.enforced },
    world: world && typeof world.toJson === 'function' ? undefined : world
  };
}
// 共享世界状态（小镇皮肤 / 小朝 / 互动记录）：房主合并所有加入者的快照，再回传
let world = World.blank();

function lanIPs(){
  const out=[];
  for(const list of Object.values(os.networkInterfaces())) for(const it of list||[]){
    if(it.family==='IPv4' && !it.internal){ out.push(it.address); }
  }
  return out;
}
function hostAlive(){ return host.ts>0 && Date.now()-host.ts<HOST_STALE; }
function roomJson(){
  const now=Date.now();
  for(const [k,v] of peers){ if(now-v.seen>PEER_TIMEOUT) peers.delete(k); }
  const live=hostAlive();
  const participants=[];
  participants.push({name:host.name||'朝夕主机', level:host.level||1, minutes:host.minutes||0, focusing:!!(live&&host.focusing&&!host.paused), task:host.taskTitle||'', source:'web', x:Number.isFinite(host.x)?host.x:300, y:Number.isFinite(host.y)?host.y:186});
  for(const p of [...peers.values()].sort((a,b)=>a.name.localeCompare(b.name,'zh'))){
    participants.push({name:p.name, level:p.level||1, minutes:p.minutes||0, focusing:!!p.focusing, task:p.task||'', source:p.source||'web', x:p.x, y:p.y});
  }
  return {
    name:host.name||'朝夕主机', level:host.level||1, minutes:host.minutes||0, ts:now,
    focusing:!!(live&&host.focusing&&!host.paused), paused:!!(live&&host.paused),
    remainSec: live?(host.remainSec||0):0, totalSec: live?(host.totalSec||0):0,
    enforced: live?!!host.enforced:false, taskTitle:host.taskTitle||'',
    participants, avatars: avatarList(), players: avatarList(), host:'node', hostScene: buildHostScene()
  };
}
function q(url){ const u=new URL(url,'http://x'); return Object.fromEntries(u.searchParams.entries()); }
function num(v,d=0){ const n=parseInt(v,10); return Number.isFinite(n)?n:d; }
function send(res,code,type,body){
  const buf=Buffer.isBuffer(body)?body:Buffer.from(body||'');
  res.writeHead(code,{'Content-Type':type,'Content-Length':buf.length,'Cache-Control':'no-store','Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'GET,POST,OPTIONS','Access-Control-Allow-Private-Network':'true'});
  res.end(buf);
}
function json(res,obj){ send(res,200,'application/json; charset=utf-8',JSON.stringify(obj)); }
function readBody(req,limit=512*1024){
  return new Promise(resolve=>{
    let size=0; const chunks=[];
    req.on('data',c=>{ size+=c.length; if(size>limit){ resolve(''); req.destroy(); return; } chunks.push(c); });
    req.on('end',()=>resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error',()=>resolve(''));
  });
}

const server=http.createServer((req,res)=>{
  if(req.method==='OPTIONS'){ send(res,204,'text/plain',''); return; }
  const u=new URL(req.url,'http://x');
  const route=u.pathname;
  if(route.startsWith('/api/ai/') || route.startsWith('/api/weather/')){
    handleAiApi(req,res,route,readBody).catch(()=>{ try{ json(res,{ok:false,message:'服务繁忙，请稍后再试'}); }catch(e){} });
    return;
  }
  if(route==='/api/avatar'){
    const p=q(req.url); const now=Date.now();
    const name=String(p.name||'同学').trim().slice(0,16)||'同学';
    const id=String(p.id||('web_'+name)).replace(/[^A-Za-z0-9_-]/g,'').slice(0,40)||'anon';
    const numf=(v,d)=>{ const n=parseFloat(v); return Number.isFinite(n)?n:d; };
    const color=/^#[0-9A-Fa-f]{6}$/.test(p.color||'')?p.color:'#2F8F83';
    avatars.set(id,{id,name,x:Math.max(10,Math.min(1270,numf(p.x,236))),y:Math.max(20,Math.min(810,numf(p.y,182))),dir:numf(p.dir,1)<0?-1:1,moving:p.moving==='1',action:String(p.action||'').slice(0,8),color,focus:p.focus==='1'||p.focus==='true',source:p.source==='app'?'app':'web',level:num(p.level,1),minutes:num(p.minutes,0),task:String(p.task||'').slice(0,16),scene:normScene(p.scene),seen:now});
    peers.set(name,{name,level:num(p.level,1),minutes:num(p.minutes,0),task:String(p.task||'').slice(0,16),focusing:p.focus==='1',source:p.source==='app'?'app':'web',seen:now,x:Math.round(numf(p.x,236)),y:Math.round(numf(p.y,182))});
    json(res,{ok:true,ts:now,players:avatarList(),birthdays:[],hostScene:buildHostScene()}); return;
  }
  if(route==='/api/ping'){ json(res,{ok:true,app:'zhaoxi-host',version:'2.14.6',avatar:true,room:hostAlive()}); return; }
  if(route==='/state'){ json(res,roomJson()); return; }
  if(route==='/api/host'){
    const p=q(req.url);
    host={name:(p.name||host.name||'朝夕主机').slice(0,12), level:num(p.level,1), minutes:num(p.minutes,0), focusing:p.focusing==='1', paused:p.paused==='1', remainSec:num(p.remainSec,0), totalSec:num(p.totalSec,0), enforced:p.enforced==='1', taskTitle:(p.taskTitle||'').slice(0,20), ts:Date.now(), x:num(p.hx,host.x||300), y:num(p.hy,host.y||186), scene:normScene(p.scene||host.scene), sceneZh:String(p.sceneZh||host.sceneZh||'朝夕镇').slice(0,12)};
    if(p.hx!==undefined) avatars.set('node_host',{id:'node_host',name:host.name,level:host.level,minutes:host.minutes,focus:host.focusing,task:host.taskTitle,color:'#2F8F83',dir:1,moving:false,action:'',x:host.x,y:host.y,scene:host.scene,source:'app',seen:Date.now()});
    json(res,roomJson()); return;
  }
  if(route==='/api/join'){
    const p=q(req.url); const name=(p.name||'同学').trim().slice(0,8)||'同学';
    const old=peers.get(name)||{};
    peers.set(name,{name, level:old.level||1, minutes:old.minutes||0, task:'', focusing:false, source:'web', seen:Date.now(), x:old.x, y:old.y});
    json(res,roomJson()); return;
  }
  if(route==='/api/world'){
    if(req.method==='POST'){
      readBody(req).then(text=>{
        let incoming=null; try{ incoming=JSON.parse(text); }catch(e){ incoming=null; }
        if(incoming){ world=World.merge(world,incoming); }
        json(res,{ok:true,world});
      });
      return;
    }
    json(res,{ok:true,world});
    return;
  }
  if(route==='/api/heartbeat'){
    const p=q(req.url); const name=(p.name||'同学').trim().slice(0,12)||'同学';
    const old=peers.get(name)||{};
    const gx=p.gx!==undefined?num(p.gx,old.x||236):old.x, gy=p.gy!==undefined?num(p.gy,old.y||182):old.y;
    peers.set(name,{name, level:num(p.level,old.level||1), minutes:num(p.minutes,old.minutes||0), task:(p.task||'').slice(0,20), focusing:p.focus==='1', source:(p.source==='web'?'web':'app'), seen:Date.now(), x:gx, y:gy});
    if(p.gx!==undefined){ const id='legacy_'+name; avatars.set(id,{id,name,x:gx,y:gy,dir:1,moving:false,action:'',color:p.color||'#5B7F8A',focus:p.focus==='1',source:p.source||'web',level:num(p.level,1),minutes:num(p.minutes,0),task:p.task||'',scene:normScene(p.scene),seen:Date.now()}); }
    json(res,roomJson()); return;
  }
  // ----- static files（安全加固：禁止访问 .env 等点开头的隐藏文件、禁止下载服务端源码，防 Key 泄露）
  let rel; try{ rel=decodeURIComponent(route); }catch(e){ send(res,400,'text/plain','bad request'); return; }
  if(rel==='/') rel='/index.html';
  const segs=rel.split(/[\\/]+/).filter(Boolean);
  const base=segs[segs.length-1]||'';
  if(segs.some(seg=>seg.startsWith('.')) || base.endsWith('.mjs') || base==='package.json' || base==='package-lock.json'){
    send(res,403,'text/plain; charset=utf-8','forbidden'); return;
  }
  const file=path.resolve(__dirname,'.'+rel);
  if(!file.startsWith(path.resolve(__dirname)+path.sep)){ send(res,403,'text/plain','forbidden'); return; }
  fs.stat(file,(err,st)=>{
    if(err||!st.isFile()){ send(res,404,'text/plain; charset=utf-8','not found'); return; }
    const ext=path.extname(file).toLowerCase();
    res.writeHead(200,{'Content-Type':MIME[ext]||'application/octet-stream','Content-Length':st.size,'Cache-Control':ext==='.html'?'no-cache':'public, max-age=300'});
    fs.createReadStream(file).pipe(res);
  });
});

function listen(port,tries=0){
  server.once('error',e=>{
    if(e.code==='EADDRINUSE'&&tries<10){ listen(port+1,tries+1); }
    else { console.error('启动失败：',e.message); process.exit(1); }
  });
  server.listen(port,'0.0.0.0',()=>{
    const ips=lanIPs();
    console.log('\n朝夕 Zhaoxi · 跨端主机已启动（v2.14.6）');
    console.log('  本机浏览器:  http://localhost:'+port+'/');
    for(const ip of ips) console.log('  同一 WiFi 的同学（手机 / 电脑 / Android App）:  http://'+ip+':'+port+'/');
    console.log('  Android App 「一起专注 → 加入」填: '+((ips[0]||'127.0.0.1')+':'+port));
    console.log('  共享世界：小镇皮肤 / 小朝资料 / 互动记录会随房间同步给所有加入者。');
    console.log('  关闭窗口或按 Ctrl+C 停止；房间地址会随之失效。\n');
    if(AUTO_OPEN){
      const url='http://localhost:'+port+'/';
      try{
        if(process.platform==='win32') spawn('cmd',['/c','start','',url],{detached:true,stdio:'ignore'}).unref();
        else if(process.platform==='darwin') spawn('open',[url],{detached:true,stdio:'ignore'}).unref();
        else spawn('xdg-open',[url],{detached:true,stdio:'ignore'}).unref();
      }catch(e){}
    }
  });
}
listen(START_PORT);
