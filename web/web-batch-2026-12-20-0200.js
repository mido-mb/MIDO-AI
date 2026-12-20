/* MIDO AI web batch 2026-12-20 02:00 - productivity lab. Local-only, no external APIs. */
(function () {
'use strict';
if (document.getElementById('midoLabCard')) return;
var tries = 0;
function init() {
  var sheet = document.querySelector('#settingsOverlay .sheet');
  if (!sheet) { if (++tries < 40) setTimeout(init, 500); return; }
  if (document.getElementById('midoLabCard')) return;
  var $ = function (id) { return document.getElementById(id); };
  var esc = function (s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]; }); };
  var load = function (k, d) { try { var v = JSON.parse(localStorage.getItem(k)); return v == null ? d : v; } catch (e) { return d; } };
  var save = function (k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} };
  var dstr = function (d) { return d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0'); };
  var today = function () { return dstr(new Date()); };
  var copy = function (t, el) { if (navigator.clipboard) navigator.clipboard.writeText(t).then(function(){ if(el) el.textContent='تم النسخ ✓'; }); };
  var dl = function (name, blob) { var a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=name; a.click(); setTimeout(function(){URL.revokeObjectURL(a.href);},2000); };

  var style = document.createElement('style');
  style.textContent = '.ml-sec{border-top:1px solid rgba(128,128,128,.25);padding:10px 0}.ml-sec h4{margin:0 0 8px;font-size:15px}.ml-row{display:flex;gap:6px;flex-wrap:wrap;align-items:center;margin:6px 0}.ml-in{flex:1;min-width:110px;padding:8px;border-radius:10px;border:1px solid rgba(128,128,128,.4);background:transparent;color:inherit;font:inherit}.ml-btn{padding:8px 12px;border-radius:10px;border:1px solid rgba(128,128,128,.4);background:rgba(128,128,128,.12);color:inherit;cursor:pointer;font:inherit}.ml-out{white-space:pre-wrap;word-break:break-word;background:rgba(128,128,128,.1);border-radius:10px;padding:10px;margin:6px 0;min-height:20px}.ml-item{display:flex;gap:8px;align-items:center;justify-content:space-between;padding:6px 0;border-bottom:1px dashed rgba(128,128,128,.2)}.ml-bar-wrap{display:flex;gap:8px;align-items:flex-end;height:110px;margin:8px 0}.ml-bar-col{flex:1;text-align:center;font-size:11px}.ml-bar{background:linear-gradient(180deg,#7c6cff,#00c2a8);border-radius:6px 6px 0 0;margin:0 auto;width:70%}.ml-table{border-collapse:collapse;width:100%;font-size:13px}.ml-table td,.ml-table th{border:1px solid rgba(128,128,128,.35);padding:5px;text-align:right}.ml-meter{height:8px;background:rgba(128,128,128,.2);border-radius:6px;overflow:hidden}.ml-meter i{display:block;height:100%;background:#7c6cff}';
  document.head.appendChild(style);

  var card = document.createElement('div');
  card.className = 'card'; card.id = 'midoLabCard';
  card.innerHTML =
  '<h3>🧪 مختبر الإنتاجية</h3><p style="opacity:.75;margin:4px 0 8px">أدوات محلية بالكامل — بياناتك تبقى في متصفحك (localStorage) ولا تُرسل لأي خادم.</p>' +
  '<div class="ml-sec"><h4>🔥 متتبع العادات وسلاسل الاستمرار</h4><div class="ml-row"><input class="ml-in" id="mlHabitIn" placeholder="عادة جديدة… مثال: قراءة ١٠ دقائق"><button class="ml-btn" id="mlHabitAdd">إضافة</button></div><div id="mlHabits"></div></div>' +
  '<div class="ml-sec"><h4>😊 سجل المزاج اليومي ورسم الأسبوع</h4><div class="ml-row" id="mlMoodBtns"></div><div class="ml-bar-wrap" id="mlMoodChart"></div><div id="mlMoodNote"></div></div>' +
  '<div class="ml-sec"><h4>💸 متتبع المصاريف حسب الفئة</h4><div class="ml-row"><input class="ml-in" id="mlExpLabel" placeholder="الوصف"><input class="ml-in" id="mlExpAmt" type="number" min="0" step="any" placeholder="المبلغ" style="max-width:110px"><select class="ml-in" id="mlExpCat" style="max-width:130px"><option>طعام</option><option>مواصلات</option><option>تسوق</option><option>فواتير</option><option>ترفيه</option><option>أخرى</option></select><button class="ml-btn" id="mlExpAdd">إضافة</button></div><div id="mlExpTotals"></div><div id="mlExpList"></div></div>' +
  '<div class="ml-sec"><h4>🃏 بطاقات تعليمية (قلب وخلط)</h4><div class="ml-row"><input class="ml-in" id="mlFcQ" placeholder="السؤال / الوجه الأمامي"><input class="ml-in" id="mlFcA" placeholder="الإجابة / الوجه الخلفي"><button class="ml-btn" id="mlFcAdd">إضافة بطاقة</button></div><div class="ml-out" id="mlFcShow" style="text-align:center;font-size:18px;cursor:pointer">لا بطاقات بعد — أضف أول بطاقة</div><div class="ml-row"><button class="ml-btn" id="mlFcFlip">قلب البطاقة</button><button class="ml-btn" id="mlFcNext">التالي ⏭</button><button class="ml-btn" id="mlFcShuffle">خلط 🔀</button><button class="ml-btn" id="mlFcDel">حذف الحالية</button><span id="mlFcCount"></span></div></div>' +
  '<div class="ml-sec"><h4>📝 ملخّص نصي ومحلّل قراءة وكلمات مفتاحية</h4><textarea class="ml-in" id="mlText" rows="5" style="width:100%" placeholder="الصق نصًا طويلًا هنا…"></textarea><div class="ml-row"><button class="ml-btn" id="mlSummarize">تلخيص استخراجي</button><button class="ml-btn" id="mlAnalyze">تحليل القراءة والكلمات</button><button class="ml-btn" id="mlTextCopy">نسخ النتيجة</button></div><div class="ml-out" id="mlTextOut"></div></div>' +
  '<div class="ml-sec"><h4>🧩 منسّق ومدقّق JSON</h4><textarea class="ml-in" id="mlJson" rows="4" style="width:100%;direction:ltr;text-align:left" placeholder='{"a":1}'></textarea><div class="ml-row"><button class="ml-btn" id="mlJsonPretty">تنسيق جميل</button><button class="ml-btn" id="mlJsonMin">تصغير</button><button class="ml-btn" id="mlJsonCopy">نسخ</button><span id="mlJsonMsg"></span></div></div>' +
  '<div class="ml-sec"><h4>📋 مولّد جدول Markdown</h4><textarea class="ml-in" id="mlMd" rows="4" style="width:100%" placeholder="الاسم,العمر&#10;سارة,٢٥&#10;عمر,٣٠"></textarea><div class="ml-row"><button class="ml-btn" id="mlMdGen">إنشاء الجدول</button><button class="ml-btn" id="mlMdCopy">نسخ</button></div><div class="ml-out" id="mlMdOut" style="direction:ltr;text-align:left"></div></div>' +
  '<div class="ml-sec"><h4>🔍 مختبر التعابير النمطية Regex</h4><div class="ml-row"><input class="ml-in" id="mlRePat" placeholder="النمط… مثال: \\d+" style="direction:ltr;text-align:left"><input class="ml-in" id="mlReFlags" placeholder="الأعلام gi" style="max-width:90px;direction:ltr;text-align:left"></div><textarea class="ml-in" id="mlReText" rows="3" style="width:100%" placeholder="النص المراد اختباره…"></textarea><div class="ml-row"><button class="ml-btn" id="mlReRun">اختبار</button></div><div class="ml-out" id="mlReOut"></div></div>' +
  '<div class="ml-sec"><h4>📊 عارض CSV كجدول</h4><textarea class="ml-in" id="mlCsv" rows="4" style="width:100%" placeholder="المدينة,السكان&#10;الجزائر,٣ ملايين"></textarea><div class="ml-row"><button class="ml-btn" id="mlCsvRun">عرض كجدول</button></div><div id="mlCsvOut" style="overflow:auto"></div></div>' +
  '<div class="ml-sec"><h4>💾 مكتبة مقتطفات الكود والنصوص</h4><div class="ml-row"><input class="ml-in" id="mlSnTitle" placeholder="عنوان المقتطف"></div><textarea class="ml-in" id="mlSnCode" rows="3" style="width:100%;direction:ltr;text-align:left" placeholder="الكود أو النص…"></textarea><div class="ml-row"><button class="ml-btn" id="mlSnAdd">حفظ المقتطف</button></div><div id="mlSnList"></div></div>' +
  '<div class="ml-sec"><h4>✨ محسّن البرومبت بقوالب جاهزة</h4><div class="ml-row"><select class="ml-in" id="mlPrTpl"><option value="explain">شرح مبسط بأمثلة</option><option value="plan">خطة خطوة بخطوة</option><option value="compare">مقارنة بجدول</option><option value="rewrite">إعادة صياغة احترافية</option><option value="quiz">أسئلة اختبار مع الإجابات</option></select></div><textarea class="ml-in" id="mlPrIn" rows="3" style="width:100%" placeholder="الموضوع أو النص الأساسي…"></textarea><div class="ml-row"><button class="ml-btn" id="mlPrGen">إنشاء البرومبت</button><button class="ml-btn" id="mlPrCopy">نسخ</button><button class="ml-btn" id="mlPrInsert">إدراج في مربع الرسالة</button></div><div class="ml-out" id="mlPrOut"></div></div>' +
  '<div class="ml-sec"><h4>🖼️ معاينة فلاتر الصور وتنزيلها</h4><div class="ml-row"><input type="file" id="mlImgFile" accept="image/*"></div><img id="mlImg" alt="معاينة الصورة" style="max-width:100%;border-radius:12px;display:none">' +
  '<div class="ml-row"><label>السطوع <input type="range" id="mlBr" min="50" max="150" value="100"></label><label>التباين <input type="range" id="mlCt" min="50" max="150" value="100"></label><label>التشبع <input type="range" id="mlSa" min="0" max="200" value="100"></label><label>أبيض وأسود <input type="range" id="mlGr" min="0" max="100" value="0"></label></div>' +
  '<div class="ml-row"><button class="ml-btn" id="mlImgReset">إعادة الفلاتر</button><button class="ml-btn" id="mlImgDl">تنزيل الصورة المعدّلة</button><span id="mlImgMsg"></span></div></div>' +
  '<div class="ml-sec"><h4>🎧 أصوات تركيز مولّدة محليًا (WebAudio)</h4><div class="ml-row"><button class="ml-btn" id="mlSndBrown">ضجيج بني 🌊</button><button class="ml-btn" id="mlSndRain">مطر 🌧️</button><button class="ml-btn" id="mlSndStop">إيقاف ⏹</button><label>الصوت <input type="range" id="mlSndVol" min="0" max="100" value="40"></label><span id="mlSndMsg"></span></div></div>' +
  '<div class="ml-sec"><h4>⌨️ اختصارات لوحة المفاتيح</h4><div class="ml-row"><button class="ml-btn" id="mlKeysBtn">عرض / إخفاء الاختصارات</button></div><div class="ml-out" id="mlKeys" style="display:none">Alt + L — الانتقال إلى مختبر الإنتاجية\nAlt + K — عرض / إخفاء هذه القائمة\nAlt + S — تشغيل / إيقاف الضجيج البني\nEsc — إغلاق النوافذ المنبثقة في الموقع</div></div>' +
  '<div class="ml-sec"><h4>🗄️ نسخ احتياطي واستعادة بيانات MIDO المحلية</h4><div class="ml-row"><button class="ml-btn" id="mlBackup">تصدير نسخة JSON</button><label class="ml-btn">استيراد نسخة<input type="file" id="mlRestore" accept="application/json,.json" style="display:none"></label><span id="mlBackupMsg"></span></div><p style="opacity:.7">يشمل كل مفاتيح localStorage التي تبدأ بـ mido. الاستيراد يستبدل القيم الحالية للمفاتيح الموجودة في الملف.</p></div>' +
  '<div class="ml-sec"><h4>📦 مقياس استخدام التخزين المحلي</h4><div class="ml-row"><button class="ml-btn" id="mlStoreBtn">تحديث القياس</button><span id="mlStoreTotal"></span></div><div id="mlStoreList"></div></div>';
  sheet.appendChild(card);

  /* Habits */
  var habits = load('mido-lab-habits', []);
  function streak(days) { var set = {}; days.forEach(function(d){set[d]=1;}); var d = new Date(); if (!set[dstr(d)]) d.setDate(d.getDate()-1); var n=0; while (set[dstr(d)]) { n++; d.setDate(d.getDate()-1); } return n; }
  function renderHabits() {
    $('mlHabits').innerHTML = habits.length ? habits.map(function(h,i){
      var done = h.days.indexOf(today()) > -1;
      return '<div class="ml-item"><label style="flex:1;cursor:pointer"><input type="checkbox" data-habit="'+i+'" '+(done?'checked':'')+'> '+esc(h.name)+'</label><span>🔥 '+streak(h.days)+' يوم</span><button class="ml-btn" data-hdel="'+i+'">حذف</button></div>';
    }).join('') : '<p style="opacity:.7">لا عادات بعد.</p>';
    Array.prototype.forEach.call($('mlHabits').querySelectorAll('[data-habit]'), function(cb){ cb.onchange = function(){ var h=habits[+cb.dataset.habit]; var t=today(); if(cb.checked){ if(h.days.indexOf(t)<0)h.days.push(t);} else h.days=h.days.filter(function(d){return d!==t;}); save('mido-lab-habits',habits); renderHabits(); }; });
    Array.prototype.forEach.call($('mlHabits').querySelectorAll('[data-hdel]'), function(b){ b.onclick=function(){ habits.splice(+b.dataset.hdel,1); save('mido-lab-habits',habits); renderHabits(); }; });
  }
  $('mlHabitAdd').onclick = function(){ var v=$('mlHabitIn').value.trim(); if(!v)return; habits.push({name:v,days:[]}); $('mlHabitIn').value=''; save('mido-lab-habits',habits); renderHabits(); };
  renderHabits();

  /* Mood */
  var mood = load('mido-lab-mood', {});
  var faces = ['😞','🙁','😐','🙂','🤩'];
  $('mlMoodBtns').innerHTML = faces.map(function(f,i){ return '<button class="ml-btn" data-mood="'+(i+1)+'" style="font-size:22px">'+f+'</button>'; }).join('') + '<span>كيف مزاجك اليوم؟</span>';
  function renderMood() {
    var html=''; for (var k=6;k>=0;k--){ var d=new Date(); d.setDate(d.getDate()-k); var v=mood[dstr(d)]||0; var label; try{ label=d.toLocaleDateString('ar',{weekday:'narrow'}); }catch(e){ label=dstr(d).slice(8); } html += '<div class="ml-bar-col"><div>'+(v?faces[v-1]:'·')+'</div><div class="ml-bar" style="height:'+(v?v*16:4)+'px"></div><div>'+esc(label)+'</div></div>'; }
    $('mlMoodChart').innerHTML = html;
    $('mlMoodNote').textContent = mood[today()] ? 'مزاج اليوم مسجل: ' + faces[mood[today()]-1] : 'لم تسجل مزاج اليوم بعد.';
  }
  Array.prototype.forEach.call($('mlMoodBtns').querySelectorAll('[data-mood]'), function(b){ b.onclick=function(){ mood[today()]=+b.dataset.mood; save('mido-lab-mood',mood); renderMood(); }; });
  renderMood();

  /* Expenses */
  var exps = load('mido-lab-expenses', []);
  function renderExps() {
    var tot={}, sum=0; exps.forEach(function(e){ tot[e.cat]=(tot[e.cat]||0)+e.amt; sum+=e.amt; });
    $('mlExpTotals').innerHTML = '<div class="ml-out">المجموع الكلي: <b>'+sum.toLocaleString('ar')+'</b>' + Object.keys(tot).map(function(c){ return '\n'+esc(c)+': '+tot[c].toLocaleString('ar'); }).join('') + '</div>';
    $('mlExpList').innerHTML = exps.slice(-8).reverse().map(function(e){ var i=exps.indexOf(e); return '<div class="ml-item"><span style="flex:1">'+esc(e.label)+' <small style="opacity:.7">('+esc(e.cat)+' · '+esc(e.date)+')</small></span><b>'+e.amt.toLocaleString('ar')+'</b><button class="ml-btn" data-edel="'+i+'">حذف</button></div>'; }).join('');
    Array.prototype.forEach.call($('mlExpList').querySelectorAll('[data-edel]'), function(b){ b.onclick=function(){ exps.splice(+b.dataset.edel,1); save('mido-lab-expenses',exps); renderExps(); }; });
  }
  $('mlExpAdd').onclick = function(){ var amt=parseFloat($('mlExpAmt').value); var label=$('mlExpLabel').value.trim(); if(!label||!(amt>0))return; exps.push({label:label,amt:amt,cat:$('mlExpCat').value,date:today()}); $('mlExpLabel').value=''; $('mlExpAmt').value=''; save('mido-lab-expenses',exps); renderExps(); };
  renderExps();

  /* Flashcards */
  var cards = load('mido-lab-cards', []), fcI = 0, fcFlip = false;
  function renderFc() {
    if (!cards.length) { $('mlFcShow').textContent='لا بطاقات بعد — أضف أول بطاقة'; $('mlFcCount').textContent=''; return; }
    fcI = ((fcI % cards.length) + cards.length) % cards.length;
    $('mlFcShow').textContent = fcFlip ? cards[fcI].a : cards[fcI].q;
    $('mlFcCount').textContent = (fcI+1) + ' / ' + cards.length + (fcFlip ? ' (الإجابة)' : ' (السؤال)');
  }
  $('mlFcAdd').onclick=function(){ var q=$('mlFcQ').value.trim(), a=$('mlFcA').value.trim(); if(!q||!a)return; cards.push({q:q,a:a}); $('mlFcQ').value=''; $('mlFcA').value=''; save('mido-lab-cards',cards); fcI=cards.length-1; fcFlip=false; renderFc(); };
  $('mlFcFlip').onclick=function(){ fcFlip=!fcFlip; renderFc(); };
  $('mlFcShow').onclick=function(){ fcFlip=!fcFlip; renderFc(); };
  $('mlFcNext').onclick=function(){ fcI++; fcFlip=false; renderFc(); };
  $('mlFcShuffle').onclick=function(){ for(var i=cards.length-1;i>0;i--){ var j=Math.floor(Math.random()*(i+1)); var t=cards[i]; cards[i]=cards[j]; cards[j]=t; } save('mido-lab-cards',cards); fcI=0; fcFlip=false; renderFc(); };
  $('mlFcDel').onclick=function(){ if(!cards.length)return; cards.splice(fcI,1); save('mido-lab-cards',cards); fcFlip=false; renderFc(); };
  renderFc();

  /* Text tools */
  var stop = {'في':1,'من':1,'إلى':1,'على':1,'أن':1,'إن':1,'ما':1,'لا':1,'هو':1,'هي':1,'كان':1,'مع':1,'هذا':1,'هذه':1,'التي':1,'الذي':1,'عن':1,'بعد':1,'قبل':1,'عند':1,'لدى':1,'بين':1,'غير':1,'أي':1,'كل':1,'the':1,'and':1,'for':1,'with':1,'that':1,'this':1,'from':1,'are':1,'was':1,'were':1,'have':1,'has':1,'not':1,'but':1,'you':1,'your':1};
  function wordsOf(t){ return (t.toLowerCase().match(/[\p{L}\p{N}]{2,}/gu) || []); }
  $('mlSummarize').onclick=function(){
    var t=$('mlText').value.trim(); if(!t){$('mlTextOut').textContent='أدخل نصًا أولًا.';return;}
    var sents=(t.match(/[^.!؟\n]+[.!؟]?/g)||[]).map(function(s){return s.trim();}).filter(function(s){return s.length>15;});
    if(sents.length<=3){$('mlTextOut').textContent=t;return;}
    var freq={}; wordsOf(t).forEach(function(w){ if(!stop[w]) freq[w]=(freq[w]||0)+1; });
    var scored=sents.map(function(s,i){ var sc=0; wordsOf(s).forEach(function(w){ sc+=freq[w]||0; }); return {s:s,i:i,sc:sc/Math.max(1,wordsOf(s).length)}; });
    var top=scored.slice().sort(function(a,b){return b.sc-a.sc;}).slice(0,3).sort(function(a,b){return a.i-b.i;});
    $('mlTextOut').textContent='الملخص (أهم ٣ جمل):\n'+top.map(function(x){return '• '+x.s;}).join('\n');
  };
  $('mlAnalyze').onclick=function(){
    var t=$('mlText').value.trim(); if(!t){$('mlTextOut').textContent='أدخل نصًا أولًا.';return;}
    var w=wordsOf(t); var sents=(t.match(/[^.!؟\n]+[.!؟]?/g)||[]).filter(function(s){return s.trim().length>2;});
    var freq={}; w.forEach(function(x){ if(x.length>2&&!stop[x]) freq[x]=(freq[x]||0)+1; });
    var kw=Object.keys(freq).sort(function(a,b){return freq[b]-freq[a];}).slice(0,10);
    $('mlTextOut').textContent='الكلمات: '+w.length+' · الجمل: '+sents.length+' · متوسط طول الجملة: '+(sents.length?(w.length/sents.length).toFixed(1):0)+' كلمة\nزمن القراءة التقريبي: '+Math.max(1,Math.round(w.length/180))+' دقيقة\nالكلمات المفتاحية: '+kw.map(function(k){return k+' ('+freq[k]+')';}).join('، ');
  };
  $('mlTextCopy').onclick=function(){ copy($('mlTextOut').textContent, $('mlTextOut')); };

  /* JSON */
  function jsonDo(min){ try{ var v=JSON.parse($('mlJson').value); $('mlJson').value=min?JSON.stringify(v):JSON.stringify(v,null,2); $('mlJsonMsg').textContent='JSON صالح ✓'; }catch(e){ $('mlJsonMsg').textContent='خطأ: '+e.message; } }
  $('mlJsonPretty').onclick=function(){jsonDo(false);};
  $('mlJsonMin').onclick=function(){jsonDo(true);};
  $('mlJsonCopy').onclick=function(){ copy($('mlJson').value, $('mlJsonMsg')); };

  /* Markdown table */
  $('mlMdGen').onclick=function(){
    var rows=$('mlMd').value.trim().split(/\n/).filter(function(r){return r.trim();}).map(function(r){return r.split(',').map(function(c){return c.trim();});});
    if(!rows.length){$('mlMdOut').textContent='أدخل صفوفًا مفصولة بفواصل.';return;}
    var cols=Math.max.apply(null, rows.map(function(r){return r.length;}));
    var line=function(r){ while(r.length<cols)r.push(''); return '| '+r.join(' | ')+' |'; };
    var out=[line(rows[0].slice()), '|'+Array(cols).fill(' --- ').join('|')+'|'].concat(rows.slice(1).map(function(r){return line(r.slice());}));
    $('mlMdOut').textContent=out.join('\n');
  };
  $('mlMdCopy').onclick=function(){ copy($('mlMdOut').textContent, $('mlMdOut')); };

  /* Regex */
  $('mlReRun').onclick=function(){
    try{ var flags=$('mlReFlags').value.trim(); if(flags.indexOf('g')<0)flags+='g'; var re=new RegExp($('mlRePat').value, flags); var ms=[...$('mlReText').value.matchAll(re)]; $('mlReOut').textContent='عدد التطابقات: '+ms.length+(ms.length?'\n'+ms.slice(0,30).map(function(m){return '• '+m[0];}).join('\n'):''); }
    catch(e){ $('mlReOut').textContent='خطأ في النمط: '+e.message; }
  };

  /* CSV */
  $('mlCsvRun').onclick=function(){
    var rows=$('mlCsv').value.trim().split(/\n/).filter(function(r){return r.trim();}).map(function(r){return r.split(',');});
    if(!rows.length){$('mlCsvOut').innerHTML='';return;}
    $('mlCsvOut').innerHTML='<table class="ml-table">'+rows.map(function(r,i){ return '<tr>'+r.map(function(c){ return (i===0?'<th>':'<td>')+esc(c.trim())+(i===0?'</th>':'</td>'); }).join('')+'</tr>'; }).join('')+'</table>';
  };

  /* Snippets */
  var snips = load('mido-lab-snippets', []);
  function renderSnips(){
    $('mlSnList').innerHTML = snips.length ? snips.map(function(s,i){ return '<div class="ml-item"><span style="flex:1">'+esc(s.title)+'</span><button class="ml-btn" data-scopy="'+i+'">نسخ</button><button class="ml-btn" data-sdel="'+i+'">حذف</button></div>'; }).join('') : '<p style="opacity:.7">لا مقتطفات محفوظة.</p>';
    Array.prototype.forEach.call($('mlSnList').querySelectorAll('[data-scopy]'), function(b){ b.onclick=function(){ copy(snips[+b.dataset.scopy].code, b); }; });
    Array.prototype.forEach.call($('mlSnList').querySelectorAll('[data-sdel]'), function(b){ b.onclick=function(){ snips.splice(+b.dataset.sdel,1); save('mido-lab-snippets',snips); renderSnips(); }; });
  }
  $('mlSnAdd').onclick=function(){ var t=$('mlSnTitle').value.trim(), c=$('mlSnCode').value; if(!t||!c.trim())return; snips.push({title:t,code:c}); $('mlSnTitle').value=''; $('mlSnCode').value=''; save('mido-lab-snippets',snips); renderSnips(); };
  renderSnips();

  /* Prompt enhancer */
  var tpl = {
    explain:'اشرح لي الموضوع التالي بلغة بسيطة وواضحة، مع مثال عملي من الحياة اليومية، ثم لخّص أهم ٣ نقاط في النهاية:\n',
    plan:'ضع لي خطة عملية خطوة بخطوة لتحقيق الهدف التالي، مع تقدير الوقت لكل خطوة ونصيحة لتجنب الأخطاء الشائعة:\n',
    compare:'قارن بين الخيارات التالية في جدول يشمل المزايا والعيوب والتكلفة والأنسب لمن، ثم أعطني توصية نهائية مبررة:\n',
    rewrite:'أعد صياغة النص التالي بأسلوب احترافي واضح مع الحفاظ على المعنى، واقترح عنوانًا مناسبًا:\n',
    quiz:'أنشئ ٥ أسئلة اختبار من متعدد حول الموضوع التالي، وضع الإجابات الصحيحة في النهاية منفصلة عن الأسئلة:\n'
  };
  $('mlPrGen').onclick=function(){ var v=$('mlPrIn').value.trim(); $('mlPrOut').textContent = v ? tpl[$('mlPrTpl').value] + v : 'أدخل الموضوع أولًا.'; };
  $('mlPrCopy').onclick=function(){ copy($('mlPrOut').textContent, $('mlPrOut')); };
  $('mlPrInsert').onclick=function(){ var boxes=document.querySelectorAll('textarea'); var target=null; for(var i=0;i<boxes.length;i++){ if((boxes[i].placeholder||'').indexOf('رسالتك')>-1){ target=boxes[i]; break; } } if(target && $('mlPrOut').textContent){ target.value=$('mlPrOut').textContent; target.dispatchEvent(new Event('input',{bubbles:true})); $('mlPrOut').textContent += '\n\n✓ أُدرج في مربع الرسالة (لم يُرسل).'; } };

  /* Image filters */
  function filterStr(){ return 'brightness('+$('mlBr').value+'%) contrast('+$('mlCt').value+'%) saturate('+$('mlSa').value+'%) grayscale('+$('mlGr').value+'%)'; }
  function applyFilter(){ $('mlImg').style.filter=filterStr(); }
  ['mlBr','mlCt','mlSa','mlGr'].forEach(function(id){ $(id).oninput=applyFilter; });
  $('mlImgFile').onchange=function(){ var f=$('mlImgFile').files[0]; if(!f)return; $('mlImg').src=URL.createObjectURL(f); $('mlImg').style.display='block'; applyFilter(); $('mlImgMsg').textContent=f.name; };
  $('mlImgReset').onclick=function(){ $('mlBr').value=100; $('mlCt').value=100; $('mlSa').value=100; $('mlGr').value=0; applyFilter(); };
  $('mlImgDl').onclick=function(){ var img=$('mlImg'); if(!img.naturalWidth){$('mlImgMsg').textContent='اختر صورة أولًا.';return;} var c=document.createElement('canvas'); c.width=img.naturalWidth; c.height=img.naturalHeight; var x=c.getContext('2d'); x.filter=filterStr(); x.drawImage(img,0,0); c.toBlob(function(b){ if(b) dl('mido-image.png', b); },'image/png'); };

  /* Focus sounds */
  var AC=null, sndSrc=null, sndGain=null;
  function stopSnd(){ if(sndSrc){ try{sndSrc.stop();}catch(e){} sndSrc=null; } $('mlSndMsg').textContent=''; }
  function startSnd(type){
    stopSnd();
    try{
      AC = AC || new (window.AudioContext||window.webkitAudioContext)();
      if (AC.state==='suspended') AC.resume();
      var len=AC.sampleRate*2, buf=AC.createBuffer(1,len,AC.sampleRate), d=buf.getChannelData(0), last=0;
      for(var i=0;i<len;i++){ var w=Math.random()*2-1; if(type==='brown'){ last=(last+0.02*w)/1.02; d[i]=last*3.5; } else d[i]=w*0.6; }
      sndSrc=AC.createBufferSource(); sndSrc.buffer=buf; sndSrc.loop=true;
      sndGain=AC.createGain(); sndGain.gain.value=$('mlSndVol').value/200;
      if(type==='rain'){ var f=AC.createBiquadFilter(); f.type='lowpass'; f.frequency.value=900; sndSrc.connect(f); f.connect(sndGain); } else sndSrc.connect(sndGain);
      sndGain.connect(AC.destination); sndSrc.start();
      $('mlSndMsg').textContent = type==='rain' ? '🌧️ يعمل صوت المطر' : '🌊 يعمل الضجيج البني';
    }catch(e){ $('mlSndMsg').textContent='المتصفح لا يدعم WebAudio هنا.'; }
  }
  $('mlSndBrown').onclick=function(){startSnd('brown');};
  $('mlSndRain').onclick=function(){startSnd('rain');};
  $('mlSndStop').onclick=stopSnd;
  $('mlSndVol').oninput=function(){ if(sndGain) sndGain.gain.value=$('mlSndVol').value/200; };

  /* Shortcuts */
  $('mlKeysBtn').onclick=function(){ var k=$('mlKeys'); k.style.display=k.style.display==='none'?'block':'none'; };
  document.addEventListener('keydown', function(e){
    if(!e.altKey) return;
    var key=(e.key||'').toLowerCase();
    if(key==='l'){ card.scrollIntoView({behavior:'smooth',block:'start'}); }
    else if(key==='k'){ $('mlKeys').style.display='block'; card.scrollIntoView({behavior:'smooth'}); }
    else if(key==='s'){ if(sndSrc) stopSnd(); else startSnd('brown'); }
  });

  /* Backup / restore */
  function midoKeys(){ return Object.keys(localStorage).filter(function(k){ return /^mido/i.test(k); }); }
  $('mlBackup').onclick=function(){ var out={}; midoKeys().forEach(function(k){ out[k]=localStorage.getItem(k); }); dl('mido-backup-'+today()+'.json', new Blob([JSON.stringify(out,null,2)],{type:'application/json'})); $('mlBackupMsg').textContent='تم تصدير '+Object.keys(out).length+' مفتاحًا ✓'; };
  $('mlRestore').onchange=function(){ var f=$('mlRestore').files[0]; if(!f)return; f.text().then(function(t){ try{ var data=JSON.parse(t); var n=0; Object.keys(data).forEach(function(k){ if(/^mido/i.test(k) && typeof data[k]==='string'){ localStorage.setItem(k,data[k]); n++; } }); $('mlBackupMsg').textContent='تمت استعادة '+n+' مفتاحًا — أعد تحميل الصفحة لتطبيقها ✓'; }catch(e){ $('mlBackupMsg').textContent='ملف غير صالح.'; } }); };

  /* Storage meter */
  function renderStore(){
    var rows=midoKeys().map(function(k){ return {k:k, bytes:(k.length+(localStorage.getItem(k)||'').length)*2}; }).sort(function(a,b){return b.bytes-a.bytes;});
    var total=rows.reduce(function(s,r){return s+r.bytes;},0); var max=rows.length?rows[0].bytes:1;
    $('mlStoreTotal').textContent='المجموع: '+(total/1024).toFixed(1)+' KB في '+rows.length+' مفتاحًا';
    $('mlStoreList').innerHTML=rows.slice(0,20).map(function(r){ return '<div style="margin:6px 0"><div class="ml-item" style="border:none;padding:2px 0"><span style="direction:ltr">'+esc(r.k)+'</span><span>'+(r.bytes/1024).toFixed(1)+' KB</span></div><div class="ml-meter"><i style="width:'+Math.max(2,Math.round(r.bytes/max*100))+'%"></i></div></div>'; }).join('') || '<p style="opacity:.7">لا مفاتيح mido بعد.</p>';
  }
  $('mlStoreBtn').onclick=renderStore;
  renderStore();
}
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
