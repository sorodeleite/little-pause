// 앱 코드보다 먼저 돌아야 불러오는 화면이 도중에 바뀌지 않는다. 로고 색을 고르고, 게임 점 크기를 core.js 의 fit 과 똑같이 맞춘다
{const r=document.documentElement,d=devicePixelRatio||1,w=innerWidth,h=innerHeight;let k=Math.max(1,Math.ceil(1.3*d-.01));while(k>1&&(w*d/k<236||h*d/k<360))k--;while(Math.min(w,h)*d/k>520)k++;r.style.fontSize=k/d*10+'px';r.dataset.l=Math.random()*6|0}
// 메신저 안의 창으로 열렸으면 쓰던 사람도 원래 쓰는 브라우저로 넘긴다. 창마다 한 번만 하고, 메신저 안에 적어 둔 것은 그대로 남는다. 메신저 안은 저장이 따로라 거기서 시작하면 나중에 다이어리를 못 찾는다
// 저절로 넘기는 것은 길이 열려 있다고 알려진 앱(sure)에서만 한다. 막아 둔 앱에서 넘기려 하면 오류 창이 뜨거나 화면이 통째로 사라진다
// 안드로이드의 트위터, 틱톡, 위챗은 아예 막혀 있어 ''. 나머지는 눌렀을 때(tap)만 해 보고, 안 되면 복사한 링크로 안내한다(gcal.js 의 brAsk)
{const u=navigator.userAgent,sure=/Instagram|Barcelona|FBA[NV]|FB_IAB|NAVER\(|DaumApps|BAND\//i.test(u);
self.hopTo=(h,tap)=>{const e=encodeURIComponent(h);
 if(/KAKAOTALK/i.test(u))return'kakaotalk://web/openExternal?url='+e;
 if(/\bLine\//i.test(u))return h.replace(/^([^?#]*)(\?[^#]*)?/,(m,a,q)=>/openExternalBrowser/.test(q)?m:a+(q?q+'&':'?')+'openExternalBrowser=1');
 if(/Android/.test(u))return/Twitter|musical_ly|trill|Bytedance|MicroMessenger/i.test(u)||/\/\/t\.co\//.test(document.referrer)||!sure&&!tap?'':'intent://'+h.replace(/^https?:\/\//,'')+'#Intent;scheme=https;end';
 if(!tap||!/iPhone|iPad/.test(u))return'';
 return/Instagram/i.test(u)?'instagram://extbrowser/?url='+e:/Barcelona/i.test(u)?'barcelona://extbrowser/?url='+e:'x-safari-'+h};
// iOS 외부 앱 링크와 불확실한 Android intent는 실패해도 복사 안내가 남도록 별도 프레임에서 연다.
self.hopGo=t=>{
 const frame=/^(x-safari-|instagram:|barcelona:)/i.test(t)||(!sure&&t.startsWith('intent:'));
 if(!frame){location.href=t;return}
 const f=document.createElement('iframe');f.hidden=true;f.src=t;(document.body||document.documentElement).append(f);
 self.setTimeout?.(()=>f.remove(),4000)
};
try{if(!sessionStorage.hop){sessionStorage.hop=1;const t=hopTo(location.href);if(t&&t!==location.href)hopGo(t)}}catch{}}
