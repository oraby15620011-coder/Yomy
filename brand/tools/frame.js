const {chromium}=require('/opt/node22/lib/node_modules/playwright');const fs=require('fs');
const RAW='/home/user/yomy/brand/store-raw/',OUT='/home/user/yomy/fastlane/metadata/android/ar/images/';fs.mkdirSync(OUT+'phoneScreenshots',{recursive:true});
const b64=f=>'data:image/png;base64,'+fs.readFileSync(f).toString('base64');
const icon=fs.readFileSync('/home/user/yomy/brand/icon-master.svg','utf8').replace(/<!--[\s\S]*?-->/,'').replace('viewBox="0 0 108 108" width="108" height="108"','viewBox="18 18 72 72" width="100%" height="100%"');
const CAP=[['01-today','يومك مقسّم ساعة بساعة','وتعرف دايمًا فاضل قد إيه على الفترة'],['02-plan','حط مهامك في كل فترة','وعلّم على اللي خلص'],['03-focus','جلسات تركيز بعدّاد','٢٥ أو ٥٠ أو ٩٠ دقيقة، أو المدة اللي تحبها'],
 ['04-activity-live','شاشة خاصة لكل نشاط','مذاكرة، رياضة، قراءة، نوم… بعدّاد لحد ما يخلص'],['05-stats','إحصائيات إنجازك','اليوم والأسبوع والشهر'],['06-achievements','نقاط ومستويات','وأيام التزام تحفّزك تكمّل'],
 ['07-wellbeing','ليمت لوقت الشاشة','وتابع استخدامك لكل تطبيق'],['08-library','مكتبة أنشطة جاهزة','اختار وابدأ في ثانية']];
const FONT='<link rel="preconnect" href="https://fonts.googleapis.com"><link href="https://fonts.googleapis.com/css2?family=Readex+Pro:wght@400;600;700&display=swap" rel="stylesheet">';
(async()=>{const b=await chromium.launch({executablePath:'/usr/bin/google-chrome'});
 const p=await b.newPage({viewport:{width:1080,height:2160}});
 for(const [n,t,s] of CAP){
  await p.setContent(`<html><head>${FONT}<style>html{overflow:hidden}h1,p{direction:rtl}body{margin:0;width:1080px;height:2160px;overflow:hidden;font-family:'Readex Pro';background:linear-gradient(160deg,#312E81 0%,#5B21B6 55%,#7E22CE 100%);color:#fff;position:relative}
  .glow{position:absolute;width:900px;height:900px;border-radius:50%;background:radial-gradient(#A855F755,transparent 70%);top:-300px;left:-250px}
  h1{font-size:84px;font-weight:700;margin:0;text-align:center;padding-top:120px;line-height:1.2;position:relative}
  p{font-size:44px;font-weight:400;text-align:center;margin:22px 60px 0;opacity:.85;position:relative}
  .ph{position:absolute;left:50%;transform:translateX(-50%);top:470px;width:830px;height:1660px;border-radius:64px;overflow:hidden;box-shadow:0 40px 120px #0008,0 0 0 10px #ffffff18}
  .ph img{width:100%;display:block}</style></head><body><div class="glow"></div><h1>${t}</h1><p>${s}</p><div class="ph"><img src="${b64(RAW+n+'.png')}"></div></body></html>`);
  await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(300);
  await p.screenshot({path:OUT+'phoneScreenshots/'+n+'.png'})}
 // Feature graphic 1024x500
 await p.setViewportSize({width:1024,height:500});
 await p.setContent(`<html><head>${FONT}<style>html{overflow:hidden}h1,p{direction:rtl}body{margin:0;width:1024px;height:500px;overflow:hidden;font-family:'Readex Pro';background:linear-gradient(120deg,#7E22CE 0%,#5B21B6 45%,#312E81 100%);color:#fff;position:relative}
 .ic{position:absolute;right:70px;top:80px;width:140px;height:140px;border-radius:34px;overflow:hidden;box-shadow:0 18px 50px #0006}
 h1{position:absolute;right:70px;top:240px;margin:0;font-size:86px;font-weight:700;line-height:1}
 p{position:absolute;right:72px;top:350px;margin:0;font-size:31px;opacity:.9;width:520px;line-height:1.45}
 .ph{position:absolute;left:70px;top:60px;width:300px;height:600px;border-radius:40px;overflow:hidden;transform:rotate(-6deg);box-shadow:0 30px 80px #0009,0 0 0 6px #ffffff20}
 .ph img{width:100%}</style></head><body><div class="ph"><img src="${b64(RAW+'01-today.png')}"></div><div class="ic">${icon}</div><h1>نظم يومك</h1><p>قسّم يومك بالساعة، ركّز في مهامك، وتابع إنجازك.</p></body></html>`);
 await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(300);
 await p.screenshot({path:OUT+'featureGraphic.png'});
 await b.close()})();
