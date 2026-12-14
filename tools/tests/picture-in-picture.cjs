const fs=require('node:fs');
const vm=require('node:vm');
const assert=require('node:assert/strict');
const code=fs.readFileSync('app/src/main/assets/native.js','utf8');
const events={},state=[];
function node(parentElement){
 const attrs=new Set();
 return {parentElement,hasAttribute:k=>attrs.has(k),setAttribute:k=>attrs.add(k),removeAttribute:k=>attrs.delete(k),closest:()=>null}
}
const parent=node(null);
const video={...node(parent),videoHeight:1080,videoWidth:1920,clientWidth:360,paused:false};
const secondary={...node(parent),videoHeight:1080,videoWidth:1920,clientWidth:400,paused:true};
let style=null;
const document={
 querySelectorAll:q=>q==='video,audio'?[secondary,video]:[secondary,video,parent],
 createElement:()=>({remove(){style=null}}),
 getElementById:()=>style, documentElement:{append(el){style=el}},
 addEventListener:(k,f)=>events[k]=f
};
const main={document,TunePort:{postMessage:m=>state.push(m)}};
main.window=main;main.self=main;main.top=main;
vm.runInNewContext(code,main);
events.playing();
assert.equal(state.at(-1),'media|play|1920|1080');
main.tuneControl('float');
assert(video.hasAttribute('data-tune-player'));
assert(!secondary.hasAttribute('data-tune-player'));
assert(style.textContent.includes('object-fit:contain'));
video.paused=true;secondary.paused=false;events.playing();
assert(secondary.hasAttribute('data-tune-player'));
assert(!video.hasAttribute('data-tune-player'));
main.tuneControl('restore');
assert(!style && !parent.hasAttribute('data-tune-frame') && !secondary.hasAttribute('data-tune-player'));
let sub={top:main};sub.self=sub;sub.window=sub;
vm.runInNewContext(code,sub);
assert.equal(sub.tuneSave,undefined);
console.log('PASS floating layout, active video swap, cleanup and iframe isolation')
