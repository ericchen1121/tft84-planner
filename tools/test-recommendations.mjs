import assert from 'node:assert/strict';
import fs from 'node:fs';
import {displayRecommendations} from './metatft-recommendations.mjs';
const read=p=>JSON.parse(fs.readFileSync(new URL('../'+p,import.meta.url),'utf8'));
const info=read('dist/info.json'),data=read('dist/units.json'),items=read('dist/items.json'),snapshot=read('dist/item-recommendations.json');
assert.equal(snapshot.mode,'Ranked');assert.equal(snapshot.patch,'19.1b');assert.equal(snapshot.set,'TFTSet19');
assert.equal(info.recommendations.mode,snapshot.mode);
assert.equal(Object.keys(snapshot.units).length,94);assert.equal(snapshot.craftable_items.length,36);
const allowed=new Set(snapshot.craftable_items),catalog=new Set(items.items.map(x=>x.id));
for(const id of allowed){assert(catalog.has(id));assert(!/Artifact|Radiant|Emblem|Component|Tactician|Heavenscale|Chalice|Zekes|Randuins/.test(id));}
let count=0;
for(const u of data.units){const a=info.units[u.id],list=a.recommended_items;
 assert.equal(new Set(list).size,list.length,u.name+' duplicate item');
 if(!list.length){assert.equal(snapshot.units[Object.keys(snapshot.units).find(key=>snapshot.units[key].unit_id===u.id)]?.popular_items.length,0);assert.equal(a.recommendation_status,'no-data');continue;}
 count++;assert(list.length>=3&&list.length<=5,u.name+' source-backed alternatives');
 const key=a.recommendation_source.split('/units/')[1].split('?')[0],source=snapshot.units[key];assert(source,u.name+' source mapping');
 assert(a.recommendation_source.endsWith('?set=TFTSet19'));
 assert.deepEqual(new Set(list),new Set(source.popular_items),u.name+' must use the source top five');
 for(const id of list){
  assert(allowed.has(id),u.name+' noncraftable '+id);
 }
 assert.deepEqual(list,displayRecommendations(u,source.popular_items,allowed),u.name+' display order');
}
const caster={name:'Neeko',role:'DA_Role_MagicCaster',range:4};
const marksman={name:'Yunara',role:'DA_Role_AttackMarksman',range:4};
const [first,second,third,fourth,fifth]=['DA_Deathblade','DA_InfinityEdge','DA_GiantSlayer','DA_JeweledGauntlet','DA_LastWhisper'];
const noStartup=[first,second,third,fourth,fifth];
assert.deepEqual(displayRecommendations(caster,[first,second,third,'DA_AdaptiveHelm','DA_BlueBuff'],allowed),[first,second,'DA_AdaptiveHelm',third,'DA_BlueBuff']);
assert.deepEqual(displayRecommendations(marksman,[first,second,third,fourth,'DA_GuinsoosRageblade'],allowed),[first,second,'DA_GuinsoosRageblade',third,fourth]);
assert.deepEqual(displayRecommendations(caster,[...noStartup,'DA_BlueBuff'],allowed),noStartup);
assert.deepEqual(displayRecommendations(marksman,noStartup,allowed),noStartup);
assert.deepEqual(displayRecommendations(caster,[],allowed),[]);
assert.equal(count,94);
assert(info.units.u49.recommended_items.length,'Ahri must use DA_19_Ahri stats');
assert(info.units.u31.recommended_items.length,'Seraphine must use DA_Seraphine19_Indie stats');
console.log(JSON.stringify({recommendations:'PASS',units:count,missing:[],craftable_items:allowed.size,unique:true,source_backed:true,backline_core_first_three:true}));
