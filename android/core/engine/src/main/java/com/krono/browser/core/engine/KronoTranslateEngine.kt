package com.krono.browser.core.engine

import java.net.URLEncoder

/**
 * Modular, provider-agnostic contract for Krono Page Translation.
 * Designed so Krono can later swap in a dedicated Nelsius Translation backend
 * (`NelsiusTranslateProvider`) without touching browser UI code.
 */
interface KronoTranslateProvider {
    val id: String
    val displayName: String
    fun buildTranslatePageUrl(originalUrl: String, targetLang: String = "fr"): String
    fun buildInlineTranslateScript(targetLang: String = "fr"): String
}

/**
 * Default zero-config provider using batched client-side translation (`tl=fr`)
 * with automatic in-place DOM restoration when the user toggles back to original.
 */
object DefaultKronoTranslateProvider : KronoTranslateProvider {
    override val id: String = "krono-gtx-inline"
    override val displayName: String = "Krono Traduction (Auto → FR)"

    override fun buildTranslatePageUrl(originalUrl: String, targetLang: String): String {
        val enc = URLEncoder.encode(originalUrl, "UTF-8")
        return "https://translate.google.com/translate?sl=auto&tl=$targetLang&u=$enc"
    }

    override fun buildInlineTranslateScript(targetLang: String): String {
        val safeLang = targetLang.replace(Regex("[^a-zA-Z-]"), "").ifBlank { "fr" }
        return """
            (function(){
              if(window.__kronoTranslateRestore){
                window.__kronoTranslateRestore();
                window.__kronoTranslateRestore=null;
                return;
              }
              var nodes=[];
              var originals=[];
              var walker=document.createTreeWalker(document.body||document.documentElement,NodeFilter.SHOW_TEXT,null,false);
              var n;
              while((n=walker.nextNode())){
                var p=n.parentElement;
                if(!p) continue;
                var tag=(p.tagName||'').toUpperCase();
                if(tag==='SCRIPT'||tag==='STYLE'||tag==='NOSCRIPT'||tag==='CODE'||tag==='PRE'||tag==='TEXTAREA') continue;
                var t=(n.nodeValue||'').trim();
                if(t.length<2||t.length>600) continue;
                nodes.push(n);
                originals.push(n.nodeValue);
                if(nodes.length>=220) break;
              }
              if(nodes.length===0) return;
              window.__kronoTranslateRestore=function(){
                for(var i=0;i<nodes.length;i++){nodes[i].nodeValue=originals[i];}
                var b=document.getElementById('__krono_tr_badge');if(b)b.remove();
              };
              var badge=document.createElement('div');
              badge.id='__krono_tr_badge';
              badge.style.cssText='position:fixed;top:10px;right:10px;z-index:2147483647;background:rgba(15,23,42,0.92);color:#38BDF8;font:600 12px sans-serif;padding:7px 12px;border-radius:999px;border:1px solid rgba(56,189,248,0.45);box-shadow:0 6px 20px rgba(0,0,0,0.35);';
              badge.textContent='Traduction en français…';
              badge.onclick=function(){if(window.__kronoTranslateRestore){window.__kronoTranslateRestore();window.__kronoTranslateRestore=null;}};
              document.body.appendChild(badge);
              var batchSize=18;
              var done=0;
              function runBatch(start){
                if(start>=nodes.length){
                  badge.textContent='FR ✓ • Touche pour original';
                  badge.style.color='#34D399';
                  return;
                }
                var end=Math.min(start+batchSize,nodes.length);
                var slice=originals.slice(start,end);
                var joined=slice.map(function(s){return s.replace(/\n/g,' ');}).join('\n|||\n');
                fetch('https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$safeLang&dt=t&q='+encodeURIComponent(joined))
                  .then(function(r){return r.json();})
                  .then(function(data){
                    var out='';
                    if(data&&data[0]){for(var k=0;k<data[0].length;k++){out+=data[0][k][0]||'';}}
                    var parts=out.split(/\s*\|\|\|\s*/);
                    for(var j=0;j<slice.length;j++){
                      if(parts[j]) nodes[start+j].nodeValue=parts[j];
                    }
                    done=end;
                    badge.textContent='Traduction '+Math.round(done*100/nodes.length)+'%…';
                    setTimeout(function(){runBatch(end);},120);
                  })
                  .catch(function(){
                    badge.textContent='Traduction indisponible';
                    badge.style.color='#F87171';
                  });
              }
              runBatch(0);
            })();
        """.trimIndent()
    }
}

/**
 * Global pluggable registry for Krono Translation.
 * Future Nelsius Translation infrastructure can replace `activeProvider` at startup or via extension.
 */
object KronoTranslateEngine {
    @Volatile
    var activeProvider: KronoTranslateProvider = DefaultKronoTranslateProvider

    fun translateScript(targetLang: String = "fr"): String =
        activeProvider.buildInlineTranslateScript(targetLang)

    fun fallbackUrl(originalUrl: String, targetLang: String = "fr"): String =
        activeProvider.buildTranslatePageUrl(originalUrl, targetLang)
}
