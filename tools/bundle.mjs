import {build} from 'esbuild';
await build({entryPoints:['tools/mvt-entry.js'],format:'esm',bundle:true,minify:true,outfile:'app/src/main/assets/mvt.js'});
