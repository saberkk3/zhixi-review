const V2_BACKUP='zhixi-v2-auto-backup';
const templates={
 marx:{S:[20,2],M:[10,3],Q:[2,10],X:[1,10]},
 news:{S:[10,2],M:[10,3],D:[3,5],Q:[2,10],X:[1,15]},
 history:{S:[10,2],M:[10,3],D:[3,5],Q:[2,10],X:[1,15]},
 writing:{T:[10,1],D:[4,5],Q:[2,10],W:[1,20],X:[3,10]}
};
function canonical(q){return JSON.stringify([q.type,String(q.stem||'').normalize('NFKC').replace(/\s+/g,'').toLowerCase()])}
function dedupeBank(s){
 const seen=new Map(),byId=new Map(s.questions.map(q=>[q.id,q]));db.aliases||={};
 for(const q of s.questions){
   const k=canonical(q),old=seen.get(k);
   if(!old||(!q.uncertain&&old.uncertain))seen.set(k,q)
 }
 const previous=new Set();
 for(const q of s.questions){const kept=seen.get(canonical(q));if(kept.id!==q.id){db.aliases[q.id]=kept.id;previous.add(q.id)}else delete db.aliases[q.id]}
 s.questions=Array.from(seen.values());
 const saved=db.sessions?.[s.id];if(saved?.ids?.some(id=>previous.has(id))){
   const anchor=alias(saved.ids[saved.idx]), ids=[...new Set(saved.ids.map(alias))], answers={};
   if(saved.mode==='exam'){
     db.previousExams||={};db.previousExams[s.id]={session:saved,questions:saved.ids.map(id=>byId.get(id))};delete db.sessions[s.id];return
   }
   for(const id of saved.ids){
     const a=saved.answers[id],target=alias(id),from=byId.get(id),to=byId.get(target);
     if(!a||!from||!to)continue;
     const copy=structuredClone(a);
     if(id!==target && from.options?.length){
       if(JSON.stringify([...from.options].sort())!==JSON.stringify([...to.options].sort()))continue;
       copy.selected=(a.selected||[]).map(l=>String.fromCharCode(65+to.options.indexOf(from.options[l.charCodeAt(0)-65])))
     }
     if(!answers[target]||(!answers[target].submitted&&copy.submitted))answers[target]=copy
   }
   saved.answers=answers;saved.ids=ids;saved.idx=Math.max(0,ids.indexOf(anchor))
 }
}
function alias(id){const seen=new Set();while(db.aliases?.[id]&&!seen.has(id)){seen.add(id);id=db.aliases[id]}return id}

