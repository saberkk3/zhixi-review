const fs=require('fs'),vm=require('vm'),assert=require('assert');
const files=['bank','news','history','writing','materials','sync','v2','app'];const src=files.map(f=>fs.readFileSync('android-v2/assets/'+f+'.js','utf8')).join('\n');
function device(store={}){let elements={},doc={querySelector(s){return elements[s]||={innerHTML:'',textContent:'',hidden:false,value:'90'}},querySelectorAll(){return []},body:{classList:{toggle(){}}},addEventListener(){}},ctx=vm.createContext({document:doc,localStorage:{getItem(k){return store[k]},setItem(k,v){store[k]=v}},structuredClone,console,setInterval(){},setTimeout(){},clearTimeout(){},window:{scrollTo(){}},Date,Math});vm.runInContext(src,ctx);return {store,run:s=>vm.runInContext(s,ctx),ctx,elements}}
const a=device(),b=device();console.log(a.run('JSON.stringify(db.subjects.map(s=>({id:s.id,questions:s.questions.length,available:s.questions.reduce((a,q)=>(a[q.type]=(a[q.type]||0)+(!q.uncertain&&(objective(q)?gradable(q):q.answer&&!q.stem.includes("材料未拍全"))?1:0),a),{})})))'));
a.run("begin('sequential');state(current()).selected=['A'];session.idx=2;state(current()).text='测试';render()");let qid=a.run('current().id');const c=device(a.store);assert.equal(c.run('session.idx'),2);assert.equal(c.run('current().id'),qid);assert.equal(c.run('state(current()).text'),'测试');assert.equal(c.run('session.answers[session.ids[0]].selected[0]'),'A');
a.run("mark(current(),false);mark(current(),true);mark(current(),true)");assert(a.run('rec(current()).wrong'));a.run('mark(current(),true)');assert(!a.run('rec(current()).wrong'));
b.run("begin('sequential');mark(current(),true);syncFavorite(current().id,true)");a.ctx.remote=b.run('JSON.stringify(db.syncJournal)');a.run('db.syncJournal=syncMerge(db.syncJournal,JSON.parse(remote));syncProject(db.syncJournal)');const old=a.run('JSON.stringify(db.records)');a.run('db.syncJournal=syncMerge(db.syncJournal,JSON.parse(remote));syncProject(db.syncJournal)');assert.equal(a.run('JSON.stringify(db.records)'),old);
a.run('let duplicate={...qs()[0],id:"test-duplicate"};let n=qs().length;qs().push(duplicate);dedupeBank(subject());if(qs().length!==n)throw Error("dedupe")');
for(const id of ['marx','news','history','writing']){a.run('switchSubject("'+id+'");begin("exam");startExam()');console.log(id,a.run('session?.ids?.length||0'),a.run('session?.points?Object.values(session.points).reduce((a,b)=>a+b,0):0'));assert.equal(a.run('Object.values(templates[subject().id]).reduce((a,[n,p])=>a+n*p,0)'),100);if(a.run('session?.ids?.length')){assert.equal(a.run('Object.values(session.points).reduce((a,b)=>a+b,0)'),100);a.run('finishExam()');let num=a.run('Object.keys(db.syncJournal.events).length');a.run('finishExam()');assert.equal(a.run('Object.keys(db.syncJournal.events).length'),num)}}
a.run("go('materials')");assert(a.elements['#main'].innerHTML.includes('reader-layout'));a.run("go('settings')");assert(a.elements['#main'].innerHTML.includes('syncBox'));console.log('PASS: persistence, three-correct wrong removal, duplicate sync, dedupe, template arithmetic, responsive DOM');
const oldStore={};
let legacy=JSON.parse(a.run('JSON.stringify(initial)'));
legacy.active='news';let list=legacy.subjects[1].questions;
let pair=Object.values(Object.groupBy(list,q=>q.type+q.stem)).find(g=>g.length>1);
let [one,two]=pair.map(q=>q.id);
legacy.records[one]={attempts:2,correct:1,wrong:true,streak:0,due:0};
legacy.records[two]={attempts:3,correct:2,wrong:false,streak:1,due:1};
legacy.favorites[two]=true;
legacy.sessions={news:{mode:'sequential',ids:[two,one,list.at(-1).id],idx:2,answers:{},subject:'news'}};
oldStore['zhixi-android-v1']=JSON.stringify(legacy);
for(let i=0;i<2;i++){
 const d=device(oldStore);
 assert.equal(d.run('db.subjects.flatMap(x=>x.questions).length'),596);
 assert(d.run('db.subjects.every(s=>new Set(s.questions.map(canonical)).size===s.questions.length)'));
 assert.equal(d.run('current().id'),list.at(-1).id);
 assert.equal(d.run('session.ids.length'),2);
 assert.equal(d.run('db.records["'+one+'"].attempts'),5);
 assert.equal(d.run('db.records["'+one+'"].correct'),3);
 assert(d.run('db.favorites["'+one+'"]'));
 assert.equal(d.run('let sample={id:"test",questions:[{type:"S",stem:"新闻",id:"s"},{type:"D",stem:"新闻",id:"d"},{type:"S",stem:" 新 闻",id:"s2"}]};dedupeBank(sample);sample.questions.length'),2);
}
console.log('PASS: 596 unique, cross-type preserved, merge and restart twice');

