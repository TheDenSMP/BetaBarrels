// Uses barrels the way players and hoppers do. Prints PASS or FAIL for each scenario and exits 0 when
// all pass. EXPECTED is what BetaBarrels did in the same scenarios, except for hopper minecarts,
// which it refused. Run by scripts/bot-test.sh.
//   node bot.js <part> [scenario,...]
const fs=require('fs'),mineflayer=require('mineflayer'),{Vec3}=require('vec3')
const sleep=ms=>new Promise(r=>setTimeout(r,ms)),V=(x,y,z)=>new Vec3(x,y,z)
const srv=(...c)=>fs.appendFileSync(process.env.CONSOLE,c.join('\n')+'\n')
const log=()=>fs.readFileSync(process.env.SERVER_LOG,'utf8')
const id=+process.argv[2],want=(process.argv[3]||'').split(',').filter(Boolean)
const b=mineflayer.createBot({host:'127.0.0.1',port:+process.env.PORT,username:'Suite'+id+'x'+Math.floor(Math.random()*1e4),version:'26.1',auth:'offline'})
b.on('error',e=>console.log('ERR',e.message));b.on('kicked',r=>{console.log('KICK',JSON.stringify(r));process.exit(1)})
let bar='';b._client.on('packet',(d,m)=>{if(m.name==='action_bar'||(m.name==='system_chat'&&d.isActionBar))bar=JSON.stringify(d)})
const un=t=>t&&t.type&&'value'in t?un(t.type==='list'?t.value.value.map(v=>({type:t.value.type,value:v})).map(un):t.type==='compound'?Object.fromEntries(Object.entries(t.value).map(([k,v])=>[k,un(v)])):t.value):t
const flat=c=>typeof c==='string'?c:Array.isArray(c)?c.map(flat).join(''):!c?'':(c.text??c.translate??c['']??'')+flat(c.extra)
const text=()=>{try{return flat(un(JSON.parse(bar).text??JSON.parse(bar).content))}catch(e){return bar&&'unreadable'}}
let N,X=id*500+8,Z=2000,q=0
const ask=async cond=>{const k=`q${N}-${++q}-`;srv(`execute ${cond} run say ${k}yes`,`say ${k}end`);for(let i=0;i<60&&!log().includes(k+'end');i++)await sleep(50);return log().includes(k+'yes')}
const invCount=n=>b.inventory.items().filter(i=>i.name===n).reduce((a,i)=>a+i.count,0)+((b.inventory.slots[45]?.name===n)?b.inventory.slots[45].count:0)
const slot=async i=>{b.setQuickBarSlot(i);await sleep(120)}
const give=async(i,s)=>{srv(`item replace entity ${N} hotbar.${i} with ${s}`);for(let k=0;k<30;k++){await sleep(50);if(b.inventory.slots[36+i])break}}
const at=()=>V(X,-60,Z)
const place=async(p=at())=>{const g=b.blockAt(p.offset(0,-1,0));await b._genericPlace(g,V(0,1,0),{forceLook:true});await sleep(300)}
const right=async(p=at())=>{bar='';await b.activateBlock(b.blockAt(p));await sleep(250);return text()}
const left=async(p=at())=>{bar='';await b.lookAt(p.offset(.5,.5,.5),true);b._client.write('block_dig',{status:0,location:p,face:1,sequence:1});b._client.write('block_dig',{status:1,location:p,face:1,sequence:2});await sleep(250);return text()}
const sneak=async on=>{b.setControlState('sneak',on);await sleep(150)}
const amount=async p=>{await slot(8);const t=await right(p);const m=t.match(/([\d,]+)x /);return m?+m[1].replace(',',''):(/Empty/.test(t)?0:'?'+t)}
const setup=async(item,n=30,p=at())=>{srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=up]`);await sleep(200);if(item){await give(1,`${item} ${n}`);await slot(1);await right(p)}}
const label=(s,p=at())=>ask(`positioned ${p.x} ${p.y+1} ${p.z} if entity @e[type=item_frame,dx=0,dy=0,dz=0,nbt={Item:{id:"minecraft:${s}"}}]`)
const drops=async t=>ask(`positioned ${at().x} ${at().y} ${at().z} if entity @e[type=item,distance=..4,nbt={Item:{id:"minecraft:${t}"}}]`)
const T={
 async 'store and count'(){await setup('clay',30);return [await amount(),await label('clay'),invCount('clay')]},
 async 'store more'(){await setup('clay',30);await give(1,'clay 64');await slot(1);await right();return await amount()},
 async 'sneak stores all'(){await setup('clay',30);for(const i of [1,2,3])await give(i,'clay 64');await slot(1);await sneak(true);await right();await sneak(false);return [await amount(),invCount('clay')]},
 async 'sneak stores all in empty'(){await setup();for(const i of [1,2])await give(i,'clay 64');await slot(1);await sneak(true);await right();await sneak(false);return [await amount(),invCount('clay')]},
 async 'refuse other item'(){await setup('clay',30);await give(2,'dirt 5');await slot(2);const t=await right();return [/holds/.test(t),await amount(),invCount('dirt')]},
 async 'take one'(){await setup('clay',30);await slot(8);const t=await left();return [invCount('clay'),await amount()]},
 async 'take stack'(){await setup('clay',64);await give(1,'clay 64');await slot(1);await right();await slot(8);await sneak(true);await left();await sneak(false);return [invCount('clay'),await amount()]},
 async 'take last'(){await setup('clay',1);await slot(8);const t=await left();return [/now empty/.test(t),invCount('clay'),await amount()]},
 async 'unstackables'(){await setup('diamond_sword[damage=5]',1);await give(1,'diamond_sword[damage=5]');await slot(1);await right();await give(2,'diamond_sword[damage=6]');await slot(2);const t=await right();return [/holds/.test(t),await amount()]},
 async 'enchanted item keeps data'(){await setup('diamond_sword[enchantments={sharpness:3},custom_name="Bob"]',1);await slot(8);await left();return ask(`if items entity ${N} container.* diamond_sword[enchantments={sharpness:3},custom_name="Bob"]`)},
 async 'break and place'(){await setup('clay',30);await slot(8);await b.dig(b.blockAt(at()),true);await sleep(300);srv(`execute as ${N} at @s run tp @e[type=item,distance=..15] @s`);await sleep(900);const got=invCount('clay');const s=b.inventory.items().find(i=>i.name==='barrel');if(!s)return 'no barrel item';if(s.slot!==36){srv(`item replace entity ${N} hotbar.0 from entity ${N} hotbar.${s.slot-36}`);await sleep(200)};await slot(0);await place();return [got,await amount()]},
 async 'break empty barrel'(){await setup();await slot(8);await b.dig(b.blockAt(at()),true);await sleep(1200);srv(`execute as ${N} at @s run tp @e[type=item,distance=..15] @s`);await sleep(700);return [invCount('barrel'),invCount('item_frame')]},
 async 'full inventory take'(){await setup('clay',30);srv(...Array.from({length:36},(_,i)=>`item replace entity ${N} container.${i} with dirt 64`));await sleep(400);await left();srv(`clear ${N} dirt`);await sleep(1500);srv(`execute as ${N} at @s run tp @e[type=item,distance=..15] @s`);await sleep(700);return [invCount('clay'),await amount()]},
 async 'hopper in'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=north]`,`setblock ${p.x} ${p.y+1} ${p.z} hopper[facing=down]{Items:[{Slot:0b,id:"clay",count:20}]}`);await sleep(9500);return [await amount(p),await ask(`unless items block ${p.x} ${p.y+1} ${p.z} container.* *`)]},
 async 'hopper out'(){const p=at();srv(`setblock ${p.x} ${p.y-1} ${p.z} hopper[facing=down]`);await setup('clay',12);await sleep(6000);const n=await amount();const c=[];for(let k=12;k>0;k--)if(await ask(`if items block ${p.x} ${p.y-1} ${p.z} container.0 clay[count~{min:${k}}]`)){c.push(k);break}return [n,c[0]||0]},
 async 'hopper wrong item'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=north]`);await give(1,'clay 5');await slot(1);await right(p);srv(`setblock ${p.x} ${p.y+1} ${p.z} hopper[facing=down]{Items:[{Slot:0b,id:"dirt",count:7}]}`);await sleep(2000);return [await amount(p),await ask(`if items block ${p.x} ${p.y+1} ${p.z} container.0 dirt[count=7]`)]},
 async 'hopper chain through'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} chest`,`setblock ${p.x} ${p.y+1} ${p.z} hopper[facing=down]`,`setblock ${p.x} ${p.y+2} ${p.z} barrel[facing=north]`,`setblock ${p.x} ${p.y+3} ${p.z} hopper[facing=down]{Items:[{Slot:0b,id:"clay",count:16}]}`);await sleep(16000);let n=0;for(let k=20;k>0;k--)if(await ask(`if items block ${p.x} ${p.y} ${p.z} container.0 clay[count~{min:${k}}]`)){n=k;break}return [n,await ask(`unless items block ${p.x} ${p.y+2} ${p.z} container.* *`)]},
 async 'dropper in'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=north]`,`setblock ${p.x} ${p.y+1} ${p.z} dropper[facing=down]{Items:[{Slot:0b,id:"clay",count:3}]}`);for(let i=0;i<3;i++){srv(`setblock ${p.x+1} ${p.y+1} ${p.z} redstone_block`);await sleep(500);srv(`setblock ${p.x+1} ${p.y+1} ${p.z} air`);await sleep(400)}return amount(p)},
 async 'hopper minecart out'(){const p=at();srv(`setblock ${p.x} ${p.y-2} ${p.z} stone`,`setblock ${p.x} ${p.y-1} ${p.z} rail`);await setup('clay',10);srv(`summon hopper_minecart ${p.x}.5 ${p.y-0.9} ${p.z}.5 {Tags:["cart"]}`);await sleep(4000);let n=0;for(let k=12;k>0;k--)if(await ask(`if items entity @e[tag=cart,limit=1] container.0 clay[count~{min:${k}}]`)){n=k;break}return [await amount(),n]},
 async 'tnt'(){await setup('clay',30);const p=at();srv(`tp ${N} ${p.x+12} -60 ${p.z}`,`summon tnt ${p.x+1}.5 -60 ${p.z}.5 {fuse:1}`);await sleep(1500);return ['barrel item',await drops('barrel'),'loose clay',await drops('clay')]},
 async 'vanilla contents left alone'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=up]{Items:[{Slot:3b,id:"diamond",count:7},{Slot:4b,id:"dirt",count:2}]}`);await sleep(300);await slot(8);let w;b.once('windowOpen',x=>w=x);await b.activateBlock(b.blockAt(p));await sleep(400);const r=w?w.containerItems().map(i=>i.count+i.name).join():'not opened';if(w)b.closeWindow(w);await left();return r},
 async 'loot barrel left alone'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=up]{LootTable:"minecraft:chests/simple_dungeon"}`);await sleep(300);await slot(8);let w;b.once('windowOpen',x=>w=x);await b.activateBlock(b.blockAt(p));await sleep(400);if(w)b.closeWindow(w);return !!w&&w.containerItems().length>0},
 async 'click label'(){await setup('clay',30);const f=Object.values(b.entities).find(e=>/item_frame/.test(e.name)&&e.position.distanceTo(at().offset(.5,1,.5))<1);if(!f)return 'no frame';await slot(8);await b.attack(f);await sleep(300);const a=invCount('clay');await give(2,'clay 5');await slot(2);await b.activateEntity(f);await sleep(400);return [a,await amount(),await label('clay')]},
 async 'faces into a block'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=down]`);await sleep(200);await give(1,'clay 9');await slot(1);await right(p);const n=await ask(`positioned ${p.x} ${p.y} ${p.z} if entity @e[type=item_frame,distance=..4]`);return amount(p)},
 async 'leave and come back'(){await setup('clay',30);await slot(8);await left();srv(`tp ${N} ${X} -60 ${Z+3000}`);await sleep(14000);srv(`tp ${N} ${X+2}.5 -60 ${Z}.5`);await sleep(1500);return [await amount(),await label('clay')]},
 async 'fill away leaves no frame item'(){await setup('clay',30);const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} air`);await sleep(700);return ['frame item dropped',await drops('item_frame')]},
// BetaBarrels gave every barrel an invisible frame, empty or not, with nothing to mark it as ours
 async 'old empty label, break'(){await setup();const p=at();srv(`summon item_frame ${p.x} ${p.y+1} ${p.z} {Facing:1b,Invisible:1b}`);await sleep(500);await slot(8);await b.dig(b.blockAt(p),true);await sleep(6500);return [await drops('item_frame'),await ask(`positioned ${p.x} ${p.y+1} ${p.z} if entity @e[type=item_frame,distance=..1]`)]},
 async 'old empty label, store'(){await setup();const p=at();srv(`summon item_frame ${p.x} ${p.y+1} ${p.z} {Facing:1b,Invisible:1b}`);await sleep(500);await give(1,'clay 12');await slot(1);await right(p);return [await amount(),await label('clay')]},
 async 'old label on ordinary barrel, break'(){const p=at();srv(`setblock ${p.x} ${p.y} ${p.z} barrel[facing=up]{Items:[{Slot:0b,id:"spruce_log",count:1}]}`,`summon item_frame ${p.x} ${p.y+1} ${p.z} {Facing:1b,Invisible:1b,Item:{id:"spruce_log",components:{custom_name:"82x Spruce Log"}}}`);await sleep(700);await slot(8);await b.dig(b.blockAt(p),true);await sleep(400);return await ask(`positioned ${p.x} ${p.y+1} ${p.z} if entity @e[type=item_frame,distance=..1]`)},
}
const EXPECTED={
 'store and count':[30,true,0],'store more':94,'sneak stores all':[222,0],'sneak stores all in empty':[128,0],
 'refuse other item':[true,30,5],'take one':[1,29],'take stack':[64,64],'take last':[true,1,0],'unstackables':[true,2],
 'enchanted item keeps data':true,'break and place':[1,29],'break empty barrel':[1,0],'full inventory take':[1,29],
 'hopper in':[20,true],'hopper out':[0,12],'hopper wrong item':[5,true],'hopper chain through':[16,true],'dropper in':3,
 'hopper minecart out':[0,10],'tnt':['barrel item',true,'loose clay',false],
 'vanilla contents left alone':'7diamond,2dirt','loot barrel left alone':true,'click label':[1,34,true],
 'faces into a block':9,'leave and come back':[29,true],'fill away leaves no frame item':['frame item dropped',false],
 'old empty label, break':[false,false],'old empty label, store':[12,true],'old label on ordinary barrel, break':false,
}
const PARTS=3
let failed=0
b.once('spawn',async()=>{N=b.username;await sleep(1200)
 for(const [i,[name,run]] of Object.entries(T).entries()){if(want.length?!want.includes(name):i%PARTS!==id-1)continue
  Z+=24;srv(`gamemode survival ${N}`,`clear ${N}`,`tp ${N} ${X+2}.5 -60 ${Z}.5`);await sleep(900);for(let k=0;k<40&&!b.blockAt(V(X,-61,Z));k++)await sleep(100)
  let r;try{r=await Promise.race([run(),sleep(35000).then(()=>'TIMEOUT')])}catch(e){r='EX '+e.message}
  await sneak(false).catch(()=>{});const ok=JSON.stringify(r)===JSON.stringify(EXPECTED[name]);if(!ok)failed++
  console.log(ok?'PASS '+name:`FAIL ${name}: expected ${JSON.stringify(EXPECTED[name])}, got ${JSON.stringify(r)}`)}
 process.exit(failed?1:0)})
setTimeout(()=>{console.log('FAIL: took too long');process.exit(1)},170000)
