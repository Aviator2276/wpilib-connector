const assert = require("node:assert/strict");
const {format} = require("./extension.cjs");

(async () => {
  const text = await format("class Test{int add(int x,int y){return x+y;}}", "lf");
  assert.match(text, /int add\(int x, int y\) \{\n    return x \+ y;/);
  assert.equal(await format(text, "lf"), text);
  assert.equal(await format(text, "crlf"), text.replaceAll("\n", "\r\n"));
})();
