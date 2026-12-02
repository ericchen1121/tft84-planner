function populateRequiredTraits(){
 const words=$('required-query').value.trim().toLowerCase().split(/\s+/).filter(Boolean),grid=$('required-options');grid.replaceChildren();
 for(const trait of DATA.traits.filter(trait=>EMBLEM_TRAITS.includes(trait.name)).sort((a,b)=>traitLabel(a.name).localeCompare(traitLabel(b.name),getLanguage()))){
  if(!words.every(word=>traitSearchText([trait.name]).toLowerCase().includes(word)))continue;
  const row=el('div','required-choice'),label=el('label'),check=el('input'),level=el('select');
  check.type='checkbox';check.checked=Object.hasOwn(state.required,trait.name);check.dataset.requiredTrait=trait.name;check.setAttribute('aria-label',t('Require {trait}',{trait:traitLabel(trait.name)}));
  label.append(check,el('span','',traitLabel(trait.name)));row.classList.toggle('selected',check.checked);
  for(const n of [...trait.breakpoints].sort((a,b)=>a-b))level.append(new Option(String(n),String(n)));
  level.value=String(state.required[trait.name]||Math.min(...trait.breakpoints));level.disabled=!check.checked;level.setAttribute('aria-label',t('Required tier for {trait}',{trait:traitLabel(trait.name)}));
  check.addEventListener('change',()=>{if(check.checked)state.required[trait.name]=Number(level.value);else delete state.required[trait.name];row.classList.toggle('selected',check.checked);level.disabled=!check.checked;renderRequirements();markDirty();});
  level.addEventListener('change',()=>{if(check.checked){state.required[trait.name]=Number(level.value);renderRequirements();markDirty();}});
  row.append(label,level);grid.append(row);
 }
 $('required-options-empty').hidden=grid.children.length>0;
}
function renderRequirements(){
 const list=$('required-list');list.replaceChildren();
 for(const [name,n]of Object.entries(state.required)){
  const row=el('div','required-row');row.append(el('span','',traitLabel(name)),el('strong','',state.requiredMode==='exact_tier'?t('tier {n}',{n}):'≥ '+n));
  const remove=el('button','text-button','×');remove.type='button';remove.setAttribute('aria-label',t('Remove required {trait}',{trait:traitLabel(name)}));remove.addEventListener('click',()=>{delete state.required[name];populateRequiredTraits();renderRequirements();markDirty();});row.append(remove);list.append(row);
 }
 const n=Object.keys(state.required).length;$('required-selected').textContent=t('{n} traits selected',{n});$('clear-required').disabled=n===0;
}
function requiredSummary(c){return Object.entries(c.required_traits||{}).map(([name,n])=>traitLabel(name)+' '+(c.required_trait_mode==='exact_tier'?t('tier {n}',{n}):'≥ '+n)).join(' · ');}
function bindRequirements(){
 $('required-query').addEventListener('input',populateRequiredTraits);
 $('required-mode').addEventListener('change',()=>{state.requiredMode=$('required-mode').value;renderRequirements();markDirty();});
 $('clear-required').addEventListener('click',()=>{state.required={};populateRequiredTraits();renderRequirements();markDirty();});
 renderRequirements();
}
const championRulePrefixes=['must-unit','ban-unit'];

function renderChampionRules(only){
 const roster=[...DATA.units].sort(compareChampionOptions);
 const {required_unit_ids,exclude_unit_ids}=lockedChampionRules();
 const fixed=[required_unit_ids,exclude_unit_ids];
 for(const [index,prefix] of championRulePrefixes.entries()){
  if(only&&only!==prefix)continue;
  const selected=state.championRules[index],other=state.championRules[1-index];
  let count=0;
  const query=$(prefix+'-query').value.trim().toLowerCase().split(/\s+/).filter(Boolean);
  const grid=$(prefix+'-options'),list=$(prefix+'-list'),scroll=grid.scrollTop;
  grid.replaceChildren();list.replaceChildren();
  for(const unit of roster){
   const name=unitLabel(unit),labelText=t('{name} · {cost}g',{name,cost:unit.cost});
   const locked=fixed.some(ids=>ids.includes(unit.id));
   const checked=locked?fixed[index].includes(unit.id):selected.has(unit.id);
   const lockTitle=exclude_unit_ids.includes(unit.id)?'Excluded by this solver':'Required by this solver';
   if(checked)count++;
   if(checked&&locked){const chip=el('span','extra-chip',labelText);chip.title=t(lockTitle);list.append(chip);}
   if(checked&&!locked){
    const chip=el('span','extra-chip',labelText),remove=el('button','','×');
    remove.type='button';remove.setAttribute('aria-label',t('Remove {name}',{name}));
    remove.addEventListener('click',()=>{selected.delete(unit.id);renderChampionRules();markDirty();});
    chip.append(remove);list.append(chip);
   }
   if(!query.every(word=>unitSearchText(unit).toLowerCase().includes(word)))continue;
   const row=el('label','required-choice'),check=el('input');
   check.type='checkbox';check.value=unit.id;check.checked=checked;check.disabled=locked;
   if(locked)row.title=t(lockTitle);
   row.classList.toggle('selected',check.checked);
   check.addEventListener('change',()=>{
    if(check.checked){selected.add(unit.id);other.delete(unit.id);}else selected.delete(unit.id);
    renderChampionRules();markDirty();
    [...$(prefix+'-options').querySelectorAll('input')].find(input=>input.value===unit.id)?.focus({preventScroll:true});
   });
   row.append(check,el('span','',labelText));grid.append(row);
  }
  grid.scrollTop=scroll;
  if(!grid.children.length)grid.append(el('p','field-hint',t('No matching champions.')));
  $(prefix+'-count').textContent=t('{n} champions selected',{n:count});
  $(prefix+'-clear').disabled=!selected.size;
 }
}

function bindChampionRules(){
 for(const [index,prefix] of championRulePrefixes.entries()){
  $(prefix+'-query').addEventListener('input',()=>renderChampionRules(prefix));
  $(prefix+'-clear').addEventListener('click',()=>{state.championRules[index].clear();renderChampionRules();markDirty();});
 }
 renderChampionRules();
}
