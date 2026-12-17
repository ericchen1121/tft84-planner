const EQUIPMENT=JSON.parse(document.getElementById('equipment-data').textContent);
const equipmentUI={page:0,pageSize:24,selected:null};
const equipmentById=new Map(EQUIPMENT.items.map(a=>[a.id,a]));
const equipmentColors={normal:'#8dbbff',radiant:'#facc15',emblem:'#8ed7c4',artifact:'#f97316',component:'#a6b6ce',support:'#76d3eb',other:'#c7b7a0'};
function itemDescription(a){return equipmentText(a,getLanguage()).replaceAll('[unavailable]',t('[unavailable]')).replaceAll('[current game value]',t('Current game value')).replaceAll('[source values differ]',t('Unconfirmed value'));}
function appendArtifactBadge(node,item){
 // Lightshield Crest already includes the reference mark in its source artwork.
 if(item.category!=='artifact'||item.id==='DA_Artifact_LightshieldCrest')return;
 const badge=el('span','artifact-corner-badge');badge.setAttribute('aria-hidden','true');node.append(badge);
}
function equipmentIcon(a,recipe=false){const box=el('span','equipment-icon'+(recipe?' recipe-icon':'')),fallback=el('span','equipment-icon-fallback','◇');box.dataset.itemCategory=a.category;box.title=equipmentName(a,getLanguage());box.append(fallback);const image=new Image();image.alt=equipmentName(a,getLanguage());image.loading='lazy';image.src=a.image;image.addEventListener('load',()=>{fallback.hidden=true;});image.addEventListener('error',()=>image.remove());box.append(image);appendArtifactBadge(box,a);return box;}
function equipmentRecipe(a){
 const row=el('div','equipment-recipe');
 if(!a.recipe.length){row.append(el('span','equipment-no-recipe',t(a.category==='component'?'Item component':'No component recipe')));return row;}
 const names=a.recipe.map(id=>equipmentName(equipmentById.get(id),getLanguage()));row.setAttribute('role','group');row.setAttribute('aria-label',t('Recipe: {formula}',{formula:names.join(' + ')+' = '+equipmentName(a,getLanguage())}));
 for(const [index,id]of a.recipe.entries()){if(index)row.append(el('span','recipe-symbol','+'));row.append(equipmentIcon(equipmentById.get(id),true));}row.append(el('span','recipe-symbol','='),equipmentIcon(a,true));return row;
}
function equipmentStats(a,full=false){const stats=el('div','equipment-stats');for(const s of full?a.stats:a.stats.slice(0,3))stats.append(el('span','',s.value.replaceAll('[unavailable]',t('[unavailable]')).replaceAll('[source values differ]',t('Unconfirmed value'))+' '+t(s.label)));return stats;}
function equipmentNotes(a){const notes=el('div','augment-notes');if(getLanguage()==='zh-Hant'&&(!a.name_zh||!a.description_zh))notes.append(el('small','',t('Untranslated fields use English.')));if(a.missing_values.length)notes.append(el('small','source-missing',t('Some values are missing from the source.')));if(a.conflicting_values.length)notes.append(el('small','source-missing',t('Source values conflict; unconfirmed numbers are left blank.')));return notes;}
function renderEquipment(reset=false){
 if(reset)equipmentUI.page=0;const rows=filterEquipment(EQUIPMENT.items,{query:$('equipment-query').value,category:$('equipment-category').value,craftable:$('equipment-craftable').value,component:$('equipment-component').value},getLanguage());
 const pages=Math.max(1,Math.ceil(rows.length/equipmentUI.pageSize));equipmentUI.page=Math.min(equipmentUI.page,pages-1);const fragment=document.createDocumentFragment();
 for(const a of rows.slice(equipmentUI.page*equipmentUI.pageSize,(equipmentUI.page+1)*equipmentUI.pageSize)){
  const card=el('button','info-card equipment-card');card.type='button';card.style.setProperty('--rarity',equipmentColors[a.category]);card.setAttribute('aria-label',t('View {name} item',{name:equipmentName(a,getLanguage())}));card.setAttribute('aria-haspopup','dialog');
  const header=el('div','augment-card-header'),title=el('div','augment-title');title.append(el('strong','',equipmentName(a,getLanguage())));if(getLanguage()==='zh-Hant'&&a.name_zh)title.append(el('small','',a.name));header.append(equipmentIcon(a),title);card.append(header,el('span','equipment-category-label',t(EQUIPMENT_CATEGORIES[a.category])),equipmentStats(a),el('p','augment-description',itemDescription(a)),equipmentNotes(a),equipmentRecipe(a),el('span','info-card-more',t('View full item details')));card.addEventListener('click',()=>showEquipment(a.id));fragment.append(card);
 }
 $('equipment-grid').replaceChildren(fragment);$('equipment-total').textContent=String(EQUIPMENT.items.length);$('equipment-count').textContent=t('{n} / {total} items',{n:rows.length,total:EQUIPMENT.items.length});$('equipment-empty').hidden=rows.length>0;$('equipment-page').textContent=t('Page {page} / {total}',{page:equipmentUI.page+1,total:pages});$('equipment-prev').disabled=equipmentUI.page===0;$('equipment-next').disabled=equipmentUI.page>=pages-1;$('equipment-snapshot').textContent=EQUIPMENT.mode+' / '+EQUIPMENT.patch+' · '+EQUIPMENT.snapshot_date;
}
function populateEquipmentFilters(){
 const category=$('equipment-category'),component=$('equipment-component'),c=category.value,i=component.value;category.replaceChildren(new Option(t('All item categories'),''));for(const [key,label]of Object.entries(EQUIPMENT_CATEGORIES))category.append(new Option(t(label),key));category.value=c;
 component.replaceChildren(new Option(t('Any recipe component'),''));for(const a of EQUIPMENT.items.filter(a=>a.category==='component').sort((a,b)=>equipmentName(a,getLanguage()).localeCompare(equipmentName(b,getLanguage()),getLanguage())))component.append(new Option(equipmentName(a,getLanguage()),a.id));component.value=i;
}
function showEquipment(id){
 const a=equipmentById.get(id);if(!a)return;equipmentUI.selected=id;const content=el('div','equipment-detail-content');content.style.setProperty('--rarity',equipmentColors[a.category]);const header=el('div','augment-card-header'),title=el('div','augment-title'),heading=el('h2','',equipmentName(a,getLanguage()));heading.id='equipment-title';title.append(heading);if(getLanguage()==='zh-Hant'&&a.name_zh)title.append(el('p','',a.name));header.append(equipmentIcon(a),title);content.append(header,el('p','equipment-category-label',t(EQUIPMENT_CATEGORIES[a.category])),equipmentStats(a,true),el('p','augment-full-description',itemDescription(a)),equipmentNotes(a));
 if(a.unique)content.append(el('p','field-hint',t('Unique: one per champion.')));
 content.append(el('h3','',t('Component recipe')),equipmentRecipe(a));
 if(a.recipe.length)content.append(el('p','field-hint',a.recipe.map(id=>equipmentName(equipmentById.get(id),getLanguage())).join(' + ')+' = '+equipmentName(a,getLanguage())));
 for(const [label,related]of [['Normal version',a.from],['Radiant version',a.upgrade]])if(related){const target=equipmentById.get(related),row=el('div','equipment-related');row.append(el('span','',t(label)));const button=el('button','outline-button',equipmentName(target,getLanguage()));button.type='button';button.addEventListener('click',()=>showEquipment(related));row.append(button);content.append(row);}
 const source=el('p','field-hint',t('Equipment source:')+' '),link=el('a','','MetaTFT · PBE / '+EQUIPMENT.patch);link.href=EQUIPMENT.source;link.target='_blank';link.rel='noopener noreferrer';source.append(link,document.createTextNode(' · '+EQUIPMENT.snapshot_date));content.append(source);$('equipment-detail').replaceChildren(content);if(!$('equipment-dialog').open)$('equipment-dialog').showModal();
}
function bindEquipment(){populateEquipmentFilters();$('equipment-query').addEventListener('input',()=>renderEquipment(true));for(const id of ['equipment-category','equipment-craftable','equipment-component'])$(id).addEventListener('change',()=>renderEquipment(true));$('equipment-reset').addEventListener('click',()=>{for(const id of ['equipment-query','equipment-category','equipment-craftable','equipment-component'])$(id).value='';renderEquipment(true);});for(const [id,delta]of [['equipment-prev',-1],['equipment-next',1]])$(id).addEventListener('click',()=>{equipmentUI.page=Math.max(0,equipmentUI.page+delta);renderEquipment();$('equipment-query').scrollIntoView({block:'center'});});}
