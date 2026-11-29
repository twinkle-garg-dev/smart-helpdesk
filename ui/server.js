// M0 placeholder: dependency-free HTTP server exposing a health endpoint.
// The real UI framework is chosen in M2 (see ui/CLAUDE.md).
const http = require("node:http");

function createServer() {
  return http.createServer((req, res) => {
    if (req.method === "GET" && req.url === "/api/health") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ status: "ok" }));
      return;
    }
    res.writeHead(404, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ error: "not_found" }));
  });
}

module.exports = { createServer };

// Start only when run directly (`npm start`), not when imported by tests.
if (require.main === module) {
  const port = Number(process.env.PORT) || 3000;
  createServer().listen(port, () => console.log(`ui listening on http://localhost:${port}`));
}
