// Store screenshots from the REAL app (served build) with a clearly-demo profile.
const {chromium}=require('/opt/node22/lib/node_modules/playwright');const fs=require('fs');
const OUT=process.argv[2]||'/root/work/p11/raw';fs.mkdirSync(OUT,{recursive:true});
const T=s=>new Date(s+'+02:00').getTime();
const dk=s=>{const [y,m,d]=s.split('-').map(Number);return y+'-'+m+'-'+d};
const days=['2026-12-14','2026-12-15','2026-12-16','2026-12-17','2026-12-18','2026-12-19'];
const FL=[],GD={},H={},AD={},XP=[],USE={};
const focusMin=[50,25,75,50,25,100];
days.forEach((d,i)=>{let t=T(d+'T09:00:00');const n=focusMin[i]/25;
 for(let j=0;j<n;j++){FL.push({id:'f'+i+j,start:t,end:t+1500000,planned:1500000,actual:1500000,done:true,task:j?'':'مذاكرة'});XP.push({k:'focus:f'+i+j,d:dk(d),at:t+1500000,xp:20,t:'جلسة تركيز',c:'focus'});t+=1800000}
 const tot=[6,5,7,6,4,7][i],dn=[5,3,7,5,3,6][i];
 GD[dk(d)]={n:dn,t:tot,f:n,a:dn===tot,c:true};
 XP.push({k:'task:'+d,d:dk(d),at:T(d+'T22:00:00'),xp:dn*10,t:'مهام',c:'task'});
 H[dk(d)]={b:{"480":[2,2],"600":[2,1],"900":[1,1],"1140":[tot-5>0?tot-5:1,dn-4>0?dn-4:0]},u:[],a:{ac1:['study',90,960],ac2:['sport',45,1080]},len:60};
 AD[dk(d)]={ac1:1};if(i%2===0)AD[dk(d)].ac2=1;
 USE[dk(d)]={t:[185,160,140,150,120,135][i],a:{'تيك توك':[55,45,38,40,28,30][i],'يوتيوب':[40,35,30,35,30,25][i],'واتساب':[30,30,25,30,25,30][i]},at:T(d+'T23:00:00')}});
USE[dk('2026-12-20')]={t:95,a:{'تيك توك':22,'يوتيوب':18,'واتساب':20},at:T('2026-12-20T16:00:00')};
const tasks={"420":[{id:'t1',t:'صلاة الفجر وورد الصبح'}],"480":[{id:'t2',t:'فطار ومراجعة اليوم'},{id:'t3',t:'رد على الإيميلات'}],
 "600":[{id:'t4',t:'محاضرة الإحصاء'},{id:'t5',t:'حل تمارين الفصل الرابع'}],"720":[{id:'t6',t:'غدا وراحة'}],
 "900":[{id:'t7',t:'مشروع التخرج: كتابة المقدمة'}],"1020":[{id:'t8',t:'مكالمة مع ماما'}],"1140":[{id:'t9',t:'قراءة ٢٠ صفحة'}],"1260":[{id:'t10',t:'تجهيز شنطة بكرة'}]};
const SEED={yb_schema:'1',yb_settings:JSON.stringify({start:7,end:24,len:60,pre:true,theme:'dark',bg:'mesh',name:''}),yb_tasks:JSON.stringify(tasks),
 yb_done:JSON.stringify({[dk('2026-12-20')]:{t1:true,t2:true,t3:true,t4:true,t5:true,t6:true}}),yb_enabled:'true',yb_lastFired:'""',
 yb_acts:JSON.stringify([{id:'ac1',type:'study',from:960,to:1050},{id:'ac2',type:'sport',from:1080,to:1125},{id:'ac3',type:'reading',from:1200,to:1230},{id:'ac4',type:'sleep',from:1380,to:420}]),
 yb_limits:JSON.stringify([{app:'تيك توك',min:30},{app:'يوتيوب',min:45}]),
 yb_focusLog:JSON.stringify(FL),yb_days:JSON.stringify(GD),yb_hist:JSON.stringify(H),yb_actDone:JSON.stringify(AD),yb_xp:JSON.stringify(XP),yb_ach:'{}',yb_game:JSON.stringify({scrGoal:180}),
 yb_usage:JSON.stringify(USE),yb_onb:'{"v":1,"done":1,"legacy":true,"tips":{"plan":1,"focus":1,"lib":1,"well":1,"stats":1}}'};
const VIEWS=[['01-today','today','15:20'],['02-plan','plan','15:20'],['03-focus','focus','15:20'],['04-activity-live','today','16:41'],['05-stats','stats','15:20'],['06-achievements','ach','15:20'],['07-wellbeing','well','15:20'],['08-library','lib','15:20']];
(async()=>{const b=await chromium.launch({executablePath:'/usr/bin/google-chrome'});
 for(const [name,view,hm] of VIEWS){
  const ctx=await b.newContext({viewport:{width:360,height:720},deviceScaleFactor:3,timezoneId:'Africa/Cairo',colorScheme:'dark',isMobile:true,hasTouch:true});
  await ctx.grantPermissions(['notifications']);
  await ctx.addInitScript(([s,v])=>{localStorage.clear();for(const k in s)localStorage.setItem(k,s[k]);sessionStorage.setItem('yb_view',v)},[SEED,view]);
  const p=await ctx.newPage();const errs=[];p.on('pageerror',e=>errs.push(e.message));
  await p.clock.install({time:new Date(T('2026-12-20T'+hm+':00'))});
  await p.goto('http://localhost:8765/');await p.waitForTimeout(1500);
  await p.evaluate(()=>{document.querySelectorAll('.toast,#toast,#enableBanner,#bakRem').forEach(e=>{e.hidden=true;e.style.display='none'})});
  if(!['today','plan'].includes(view))await p.evaluate(v=>{const e=document.getElementById('view-'+v);window.scrollTo(0,e.getBoundingClientRect().top+scrollY-8)},view);
  await p.waitForTimeout(400);
  await p.screenshot({path:`${OUT}/${name}.png`});
  console.log(name,'view=',await p.evaluate(()=>[...document.querySelectorAll('[id^=view-]')].filter(e=>!e.hidden&&e.offsetParent).map(e=>e.id).join(',')),errs.length?errs:'');
  await ctx.close()}
 await b.close()})();
