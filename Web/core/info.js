// Made from info.ts by tools/build.ts. Edit that file, then run: npm run build
// Both translations are plain HTML, also readable without JavaScript.
// Honour the game language and let a family share a direct #en or #ar link.
import { storeKey } from './env.js';
function showLanguage() {
    const key = storeKey('language');
    let language = location.hash.slice(1);
    if (language !== 'en' && language !== 'ar') {
        try {
            language = localStorage.getItem(key) || 'ar';
        }
        catch {
            language = 'ar';
        }
    }
    else {
        try {
            localStorage.setItem(key, language);
        }
        catch { /* Storage is optional. */ }
    }
    const lang = language === 'en' ? 'en' : 'ar';
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === 'en' ? 'ltr' : 'rtl';
    document.querySelectorAll('[data-copy]').forEach(el => { el.hidden = el.lang !== lang; });
    document.querySelectorAll('[data-language]').forEach(el => {
        el.setAttribute('aria-current', String(el.dataset.language === lang));
    });
    document.title = document.querySelector('article:not([hidden]) h1').textContent + ' — ' +
        document.querySelector('.brand span:not([hidden])').textContent;
}
window.addEventListener('hashchange', showLanguage);
showLanguage();
