/* Exact, weighted-population DFS. Shared by the browser workers and Node tests. */
export const DEFAULTS = Object.freeze({
  population:8,target_cost:4,min_four_cost:4,max_four_cost:16,max_low_cost:16,min_five_cost:0,max_five_cost:1,min_trait_score:16,
  min_frontline:5,frontline_max_range:2,min_backline_four_cost:2,
  include_unique_traits:true,include_seven_cost:true,score_mode:'breakpoint',
  backline_role_keywords:['Marksman','Caster','Specialist_Ammo'],
  required_unit_ids:[],min_active_traits:0,exclude_unit_ids:[],collab_unit_ids:[],extra_traits:{},trait_bonuses:{},required_traits:{},required_trait_mode:'at_least',sona_feature_trait:null,max_seconds:590,threads:4
});

const LOW_COST_RULES={
  3:{population:8,min_frontline:3},
  2:{population:7,min_frontline:2,max_five_cost:0},
  1:{population:6,min_frontline:2,max_five_cost:0}
};

export const SONA_RAKAN_ID='u91';

export function solverDefaults(cost=4){
  if(cost==='sona')return {...solverDefaults(4),mode:'sona',population:10,min_trait_score:16,max_low_cost:4,
    min_four_cost:0,min_target_cost:0,min_five_cost:2,max_five_cost:8,min_backline_four_cost:0,min_backline_target_cost:0,
    required_unit_ids:['u93','u92'],exclude_unit_ids:['u71','u72','u75','u79','u85'],require_rakan:false};
  if(cost==='smeech')return {...solverDefaults(4),population:9,min_trait_score:0,min_four_cost:0,min_target_cost:0,min_backline_four_cost:0,min_backline_target_cost:0,include_unique_traits:false,min_active_traits:9};
  if(cost===4)return {...DEFAULTS,min_target_cost:DEFAULTS.min_four_cost,min_backline_target_cost:DEFAULTS.min_backline_four_cost};
  const rules=LOW_COST_RULES[cost];
  return {...DEFAULTS,...rules,target_cost:cost,min_four_cost:0,max_four_cost:2,
    min_backline_four_cost:0,min_target_cost:3,min_backline_target_cost:1,min_trait_score:rules.population*2};
}
// Emblem availability follows the trait-filter screenshot supplied by the user.
export const EMBLEM_TRAITS=Object.freeze([
  'Heartsteel','Frontman','Classical','Collab','Swiftstriker','Hitmaker','Encore',
  'Juggernaut','Beach Pop','Pentakill','Slayer','Rock','Manager','EDM',
  'Choreographer','Jazz','Arcanist','Bodyguard','Gu Feng','Hyperpop','Illbeats',
  'Ionic Spark','K|DA','Prodigy','R&B','Renegade','Trickshot','True Damage'
]);

export const SONA_BANDS=Object.freeze(['K|DA','True Damage','Pentakill','Heartsteel','Ionic Spark']);
export function sonaAutoBand(c){return c.mode==='sona'&&!c.sona_feature_trait;}
export function solverRecordSize(c){return c.population+1+Number(sonaAutoBand(c));}

export function effectiveTraits(u,c) {
  return [...new Set([...u.traits,...(c.extra_traits?.[u.id]||[]),...(c.collab_unit_ids?.includes(u.id)?['Collab']:[]),...(u.name==='Sona'&&c.sona_feature_trait?[c.sona_feature_trait]:[])])];
}

export function isNonUniqueTrait(trait,nativeMembership){
  return nativeMembership>1||trait.breakpoints.some(n=>n>1);
}

export function solverTraitWeight(name){
  return name==='K|DA'?2:1;
}

const KDA_STAR_SCORES=[[15,7],[13,6],[10,5],[7,4],[5,3],[3,2]];

export function solverTraitPoints(trait,count,mode){
  if(trait.name==='K|DA')return KDA_STAR_SCORES.find(([stars])=>count>=stars)?.[1]??0;
  if(mode==='all_members')return count;
  const tier=Math.max(0,...trait.breakpoints.filter(point=>point<=count));
  return tier&&mode==='active_members'?count:tier;
}

