const {chromium}=require('/opt/node22/lib/node_modules/playwright');const fs=require('fs');
const R='/home/user/yomy/android/app/src/main/res/';const B='/home/user/yomy/brand/';
const svg=fs.readFileSync(B+'icon-master.svg','utf8').replace(/<!--[\s\S]*?-->/,'');
const vis=svg.replace('viewBox="0 0 108 108" width="108" height="108"','viewBox="18 18 72 72" width="100%" height="100%"');
(async()=>{const b=await chromium.launch({executablePath:'/usr/bin/google-chrome'});
 async function shot(html,w,h,out,transparent){const p=await b.newPage({viewport:{width:w,height:h}});await p.setContent(`<html><head><style>html,body{margin:0;background:transparent}</style></head><body>${html}</body></html>`);await p.waitForTimeout(150);await p.screenshot({path:out,omitBackground:!!transparent});await p.close()}
 // Play Store icon: 512x512, full square (Play applies its own corner mask)
 await shot(`<div style="width:512px;height:512px">${vis}</div>`,512,512,B+'play-icon-512.png');
 // PWA icons (maskable: content inside the 80% safe circle)
 for(const s of [192,512])await shot(`<div style="width:${s}px;height:${s}px">${vis}</div>`,s,s,'/home/user/yomy/web/icon-'+s+'.png');
 // Legacy launcher PNGs
 const dens={mdpi:48,hdpi:72,xhdpi:96,xxhdpi:144,xxxhdpi:192};
 for(const [d,s] of Object.entries(dens)){
  await shot(`<div style="width:${s}px;height:${s}px;border-radius:${s*0.22}px;overflow:hidden">${vis}</div>`,s,s,R+`mipmap-${d}/ic_launcher.png`,1);
  await shot(`<div style="width:${s}px;height:${s}px;border-radius:50%;overflow:hidden">${vis}</div>`,s,s,R+`mipmap-${d}/ic_launcher_round.png`,1)}
 // Preview sheet: how launchers mask the adaptive icon
 const masks=[['دايرة','50%'],['مربع مدوّر','22%'],['Squircle','34%']];
 await shot(`<div style="display:flex;gap:28px;padding:28px;background:#ECEAF7;font:14px sans-serif">${masks.map(([n,r])=>`<div style="text-align:center"><div style="width:144px;height:144px;border-radius:${r};overflow:hidden">${vis}</div><div style="margin-top:8px">${n}</div></div>`).join('')}<div style="text-align:center"><div style="width:144px;height:144px;border-radius:50%;overflow:hidden;background:#D9E2FF"><svg viewBox="18 18 72 72" width="100%" height="100%"><circle cx="52" cy="57" r="20" fill="none" stroke="#1F3A8A" stroke-width="5.5"/><path d="M52 57V45.5M52 57l8.5 5.5" stroke="#1F3A8A" stroke-width="5" stroke-linecap="round" fill="none"/><circle cx="52" cy="57" r="3" fill="#1F3A8A"/><path fill="#1F3A8A" fill-rule="evenodd" d="M68,31a9,9 0 1 1 0 18a9,9 0 1 1 0-18z M63.01,41.19 L66.84,45.02 L73.22,38.15 L71.18,36.25 L66.76,40.98 L64.99,39.21Z"/></svg></div><div style="margin-top:8px">Themed</div></div></div>`,28*2+144*4+28*3,144+28*2+30,B+'icon-preview.png');
 await b.close()})();