const fresh=device();
fresh.run("switchSubject('news')");
assert.equal(fresh.run("new Set(qs().filter(q=>q.type==='Q').map(q=>q.topic)).size"),108);
assert.equal(fresh.run("new Set(qs().filter(q=>q.stars>=4&&objective(q)).map(q=>q.topic)).size"),59);
assert(fresh.run("qs().every(q=>q.stars&&q.answer&&q.explanation&&(!objective(q)||[...q.answer].every(l=>q.options[l.charCodeAt(0)-65])))"));
fresh.run("begin('priority')");assert(fresh.run("session.ids.length>=118"));
fresh.run("switchSubject('writing')");assert.equal(fresh.run("qs().filter(q=>q.type==='W').length"),10);
assert.equal(fresh.run("qs().filter(q=>q.type==='Q').length"),23);
console.log('PASS 108 topics, 59 priority, 10 writing, 23 short answers');
const previous=src.replace(/function v2Init\(\)\{upgrade203\(\);upgrade204\(\);/,'function v2Init(){');
const before=device.toString().replace('vm.runInContext(src,ctx)','vm.runInContext(previous,ctx)');
const priorDevice=eval('('+before+')')();
assert.equal(priorDevice.run('db.subjects.flatMap(s=>s.questions).length'),451);
priorDevice.run("switchSubject('writing');begin('sequential');mark(current(),false);syncFavorite('writing-02-W-1',true);save()");
const updated=device(priorDevice.store);
assert.equal(updated.run("db.subjects.flatMap(s=>s.questions).length"),596);
assert(updated.run("db.archivedWriting203['writing-02-W-1']&&db.favorites['writing-02-W-1']&&rec(current()).wrong"));
updated.run("switchSubject('news');for(let i=0;i<10;i++){startExam();if(session.ids.length!==26||session.ids.some(id=>qs().find(q=>q.id===id).uncertain))throw Error('exam')}");
console.log('PASS simulated 2.0.2 migration, archived favorites, exam exclusions');


const reviewed=device();
const library=JSON.parse(reviewed.run('JSON.stringify(MATERIALS)'));
assert.equal(library.news.sections.length,13);assert.equal(library.writing.sections.length,24);
assert.equal(library.news.sections.flatMap(x=>x.body.split('\n')).filter(x=>x.includes('★')).length,108);
assert(!JSON.stringify(library).match(/电话便高低声|教材正文核对版 ·|朴素（亦译|第一次世界大战后废除/));
const find204=id=>reviewed.run('db.subjects.flatMap(s=>s.questions).find(q=>q.id==='+JSON.stringify(id)+')');
assert(!find204('n203-Q-35').uncertain);assert(find204('n203-Q-45').answer.includes('调研引导'));
assert(find204('writing-01-D-2').answer.includes('四个主要因素'));assert(!find204('writing-10-Q-2').answer.includes('重要性、显著性'));
reviewed.run("let custom=db.subjects.flatMap(s=>s.questions).find(q=>q.id==='n203-Q-35');Object.assign(custom,corrections204[custom.id].old);custom.answer='个人笔记';save()");
assert.equal(device(reviewed.store).run("db.subjects.flatMap(s=>s.questions).find(q=>q.id==='n203-Q-35').answer"),'个人笔记');
console.log('PASS 204 textbook corrections, topics and custom notes');
const older203=src.replace('upgrade203();upgrade204();','upgrade203();');
const dev203=eval('('+device.toString().replace('vm.runInContext(src,ctx)','vm.runInContext(older203,ctx)')+')')();
dev203.run("switchSubject('writing');begin('sequential');mark(current(),false);save()");
const dev204=device(dev203.store);
assert(dev204.run("rec(current()).wrong && qs().find(q=>q.id==='writing-10-Q-2').answer.includes('四个主要因素')"));
assert(dev204.run("db.subjects.find(s=>s.id==='news').questions.filter(q=>q.uncertain).length===10"));
console.log('PASS simulated 2.0.3 to 2.0.4 with active wrong question');