export function isBacklineCarry(unit,c){
  return unit.range>c.frontline_max_range&&c.backline_role_keywords.some(keyword=>unit.role.includes(keyword));
}

function traitRequirements(data,c){
  if(!c.required_traits||typeof c.required_traits!=='object'||Array.isArray(c.required_traits))throw Error('Required traits must be a trait-to-breakpoint object.');
  if(!['at_least','exact_tier'].includes(c.required_trait_mode))throw Error('Unknown required trait mode.');
  return Object.entries(c.required_traits).map(([name,min])=>{
    const index=data.traits.findIndex(t=>t.name===name),trait=data.traits[index];
    if(!trait||!Number.isInteger(min)||!trait.breakpoints.includes(min)||min<=0)throw Error('Choose a known trait and one of its activation breakpoints.');
    const next=Math.min(Infinity,...trait.breakpoints.filter(n=>n>min));
    return {name,index,min,weight:solverTraitWeight(name),max:c.required_trait_mode==='exact_tier'?next-1:Infinity};
  });
}

// A requirement can only narrow the complete default preset, so no fresh DFS
// is needed when all other rules still match the verified preset.
export function filterRequiredRecords(data,bytes,settings={}){
  const c={...DEFAULTS,...settings},rules=traitRequirements(data,c);
  const required=new Set(c.required_unit_ids),excluded=new Set(c.exclude_unit_ids);
  if(!rules.length&&!required.size&&!excluded.size)return bytes;
  const stride=c.population+1,out=new Uint8Array(bytes.length);let length=0;
  const membership=rules.length?data.units.map(u=>new Set(effectiveTraits(u,c))):[];
  const requiredIndices=[...required].map(id=>data.units.findIndex(u=>u.id===id));
  const excludedIndices=new Set(data.units.flatMap((u,i)=>excluded.has(u.id)?[i]:[]));
  for(let offset=0;offset<bytes.length;offset+=stride){
    if(required.size||excluded.size){
      const lineup=bytes.subarray(offset,offset+c.population);
      if(requiredIndices.some(index=>!lineup.includes(index))||lineup.some(index=>excludedIndices.has(index)))continue;
    }
    const ok=rules.every(rule=>{
      let n=c.trait_bonuses[rule.name]||0;
      for(let j=0;j<c.population;j++){const index=bytes[offset+j];if(index!==255&&membership[index].has(rule.name))n+=rule.weight;}
      return n>=rule.min&&n<=rule.max;
    });
    if(ok){out.set(bytes.subarray(offset,offset+stride),length);length+=stride;}
  }
  return out.subarray(0,length);
}

export function resolveChampionRules({mode,require_rakan,required_unit_ids,exclude_unit_ids}) {
  if(mode!=='sona')return {required_unit_ids,exclude_unit_ids};
  return {
    required_unit_ids:[...required_unit_ids.filter(id=>id!==SONA_RAKAN_ID),...(require_rakan?[SONA_RAKAN_ID]:[])],
    exclude_unit_ids:[...[...new Set(exclude_unit_ids)].filter(id=>id!==SONA_RAKAN_ID),...(require_rakan?[]:[SONA_RAKAN_ID])]
  };
}

