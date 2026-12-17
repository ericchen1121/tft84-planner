import fs from 'node:fs';
import {displayRecommendations,unitKey} from './metatft-recommendations.mjs';
const read=p=>JSON.parse(fs.readFileSync(new URL('../'+p,import.meta.url),'utf8'));
const snapshot=read('dist/item-recommendations.json'),info=read('dist/info.json'),data=read('dist/units.json');
const allowed=new Set(snapshot.craftable_items);
const key=unitKey;
for(const u of data.units){
 const source=snapshot.units[key(u)],a=info.units[u.id];
 a.recommendation_source=source?'https://www.metatft.com/units/'+key(u)+'?set=TFTSet19':null;
 a.recommendation_status=source?.popular_items.length?'available':'no-data';
 if(source?.retained_from_patch){
  a.recommendation_patch=source.retained_from_patch;
  a.recommendation_date=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Taipei',year:'numeric',month:'2-digit',day:'2-digit'}).format(source.updated);
 }else{
  delete a.recommendation_patch;
  delete a.recommendation_date;
 }
 a.recommended_items=displayRecommendations(u,source?.popular_items,allowed);
}
info.recommendations={source:snapshot.source,mode:snapshot.mode,patch:snapshot.patch,set:snapshot.set,snapshot_date:snapshot.snapshot_date,window:snapshot.window};
if(!info.sources.includes(snapshot.source))info.sources.push(snapshot.source);
info.notes=info.notes.replace(/ Recommended (?:items|builds) use the (?:PBE|Ranked)[^]*$/,'')+` Recommended items use the ${snapshot.mode} / ${snapshot.patch} snapshot dated ${snapshot.snapshot_date}. The display uses the five highest-ranked normal craftable items. The highest-ranked suitable startup item appears in the first three when available.`;
fs.writeFileSync(new URL('../dist/info.json',import.meta.url),JSON.stringify(info,null,2)+'\n');
console.log('Recommendations:',data.units.filter(u=>info.units[u.id].recommended_items.length).length,'/',data.units.length);
