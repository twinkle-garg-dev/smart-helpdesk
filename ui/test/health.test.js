const test = require("node:test");
const assert = require("node:assert");
const { createServer } = require("../server");

test("GET /api/health returns ok", async () => {
  const server = createServer();
  await new Promise((resolve) => server.listen(0, resolve)); // port 0 = random free port
  const { port } = server.address();

  try {
    const res = await fetch(`http://localhost:${port}/api/health`);
    assert.strictEqual(res.status, 200);
    assert.deepStrictEqual(await res.json(), { status: "ok" });
  } finally {
    server.close();
  }
});