export function prepare(data, settings={}) {
  const c={...DEFAULTS,...settings};
  if(c.mode==='sona'){
    c.frontline_max_range=DEFAULTS.frontline_max_range;
    c.min_backline_four_cost=0;
    c.min_backline_target_cost=0;
  }
  c.min_target_cost??=c.target_cost===4?c.min_four_cost:0;
  c.min_backline_target_cost??=c.target_cost===4?c.min_backline_four_cost:0;
  if(![1,2,3,4].includes(c.target_cost))throw Error('Target cost must be from 1 to 4.');
  for(const k of ['population','min_active_traits','min_four_cost','max_four_cost','max_low_cost','min_target_cost','min_backline_target_cost','min_five_cost','max_five_cost','min_trait_score','min_frontline','frontline_max_range','min_backline_four_cost','max_seconds','threads'])
    if(!Number.isInteger(c[k])||c[k]<0) throw Error(`Invalid ${k.replaceAll('_',' ')}`);
  if(c.population<1||c.population>16||c.max_seconds<1||c.threads<1||c.threads>16)throw Error('Population: 1–16; time limit: at least 1 second; workers: 1–16.');
  if(!['active_members','breakpoint','all_members'].includes(c.score_mode))throw Error('Unknown scoring method.');
  const tids=new Map(data.traits.map((t,i)=>[t.name,i]));
  if(c.min_five_cost>c.max_five_cost)throw Error('Five-cost minimum cannot exceed the maximum.');
  const requirements=traitRequirements(data,c);
  if(c.mode==='sona')requirements.push(...traitRequirements(data,{required_traits:{Collab:3},required_trait_mode:'at_least'}));
  const requiredIds=new Set(requirements.map(r=>r.index));
  if(!c.trait_bonuses||typeof c.trait_bonuses!=='object'||Array.isArray(c.trait_bonuses))throw Error('Trait bonuses must be a trait-to-count object.');
  for(const [trait,n]of Object.entries(c.trait_bonuses))
    if(!tids.has(trait)||!Number.isInteger(n)||n<0||n>16)throw Error('Choose a known trait and a bonus from 0 to 16.');
  const ids=new Set(data.units.map(u=>u.id));
  if([...new Set(c.exclude_unit_ids)].some(id=>!ids.has(id))||Object.keys(c.extra_traits).some(id=>!ids.has(id)))throw Error('Unknown champion in settings.');
  if(!Array.isArray(c.collab_unit_ids)||c.collab_unit_ids.some(id=>!ids.has(id)))throw Error('Unknown champion in settings.');
  if(!Array.isArray(c.required_unit_ids)||c.required_unit_ids.some(id=>!ids.has(id)))throw Error('Unknown champion in settings.');
  Object.assign(c,resolveChampionRules(c));
  const excluded=new Set(c.exclude_unit_ids);
  const requiredUnits=new Set(c.required_unit_ids);
  // Mandatory units sort to the front, so DFS can force that prefix without testing each finished lineup.
  const allTraits=data.units.map(u=>effectiveTraits(u,c));
  if(allTraits.some(ts=>ts.some(t=>!tids.has(t))))throw Error('Unknown extra trait.');
  const membership=data.traits.map(t=>allTraits.filter(ts=>ts.includes(t.name)).length);
  // A one-unit opening tier can still belong to a multi-champion trait (Heartsteel, R&B).
  const ordinary=data.traits.map(t=>isNonUniqueTrait(t,data.units.filter(u=>u.traits.includes(t.name)).length));
  const sonaIndex=data.units.findIndex(u=>u.name==='Sona');
  const bands=sonaAutoBand(c)?SONA_BANDS.flatMap((name,option)=>{
    const index=tids.get(name);
    return index===undefined?[]:[{index,option,weight:allTraits[sonaIndex]?.includes(name)?0:solverTraitWeight(name)}];
  }):[];
  const bonusBandMass=Math.max(0,...bands.map(band=>band.weight));
  for(const rule of requirements)rule.bandWeight=bands.find(band=>band.index===rule.index)?.weight||0;
  const bonuses=new Uint8Array(data.traits.map(t=>c.trait_bonuses[t.name]||0));
  const weights=new Uint8Array(data.traits.map(t=>solverTraitWeight(t.name)));
  const stride=Math.max(c.population,...data.traits.map((_,i)=>c.population*weights[i]+bonuses[i]))+1;
  const points=new Uint16Array(data.traits.length*stride);
  const thresholds=new Uint8Array(data.traits.length);
  data.traits.forEach((t,i)=>{
    const enabled=c.include_unique_traits||(c.min_active_traits?ordinary[i]:membership[i]>1);
    thresholds[i]=enabled?Math.min(...t.breakpoints):0;
    if(enabled)for(let n=0;n<stride;n++)points[i*stride+n]=solverTraitPoints(t,n,c.score_mode);
  });
  const groupIds=new Map();
  const pool=data.units.map((u,index)=>{
    const group=u.exclusive_group||u.id;
    if(!groupIds.has(group))groupIds.set(group,groupIds.size);
    const front=+(u.range<=c.frontline_max_range),four=+(u.cost===4);
    const ts=allTraits[index].map(t=>tids.get(t)).filter(t=>thresholds[t]>0||requiredIds.has(t));
    const target=+(u.cost===c.target_cost);
    return {...u,index,group:groupIds.get(group),front,four,target,five:+(u.cost===5),low:+(u.cost<=3),
      carry:+(target&&isBacklineCarry(u,c)),
      ts,traitMass:ts.reduce((sum,t)=>sum+(thresholds[t]?weights[t]:0),0)};
  }).filter(u=>!excluded.has(u.id)&&(c.include_seven_cost||u.cost!==7||(c.mode==='sona'&&requiredUnits.has(u.id))))
    .sort((a,b)=>Number(requiredUnits.has(b.id))-Number(requiredUnits.has(a.id))||b.carry-a.carry||(b.target*b.front)-(a.target*a.front)||b.front-a.front||b.ts.length-a.ts.length||a.index-b.index);
  const initialScore=data.traits.reduce((s,_,i)=>s+points[i*stride+bonuses[i]],0);
  const initialMass=data.traits.reduce((s,_,i)=>s+(thresholds[i]?bonuses[i]:0),0);
  const N=pool.length,front=new Uint16Array(N+1),target=new Uint16Array(N+1),back=new Uint16Array(N+1),five=new Uint16Array(N+1),mass=new Uint16Array((N+1)*stride);
  for(let i=N-1;i>=0;i--){
    front[i]=front[i+1]+pool[i].front;target[i]=target[i+1]+pool[i].target;back[i]=back[i+1]+pool[i].carry;five[i]=five[i+1]+pool[i].five;
    for(let s=1;s<=c.population;s++)mass[i*stride+s]=Math.max(mass[(i+1)*stride+s],s>=pool[i].slots?pool[i].traitMass+mass[(i+1)*stride+s-pool[i].slots]:0);
  }
  if(initialMass+mass[c.population]+bonusBandMass>255)throw Error('Combined trait bonuses exceed the supported score range. Reduce bonus counts.');
  const distinctThresholds=new Uint8Array(data.traits.map((t,i)=>ordinary[i]?thresholds[i]:0));
  const distinctTraits=[...distinctThresholds.keys()].filter(i=>distinctThresholds[i]);
  const potential=c.min_active_traits?distinctTraits.map(t=>{
    const suffix=new Uint16Array(N+1);
    for(let i=N-1;i>=0;i--)suffix[i]=suffix[i+1]+(pool[i].ts.includes(t)?weights[t]:0);
    return suffix;
  }):[];
  const requiredSuffix=requirements.map(r=>{const suffix=new Uint16Array(N+1);for(let i=N-1;i>=0;i--)suffix[i]=suffix[i+1]+Number(pool[i].ts.includes(r.index));return suffix;});
  return {c,pool,points,thresholds,stride,front,target,back,five,mass,bonuses,weights,initialScore,initialMass,requirements,requiredSuffix,requiredUnits,distinctTraits,distinctThresholds,potential,bands,bonusBandMass};
}

