import fs from 'node:fs';
import {rankRecommendations} from './metatft-recommendations.mjs';

const path=new URL('../dist/item-recommendations.json',import.meta.url);
const previous=JSON.parse(fs.readFileSync(path,'utf8'));
const mode='Ranked',queue=1100,basePatch='19.1',hotfix='b',patch=basePatch+hotfix,days=3,numItems=3;
const rank='CHALLENGER,DIAMOND,EMERALD,GRANDMASTER,MASTER,PLATINUM';
const cache=process.argv[2]&&JSON.parse(fs.readFileSync(process.argv[2],'utf8'));
const allowed=new Set(previous.craftable_items),units={},kept=[];
const entries=Object.entries(previous.units);
let cursor=0;

async function readStats(key,apiName,endpoint,extra={}){
 const params=new URLSearchParams({queue,patch,days,rank,unit:apiName,...extra});
 const url='https://api-hc.metatft.com/tft-stat-api/'+endpoint+'?'+params;
 if(cache){
  const record=cache[key]?.[endpoint];
  if(record?.url!==url)throw Error('Unexpected cached request');
  return record;
 }
 const response=await fetch(url,{signal:AbortSignal.timeout(20000)});
 if(!response.ok)throw Error('HTTP '+response.status);
 return {url,data:await response.json()};
}

await Promise.all(Array.from({length:6},async()=>{
 while(cursor<entries.length){
  const [key,unit]=entries[cursor++];
  const {apiName}=unit;
  try{
   const [overall,items]=await Promise.all([
    readStats(key,apiName,'unit_detail_overall'),
    readStats(key,apiName,'unit_detail_items',{artifact_count:0,num_items:numItems})
   ]);
   for(const {data} of [overall,items]){
    if(data.error||data.unit!==apiName||data.tft_set!==previous.set||data.queue_id!==queue)throw Error('Unexpected stats identity');
   }
   const {item_games,build_games,artifact_count,num_items,updated}=items.data;
   if(artifact_count!==0||num_items!==numItems||!Number.isFinite(updated)||
      !overall.data.games.some(g=>g.patch[0]===basePatch&&g.patch[1]===hotfix)||!item_games.length||
      [...item_games,...build_games].some(g=>g.patch!==basePatch||g.b_patch_version!==hotfix))throw Error('Missing or mismatched patch or filters');
   const ranked=rankRecommendations(overall.data,items.data,allowed);
   if(!ranked.popular_items.length)throw Error('No qualifying items');
   units[key]={apiName,unit_id:unit.unit_id,request_urls:{unit_detail_items:items.url,unit_detail_overall:overall.url},updated,...ranked};
  }catch(error){
   kept.push(`${key}: ${error.message}`);
   units[key]=unit;
  }
 }
}));

// Start a ranked snapshot only when all units have that source. Within the same
// profile, an unavailable unit keeps its earlier sample and original timestamp.
const sameProfile=previous.mode===mode&&previous.patch===patch;
if(!sameProfile&&kept.length)throw Error('Incomplete ranked snapshot\n'+kept.join('\n'));
if(kept.length)console.warn('Retained previous samples:\n'+kept.join('\n'));
if(kept.length===entries.length)process.exit(0);
const latest=Math.max(...Object.values(units).map(u=>u.updated));
const snapshot_date=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Taipei',year:'numeric',month:'2-digit',day:'2-digit'}).format(latest);
const snapshot={...previous,mode,patch,queue,rank,days,num_items:numItems,snapshot_date,
 notes:`Ranked ${patch}, Platinum+, last three days, exactly three equipped items and zero artifacts. Only first-copy standard craftable items are eligible for the item ranking.`,
 units:Object.fromEntries(entries.map(([key])=>[key,units[key]]))};
fs.writeFileSync(path,JSON.stringify(snapshot,null,2)+'\n');
console.log(`Ranked recommendations refreshed for ${entries.length-kept.length} units.`);
