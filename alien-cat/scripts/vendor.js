// Copies the three.js files the renderer imports into src/renderer/vendor,
// so they ship inside the packaged app (the packager drops node_modules/*/examples).
const fs = require("fs");
const path = require("path");
const root = path.join(__dirname, "..");
const three = path.join(root, "node_modules", "three");
const out = path.join(root, "src", "renderer", "vendor");
const files = [
  ["build/three.module.js", "three.module.js"],
  ["build/three.core.js", "three.core.js"],
  ["examples/jsm/controls/OrbitControls.js", "addons/controls/OrbitControls.js"],
  ["examples/jsm/exporters/GLTFExporter.js", "addons/exporters/GLTFExporter.js"],
  ["examples/jsm/exporters/STLExporter.js", "addons/exporters/STLExporter.js"],
];
for (const [from, to] of files) {
  const dest = path.join(out, to);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.copyFileSync(path.join(three, from), dest);
}
console.log(`three.js copied to ${path.relative(root, out)}`);