export function solve(data,settings={},options={}) {
  return solvePrepared(data,prepare(data,settings),options);
}

export function solveSonaBatch(data,settings,options={}){
  const p=prepare(data,settings),{c,pool,requiredUnits}=p;
  const fixed=pool.filter(unit=>requiredUnits.has(unit.id));
  const first=fixed.length,shards=pool.length-first;
  if(first!==requiredUnits.size||!first||!shards||fixed.reduce((slots,unit)=>slots+unit.slots,0)>=c.population){
    return solvePrepared(data,p,options);
  }
  const started=Date.now(),deadline=options.deadline??started+c.max_seconds*1000;
  const limit=options.maxMatches??240;
  const cursors=options.after?.cursors?.slice()??Array(shards).fill(null);
  let next=options.after?.next??0,remaining=cursors.filter(cursor=>cursor!==false).length,matches=0,nodes=0;
  while(matches<limit&&remaining&&Date.now()<deadline){
    const shard=next;next=(next+1)%shards;
    if(cursors[shard]===false)continue;
    // Interleave disjoint first-optional-champion subtrees so one prefix cannot fill a batch.
    const result=solvePrepared(data,p,{...options,deadline,firstIndices:[0],firstOptional:first+shard,
      after:cursors[shard],maxMatches:Math.min(4,limit-matches),onProgress:undefined});
    matches+=result.matches;nodes+=result.nodes;
    if(result.status==='INCOMPLETE')return {status:'INCOMPLETE',cursor:null,matches,nodes};
    cursors[shard]=result.cursor??false;
    if(cursors[shard]===false)remaining--;
  }
  const status=remaining?(matches===limit?'BATCH':'INCOMPLETE'):'COMPLETE';
  return {status,cursor:status==='BATCH'?{next,cursors}:null,matches,nodes};
}