function v2Init(){db.sessions||={};db.aliases||={};db.studyMs||={};db.archivedSubjects||=[];const allowed=new Set(initial.subjects.map(x=>x.id));for(const s of db.subjects.filter(s=>!allowed.has(s.id)))if(!db.archivedSubjects.some(x=>x.id===s.id))db.archivedSubjects.push(s);db.subjects=db.subjects.filter(s=>allowed.has(s.id));for(const source of initial.subjects){let current=db.subjects.find(x=>x.id===source.id);if(!current){current=structuredClone(source);db.subjects.push(current)}let byId=new Set(current.questions.map(q=>q.id));for(const q of source.questions)if(!byId.has(q.id))current.questions.push(structuredClone(q));dedupeBank(current)}if(!allowed.has(db.active))db.active=initial.subjects[0].id;syncSeed();syncProject(db.syncJournal);try{let old=localStorage.getItem(V2_BACKUP);if(!old||Date.now()-JSON.parse(old).time>86400000)localStorage.setItem(V2_BACKUP,JSON.stringify({time:Date.now(),data:db}))}catch{}}
function persistSession(){if(!db.sessions)db.sessions={};if(session?.subject===subject().id&&session.ids){db.sessions[subject().id]=session;save()}}
function restoreSession(){session=db.sessions?.[subject().id]||null;if(session){session.ids=[...new Set(session.ids.map(alias))].filter(id=>qs().some(q=>q.id===id));if(!session.ids.length){session=null;return}session.idx=Math.min(session.idx,session.ids.length-1);session.subject=subject().id}}
function switchSubject(id){persistSession();db.active=id;restoreSession();save();go('home')}
function examSetup(){const tpl=templates[subject().id];return '<div class="notice">模拟分值方案（非教师确认的正式考试分值）；客观题自动评分，主观题交卷后自评。</div>'+Object.entries(tpl).map(([t,[n,p]])=>'<div class="row" style="justify-content:space-between"><b>'+types[t]+'</b><span>'+n+' 道 × '+p+' 分</span></div>').join('')+'<label>考试时长（分钟）<input id="minutes" type="number" min="1" max="240" value="90"></label>'+btn('开始考试 · 100 分','examStart')}
function startExam(){let tpl=templates[subject().id],picked=[];const suitable=(q,t)=>q.type===t&&!q.uncertain&&(objective(q)?gradable(q):q.answer&&!q.stem.includes('材料未拍全'));for(const [t,[n,p]] of Object.entries(tpl)){const pool=shuffle(qs().filter(q=>suitable(q,t)));if(pool.length<n){toast(types[t]+'可用题不足 '+n+' 道，请补充已核对试题');return}picked.push(...pool.slice(0,n))}start(picked,'exam',Math.max(1,Math.min(240,Number($('#minutes').value)||90)));session.points=Object.fromEntries(picked.map(q=>[q.id,tpl[q.type][1]]));persistSession()}
function examResult(){let points=session.points||{},obj=0,sub=0,max=0,pending=0;for(const id of session.ids){const q=qs().find(x=>x.id===id);if(!q)continue;const p=points[id]||templates[subject().id]?.[q.type]?.[1]||0,a=state(q);max+=p;if(gradable(q)){if(a.ok)obj+=p}else if(a.grade===undefined)pending+=p;else sub+=a.grade}return '<div class="notice">客观题 '+obj+' 分 · 主观自评 '+sub+' 分<br>当前得分 '+(obj+sub)+' / '+max+' 分'+(pending?'（待自评 '+pending+' 分）':'')+'</div>'}
function examGrade(q,a){let p=session.points?.[q.id]||templates[subject().id]?.[q.type]?.[1]||0;return '<label>对照参考答案自评（0–'+p+' 分）<input id="grade" type="number" min="0" max="'+p+'" value="'+(a.grade??'')+'"></label>'+btn('保存自评分','gradeExam','','secondary')}
function gradeExam(){const q=current();if(!q||objective(q)||!session.review)return;const a=state(q),p=session.points?.[q.id]||templates[subject().id]?.[q.type]?.[1]||0,raw=$('#grade').value,n=Number(raw);if(raw===''||!Number.isFinite(n)||n<0||n>p){toast('请输入有效分数');return}a.grade=n;persistSession();render()}
function clozeAnswer(ans){let arr=String(ans||'').split(/([，。；：、\n])/);return arr.map((x,i)=>i%2===0&&x.length>3?'▉'.repeat(Math.min(5,x.length))+x.slice(Math.min(5,x.length)):x).join('')}
function restoreAutoBackup(){try{let x=JSON.parse(localStorage.getItem(V2_BACKUP));if(!x?.data){toast('无自动备份');return}if(!confirm('恢复自动备份？同步记录仍会合并，建议先导出当前备份。'))return;db=x.data;session=null;v2Init();syncSeed();syncPersist();restoreSession();go('home');toast('已恢复自动备份')}catch{toast('自动备份不可用')}}
function checkUpdate(){if(window.AndroidOffline?.openReleases)window.AndroidOffline.openReleases();else window.open?.('https://github.com/saberkk3/zhixi-review/releases','_blank')}
let lastStudy=Date.now();setInterval(()=>{let now=Date.now(),delta=now-lastStudy;lastStudy=now;if(typeof db==='undefined'||document.hidden||!['practice','materials'].includes(view)||delta>20000)return;let id=subject().id;db.studyMs||={};db.studyMs[id]=(db.studyMs[id]||0)+delta;save()},10000);
function projectionJournal(j){
 const out=syncEmpty();
 for(const k of ['favorites','resets'])for(const [old,x] of Object.entries(j[k]||{})){
  const id=alias(old),y=out[k][id],cmp=compareStamp(x,y);
  if(!y||cmp>0||(k==='favorites'&&cmp===0&&x.value))out[k][id]=x
 }
 for(const [old,x] of Object.entries(j.baseline||{})){
  const id=alias(old),y=out.baseline[id];
  if(!y)out.baseline[id]={...x};
  else out.baseline[id]={...y,attempts:y.attempts+x.attempts,correct:y.correct+x.correct,wrong:y.wrong||x.wrong,streak:Math.min(y.streak,x.streak),due:Math.min(y.due,x.due)}
 }
 for(const [id,e] of Object.entries(j.events||{}))out.events[id]={...e,q:alias(e.q)};
 return out
}
