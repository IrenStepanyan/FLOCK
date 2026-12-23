/* Web demo only: the dashboard's fetch() calls go to the backend running in the parent page (Pyodide)
   instead of a server. The dashboard code itself is unchanged. */
'use strict';
window.fetch = function (url, options) {
  return window.parent.flockFetch(String(url), options || {});
};