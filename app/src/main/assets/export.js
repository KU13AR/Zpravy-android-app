/*
 * Připraví stránku pro export do PDF. Otevřenou stránku nemění, pracuje s její kopií.
 * Vrací { url, page: uklizená celá stránka, article: { title, byline, date, site, lead, content } | null, isArticle }.
 * Funkce Readability (readability.js) je vložená před tímto souborem.
 */
function mzExport() {
  var NOISE = /^(ad|ads|adv|advert|adverts|advertisement|advertising|adslot|adbox|adsbygoogle|reklama|reklamni|reklamy|inzerce|sklik|gpt|sas|banner|sponsored|taboola|outbrain|strossle|share|sharing|social|socials|newsletter|cookie|cookies|consent|cmp|didomi)$/;
  var LABEL = /^[\s–—:-]*(reklama|inzerce|advertisement|advertising|anzeige|publicité|publicidad)[\s–—:-]*$/i;
  var DROP = /^(SCRIPT|NOSCRIPT|IFRAME|EMBED|OBJECT|AUDIO|TEMPLATE|DIALOG|BASE)$/;
  var KEEP = /^(HTML|HEAD|BODY|MAIN|ARTICLE)$/;
  var CONTENT = /^(SVG|INPUT|BUTTON|SELECT|TEXTAREA|MATH)$/;

  function noisy(el) {
    var names = (el.id || '') + ' ' + (el.getAttribute('class') || '');
    return names.split(/\s+/).some(function (name) {
      var words = name.replace(/([a-z])([A-Z])/g, '$1-$2').toLowerCase().split(/[^a-z]+/);
      return !words.some(function (w) { return /^(no|has|without|with)$/.test(w); }) &&
        words.some(function (w) { return NOISE.test(w); });
    });
  }

  /** Ze srcset vybere obrázek dost velký pro tisk, ale ne zbytečně obrovský. */
  function fromSrcset(value) {
    var best = null;
    (value || '').trim().split(/,\s+/).forEach(function (part) {
      var bits = part.trim().split(/\s+/), size = parseFloat(bits[1]) || 1;
      if (/x$/.test(bits[1] || 'x')) size *= 600;
      if (!bits[0]) return;
      if (!best || (best.size < 1000 ? size > best.size : size >= 1000 && size < best.size)) best = { url: bits[0], size: size };
    });
    return best && best.url;
  }

  /** Skutečná adresa obrázku, i když ho stránka zatím nenačetla (načítá až při posouvání). */
  function imageUrl(img) {
    if (img.naturalWidth > 1 && img.currentSrc && img.currentSrc.indexOf('data:') !== 0) return img.currentSrc;
    var nodes = [img].concat(img.parentNode && img.parentNode.tagName === 'PICTURE' ?
      Array.prototype.slice.call(img.parentNode.querySelectorAll('source')) : []);
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      var url = fromSrcset(n.getAttribute('data-srcset') || n.getAttribute('data-lazy-srcset')) ||
        n.getAttribute('data-src') || n.getAttribute('data-original') || n.getAttribute('data-lazy-src') ||
        fromSrcset(n.getAttribute('srcset'));
      if (url && url.indexOf('data:') !== 0) return new URL(url, document.baseURI).href;
    }
    var src = img.getAttribute('src') || '';
    return src && src.indexOf('data:') !== 0 ? new URL(src, document.baseURI).href : null;
  }

  /** Údaje o článku (autor, datum), čte je Readability. */
  function isData(el) { return el.tagName === 'SCRIPT' && el.type === 'application/ld+json'; }

  function meta(name) {
    var el = document.querySelector('meta[property="' + name + '"],meta[name="' + name + '"]');
    return el ? (el.getAttribute('content') || '').trim() : '';
  }

  var live = Array.prototype.slice.call(document.querySelectorAll('*'));
  var copy = document.cloneNode(true);
  var copied = Array.prototype.slice.call(copy.querySelectorAll('*'));

  // 1. Co ze stránky odejde, podle toho, jak je opravdu vykreslená (kopie žádné rozvržení nemá)
  var gone = new Set(), full = new Set();
  for (var i = live.length - 1; i >= 0; i--) { // od konce = děti dřív než rodiče
    var el = live[i], tag = el.tagName.toUpperCase();
    if (el.closest('head')) {
      if ((tag === 'SCRIPT' && !isData(el)) || tag === 'NOSCRIPT' || tag === 'BASE' || (tag === 'META' && el.httpEquiv) ||
        (tag === 'LINK' && !/stylesheet/i.test(el.rel))) gone.add(i);
      continue;
    }
    if (el.ownerSVGElement) continue;
    var style = getComputedStyle(el), text = '';
    if (isData(el)) continue;
    if (DROP.test(tag) || tag === 'CANVAS') { gone.add(i); continue; }
    if (!KEEP.test(tag)) {
      var important = el.querySelector('h1,article,main');
      text = (el.textContent || '').trim();
      if (style.position === 'fixed' && !important) { gone.add(i); continue; }
      if (text.length < 40 && LABEL.test(text) && !el.querySelector('img')) { gone.add(i); continue; }
      if (!important && text.length < 300 && noisy(el)) { gone.add(i); continue; }
    }
    if (style.display === 'none') continue;
    var own = CONTENT.test(tag) || (tag === 'IMG' && imageUrl(el)) || (tag === 'VIDEO' && el.poster) ||
      /url\(/.test(style.backgroundImage);
    if (!own) for (var c = el.firstChild; c; c = c.nextSibling) {
      if (c.nodeType === 3 ? c.nodeValue.trim() : full.has(c)) { own = true; break; }
    }
    if (own) { full.add(el); continue; }
    // Prázdný rámeček, typicky místo po zablokované reklamě
    var box = el.getBoundingClientRect();
    if (!KEEP.test(tag) && box.height >= 40 && box.width >= 100) gone.add(i);
  }

  // 2. Úpravy kopie
  var css = '';
  live.forEach(function (el, i) {
    var to = copied[i], tag = el.tagName.toUpperCase();
    if (gone.has(i)) return;
    if (tag === 'IMG') {
      var url = imageUrl(el);
      if (!url) return;
      to.setAttribute('src', url);
      ['srcset', 'sizes', 'loading', 'data-src', 'data-srcset'].forEach(function (a) { to.removeAttribute(a); });
      if (el.naturalWidth > 1 && el.naturalWidth < 100) to.setAttribute('data-mz-small', '');
      if (to.parentNode && to.parentNode.tagName === 'PICTURE') {
        to.parentNode.querySelectorAll('source').forEach(function (s) { s.remove(); });
      }
    } else if (tag === 'VIDEO') {
      var poster = copy.createElement('img');
      if (el.poster) poster.setAttribute('src', el.poster);
      to.replaceWith(poster);
    } else if (tag === 'STYLE' && el.sheet && !el.textContent.trim()) {
      // Styly vložené skriptem nejsou v HTML vidět
      try { to.textContent = Array.from(el.sheet.cssRules, function (r) { return r.cssText; }).join('\n'); } catch (e) { }
    } else if (!el.closest('head') && !el.ownerSVGElement && getComputedStyle(el).position === 'sticky') {
      to.style.setProperty('position', 'static', 'important');
    }
  });
  gone.forEach(function (i) { copied[i].remove(); });
  (document.adoptedStyleSheets || []).forEach(function (s) {
    try { css += Array.from(s.cssRules, function (r) { return r.cssText; }).join('\n'); } catch (e) { }
  });
  // Okno s cookies stránku zamyká proti posouvání, přímý zápis má přednost před pravidly webu
  [copy.documentElement, copy.body].forEach(function (e) {
    var unlock = { overflow: e === copy.body ? 'visible' : 'auto', height: 'auto', 'max-height': 'none', position: 'static', filter: 'none', 'touch-action': 'auto' };
    for (var name in unlock) e.style.setProperty(name, unlock[name], 'important');
    // Tmavá verze webu se netiskne
    (e.getAttribute('class') || '').split(/\s+/).forEach(function (c) {
      if (/^(is-|theme-|mode-)?dark(-mode|-theme)?$/i.test(c)) e.classList.remove(c);
    });
    ['data-theme', 'data-mode', 'data-color-scheme', 'data-color-mode', 'data-bs-theme'].forEach(function (a) {
      if (/dark/i.test(e.getAttribute(a) || '')) e.setAttribute(a, 'light');
    });
    e.style.setProperty('color-scheme', 'light', 'important');
  });
  var extra = copy.createElement('style');
  extra.textContent = css +
    '*{animation:none!important;transition:none!important}' +
    'img{max-width:100%!important;opacity:1!important}' +
    '@media print{img,figure,tr{break-inside:avoid}h1,h2,h3,h4{break-after:avoid}}';
  (copy.head || copy.documentElement).appendChild(extra);
  var page = '<!DOCTYPE html>' + copy.documentElement.outerHTML;

  // 3. Samotný článek
  var article = null, isArticle = false;
  try {
    copy.querySelectorAll('[data-mz-small]').forEach(function (e) { e.remove(); });
    var found = new Readability(copy).parse();
    var plain = found ? (found.textContent || '').replace(/\s+/g, ' ').trim() : '';
    if (plain.length >= 400) {
      var box2 = document.implementation.createHTMLDocument('');
      box2.body.innerHTML = found.content;
      box2.querySelectorAll('svg,button,input,select,textarea,form,video,audio,iframe,object,embed,link,style,script')
        .forEach(function (e) { e.remove(); });
      var seen = {};
      box2.querySelectorAll('img').forEach(function (img) {
        var src = img.getAttribute('src') || '';
        // Stejný obrázek v jiné velikosti se liší jen parametry adresy
        var key = src.split('?')[0];
        if (!src || (seen[key] && key.length > 20)) { (img.closest('figure') || img).remove(); return; }
        seen[key] = true;
        ['width', 'height', 'style'].forEach(function (a) { img.removeAttribute(a); });
      });
      var lead = meta('og:description') || meta('description');
      if (lead.length < 40 || /(\.\.\.|…)$/.test(lead) || plain.indexOf(lead.replace(/\s+/g, ' ').slice(0, 60)) >= 0) lead = '';
      var picture = meta('og:image');
      article = {
        title: found.title || document.title,
        byline: (found.byline || '').replace(/\s+/g, ' ').trim(),
        date: found.publishedTime || meta('article:published_time') || '',
        site: found.siteName || location.hostname.replace(/^www\./, ''),
        lead: lead,
        picture: box2.querySelector('img') || !/^https:/.test(picture) ? '' : picture,
        content: box2.body.innerHTML,
        lang: found.lang || document.documentElement.lang || 'cs',
      };
      var long = Array.from(box2.querySelectorAll('p')).filter(function (p) { return p.textContent.trim().length >= 80; });
      var marked = /article/i.test(meta('og:type')) ||
        Array.from(document.querySelectorAll('script[type="application/ld+json"]')).some(function (s) {
          return /"@type"\s*:\s*\[?\s*"(\w*Article|BlogPosting)"/.test(s.textContent);
        });
      isArticle = location.pathname.length > 1 && (marked ? long.length >= 1 : long.length >= 4);
    }
  } catch (e) {
    article = null;
  }
  return { url: location.href, page: page, article: article, isArticle: isArticle };
}
