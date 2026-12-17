// Give jsdom windows the Web-platform globals that real browsers already have.
// The upstream tests were written against a jsdom build where this was not needed
// on newer Node/jsdom combinations.
const Module = require('module');
const origLoad = Module._load;
Module._load = function (request, parent, isMain) {
  const exp = origLoad.apply(this, arguments);
  if (request === 'jsdom' && exp && exp.JSDOM && !exp.JSDOM.__xxtPatched) {
    const Orig = exp.JSDOM;
    class PatchedJSDOM extends Orig {
      constructor(html, options = {}) {
        const { beforeParse, ...rest } = options || {};
        super(html, {
          ...rest,
          beforeParse(window) {
            if (typeof window.TextEncoder === 'undefined') window.TextEncoder = TextEncoder;
            if (typeof window.TextDecoder === 'undefined') window.TextDecoder = TextDecoder;
            if (typeof window.structuredClone === 'undefined') window.structuredClone = (v) => JSON.parse(JSON.stringify(v));
            if (typeof beforeParse === 'function') beforeParse(window);
          }
        });
      }
    }
    PatchedJSDOM.__xxtPatched = true;
    exp.JSDOM = PatchedJSDOM;
  }
  return exp;
};
