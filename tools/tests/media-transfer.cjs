const assert=require('node:assert/strict'),fs=require('fs'),vm=require('vm');
const base='app/src/main/assets/';
let upstream=fs.readFileSync(base+'youtube-premium.js','utf8');
let kt=fs.readFileSync('app/src/main/java/com/hasharferyf/yttune/MainActivity.kt','utf8');
let count=0;
for(let [,from,to] of kt.matchAll(/\.replace\("([^"]+)",\s*"([^"]+)"\)/g)){
 assert.equal(upstream.split(from).length,2);
 upstream=upstream.replace(from,to);count++;
}
assert.equal(count,2);
const script=fs.readFileSync(base+'native.js','utf8');
new vm.Script(script+'\n'+upstream);
const events={},media={paused:false,ended:false,videoWidth:1280,videoHeight:720,closest(){},play(){this.paused=false;return Promise.resolve()},pause(){this.paused=true}};
global.top=global.self=global.window=global;
global.document={querySelectorAll(){return [media]},addEventListener(name,f){events[name]=f}};
let chunks=[],size,token='9'.repeat(32),cancel=false,report;
global.TunePort={postMessage(msg){
 const [kind,id,key,offset,data]=msg.split('|');
 function ack(s){queueMicrotask(()=>TunePort.onmessage({data:id+'|'+s}))}
 if(kind==='media'){report=msg;return}
 if(kind==='begin'){size=Number(key);chunks=[];ack(token)}
 if(kind==='chunk'){
  assert.equal(key,token);assert.equal(Number(offset),chunks.length*49152);
  const raw=Buffer.from(data,'base64');assert(raw.length<=49152);chunks.push(raw);
  ack(cancel?'fail':Number(offset)+raw.length===size?'done':'next')
 }
}};
vm.runInThisContext(script);
events.playing();assert.equal(report,'media|play|1280|720');
tuneControl('pause');events.pause();assert.equal(report,'media|pause|1280|720');
tuneControl('play');assert(!media.paused);
(async()=>{
 for(let n of [1,49151,49152,49153,10485761]){
 const b=require('node:crypto').randomBytes(n);
 await tuneSave(new Blob([b],{type:'audio/mpeg'}),'song.mp3');
 assert.deepEqual(Buffer.concat(chunks),b);console.log('OK',n,chunks.length)
 }
 cancel=true;await assert.rejects(tuneSave(new Blob(['test'],{type:'video/mp4'}),'v.mp4'));
 console.log('PASS integration syntax, playback events, round trips and cancellation');
})()