function solvePrepared(data,p,options) {
  const {c,pool:U,points,thresholds,stride,front:SF,target:ST,back:SB,five:SFive,mass:M,bonuses,weights,initialScore,initialMass,requirements,requiredSuffix,requiredUnits,distinctTraits,distinctThresholds,potential,bands,bonusBandMass}=p;
  const counts=new Uint8Array(bonuses),chosen=new Uint8Array(c.population),groups=new Uint8Array(data.units.length);
  const {after,maxMatches=Infinity}=options;
  const auto=sonaAutoBand(c),recordSize=solverRecordSize(c),chunkRows=Math.max(1,Math.min(4096,maxMatches));
  let output=new Uint8Array(recordSize*chunkRows),pos=0,matches=0,nodes=0,finished=0,stopped=false;
  const started=Date.now(),deadline=options.deadline||started+c.max_seconds*1000;
  let lastReport=started;
  const histogram=new Array(256).fill(0);
  const missingRequired=requiredUnits.size>U.filter(u=>requiredUnits.has(u.id)).length;
  const deficits=new Uint8Array(256);
  let activeDistinct=distinctTraits.filter(t=>counts[t]>=distinctThresholds[t]).length;
  const partitions=options.firstIndices||U.map((_,i)=>i);
  const poolIndex=maxMatches<Infinity?new Map(U.map((unit,i)=>[unit.index,i])):null;
  let cursor=null,hasMore=false;
  function flush(){if(pos){options.onChunk?.(output.slice(0,pos));output=new Uint8Array(recordSize*chunkRows);pos=0;}}
  function add(u){let delta=0;for(let j=0;j<u.ts.length;j++){const t=u.ts[j],n=counts[t],next=n+weights[t];counts[t]=next;if(c.min_active_traits&&distinctThresholds[t]>n&&distinctThresholds[t]<=next)activeDistinct++;delta+=points[t*stride+next]-points[t*stride+n];}return delta;}
  function remove(u){for(let j=0;j<u.ts.length;j++){const t=u.ts[j];counts[t]-=weights[t];if(c.min_active_traits&&distinctThresholds[t]>counts[t]&&distinctThresholds[t]<=counts[t]+weights[t])activeDistinct--;}}
  function save(depth,score,band){
    if(matches===maxMatches){hasMore=true;stopped=true;return;}
    matches++;histogram[score]++;
    if(matches===maxMatches)cursor=Array.from(chosen.subarray(0,depth),index=>poolIndex.get(index));
    if(options.countOnly)return;
    if(pos+recordSize>output.length)flush();
    for(let k=0;k<c.population;k++)output[pos++]=k<depth?chosen[k]:255;
    output[pos++]=score;
    if(band!==undefined)output[pos++]=band;
  }
  function recommendBand(depth,baseScore){
    let best=null,bestScore=-1,activates=false;
    for(const band of bands){
      if(!requirements.every(r=>{
        const n=counts[r.index]+(r.index===band.index?band.weight:0);
        return n>=r.min&&n<=r.max;
      }))continue;
      const t=band.index,n=counts[t],next=n+band.weight;
      const score=baseScore+points[t*stride+next]-points[t*stride+n];
      const activatesTrait=n<thresholds[t]&&next>=thresholds[t];
      if(score>bestScore||score===bestScore&&activatesTrait&&!activates){
        best=band;bestScore=score;activates=activatesTrait;
      }
    }
    if(best&&bestScore>=c.min_trait_score)save(depth,bestScore,best.option);
  }
  function visit(start,left,depth,four,five,low,target,front,back,score,mass,followingCursor){
    nodes++;
    if((nodes&262143)===0){
      const now=Date.now();
      if(now>=deadline){stopped=true;return;}
      if(now-lastReport>400){options.onProgress?.({nodes,matches,finished,total:partitions.length,elapsed:(now-started)/1000});lastReport=now;}
    }
    if(stopped||five+Math.min(left,SFive[start])<c.min_five_cost)return;
    for(let k=0;k<requirements.length;k++){
      const r=requirements[k],n=counts[r.index];
      if(n>r.max||n+Math.min(left,requiredSuffix[k][start])*r.weight+r.bandWeight<r.min)return;
    }
    if(c.min_active_traits>activeDistinct){
      if(!left)return;
      let needed=c.min_active_traits-activeDistinct;
      deficits.fill(0);
      for(let k=0;k<distinctTraits.length;k++){
        const t=distinctTraits[k], deficit=distinctThresholds[t]-counts[t];
        if(deficit>0&&deficit<=potential[k][start])deficits[deficit]++;
      }
      // Spend an optimistic remaining trait-count budget on the cheapest activations first.
      let budget=M[start*stride+left];
      for(let deficit=1;needed>0&&deficit<=budget;deficit++){
        const canActivate=Math.min(needed,deficits[deficit],Math.floor(budget/deficit));
        needed-=canActivate;budget-=canActivate*deficit;
      }
      if(needed>0)return;
    }
    if(left===0){
      if(followingCursor||depth<requiredUnits.size||target<c.min_target_cost||front<c.min_frontline||back<c.min_backline_target_cost)return;
      if(auto)recommendBand(depth,score);
      else if(score>=c.min_trait_score)save(depth,score);
      return;
    }
    const nc=Math.max(0,c.min_target_cost-target),nt=Math.max(0,c.min_frontline-front),nb=Math.max(0,c.min_backline_target_cost-back);
    if(left<Math.max(nc,nt+nb)||nc>ST[start]||nt>SF[start]||nb>SB[start]||U.length-start<Math.max(nc,nt+nb)||mass+M[start*stride+left]+bonusBandMass<c.min_trait_score)return;
    const shardStart=depth===requiredUnits.size?options.firstOptional:undefined;
    const end=depth<requiredUnits.size?start+1:shardStart===undefined?U.length:shardStart+1;
    // Skip DFS subtrees that precede the last row of the previous batch.
    const nextCursorIndex=followingCursor?after[depth]:-1;
    for(let i=Math.max(start,nextCursorIndex,shardStart??0);i<end&&i<U.length;i++){
      const u=U[i];
      if(u.slots>left||four+u.four>c.max_four_cost||five+u.five>c.max_five_cost||low+u.low>c.max_low_cost||groups[u.group])continue;
      if(nc>ST[i]||nt>SF[i]||nb>SB[i])break;
      chosen[depth]=u.index;groups[u.group]=1;
      const delta=add(u);
      visit(i+1,left-u.slots,depth+1,four+u.four,five+u.five,low+u.low,target+u.target,front+u.front,back+u.carry,score+delta,mass+u.traitMass,followingCursor&&i===nextCursorIndex);
      remove(u);groups[u.group]=0;
      if(stopped)return;
    }
  }
  for(const first of partitions){
    if(after&&first<after[0])continue;
    if(Date.now()>=deadline){stopped=true;break;}
    const u=U[first];
    if(!missingRequired&&(!requiredUnits.size||first===0)&&u&&u.slots<=c.population&&u.four<=c.max_four_cost&&u.five<=c.max_five_cost&&u.low<=c.max_low_cost){
      chosen[0]=u.index;groups[u.group]=1;const score=initialScore+add(u);
      visit(first+1,c.population-u.slots,1,u.four,u.five,u.low,u.target,u.front,u.carry,score,initialMass+u.traitMass,Boolean(after&&first===after[0]));
      remove(u);groups[u.group]=0;
    }
    if(stopped)break;finished++;
    options.onProgress?.({nodes,matches,finished,total:partitions.length,elapsed:(Date.now()-started)/1000});
  }
  flush();
  return {status:hasMore?'BATCH':stopped?'INCOMPLETE':'COMPLETE',cursor:hasMore?cursor:null,matches,nodes,finished,total:partitions.length,histogram,elapsed:(Date.now()-started)/1000};
}
